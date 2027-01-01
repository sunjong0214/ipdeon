# 입던 MVP 도메인과 ERD

[MVP 명세](wardrobe-mvp.md)와 [백엔드 아키텍처](architecture.md)를 기준으로 회원, 옷, 저장 상품, 상품 사이즈와 두 종류의 실측을 저장한다. 사이즈 비교 결과는 요청할 때 계산한다.

[전체 ERD](erd.svg) · [Flyway V1 DDL](../backend/src/main/resources/db/migration/V1__create_ipdeon_tables.sql) · [V2 이미지 삭제 대기](../backend/src/main/resources/db/migration/V2__create_pending_image_deletions.sql) · [V3·V4 실측 이전과 검증](measurement-migration.md) · [검토와 검증 결과](#7-최종-erd-검토와-ddl-검증)

## 1. 어디까지 한 기능으로 묶을까?

| 영역 | 책임 | 주요 객체 | 저장 대상 |
| --- | --- | --- | --- |
| 회원 `member` | 소셜 로그인으로 확인한 사용자를 입던 회원과 연결한다. | `Member`, `SocialIdentity` | 회원과 소셜 식별자 |
| 옷장 `wardrobe` | 실제로 가진 옷 한 벌의 실측과 핏 평가를 관리한다. | `Clothing`, `FitEvaluation` | 내 옷 한 벌 |
| 저장한 상품 `savedproduct` | 사용자가 선택한 상품과 입력한 모든 사이즈를 함께 보관한다. | `SavedProduct`, `ProductSize` | 상품과 사이즈별 실측 |
| 사이즈 비교 `comparison` | 새 상품의 각 사이즈와 닮은 옷을 찾거나, 기준 옷에 가장 가까운 사이즈를 추천한다. | `ComparisonTarget`, `ComparisonResult`, `SimilarityCalculator` | 없음. 현재 실측으로 다시 계산한다. |

**인증과 이미지 저장**은 여러 기능이 사용하는 기술로 둔다. 인증 코드는 소셜 로그인과 세션을 처리하고, 회원 영역은 어느 회원의 옷장인지 식별한다. 이미지 저장 코드는 파일을 다루고 옷과 상품은 이미지 식별자만 가진다. 실제 저장소 업체는 배포 전에 정한다.

**실측 모델(확정)** — 옷장과 저장 상품은 같은 실측 타입을 사용한다. 도메인에서는 `sealed interface Measurement`를 두고 상의와 하의를 각각 별도의 Java 레코드로 표현한다. 실측은 자체 ID가 없는 값 객체다.

| 대분류 | 도메인 타입 | 표현할 수 있는 부위 |
| --- | --- | --- |
| 상의 | `TopMeasurement` | 총장, 어깨너비, 가슴 단면, 소매 길이, 암홀, 밑단 단면 |
| 하의 | `BottomMeasurement` | 총장, 허리 단면, 엉덩이 단면, 허벅지 단면, 밑위, 밑단 단면 |

## 2. 기능이 만나는 지점

- **바로 비교** — 비교 서비스가 로그인한 회원의 옷장 후보를 조회한다. 새 상품은 이름 없이 비교할 수 있고, 사용자가 저장을 선택하기 전까지 상품 행을 만들지 않는다.
- **다시 비교** — 비교 서비스가 해당 회원의 저장 상품과 현재 옷장을 읽는다. 계산기는 대분류와 부위별 차이만 받아 MAE를 계산한다. 서비스가 결과에 옷 이름과 핏 평가를 붙인다.
- **구매 후 등록(확정)** — 저장 상품의 이름·브랜드·URL·대분류와 구매한 한 사이즈의 표기 및 실측을 등록 화면에 미리 채운다. 옷 이름은 100자 이내일 때만 채운다. 사용자가 옷 이름을 확인하고 등록을 완료하면 독립된 옷 한 벌을 만든다. 저장 상품과 모든 사이즈는 그대로 유지한다. 이후 양쪽의 실측을 따로 관리하며 저장 상품을 삭제해도 옷은 남는다.

도메인 간에는 조회용 데이터나 등록에 필요한 값만 전달한다. 다른 영역의 JPA 엔티티를 직접 수정하지 않는다. 옷과 상품을 조회할 때는 로그인한 회원의 ID까지 확인하고, 상품 사이즈도 소유한 상품에 속하는지 확인한다.

**후보별 순위 산정(확정)** — 각 옷과 상품 사이즈 쌍에서 공통으로 입력한 부위만 사용한다. `ComparisonResult`에는 평균 차이와 비교 부위 수를 함께 담는다. 부위 수는 순위나 동점 판정에 영향을 주지 않는다. 공통 부위가 없으면 해당 쌍을 순위에서 제외한다. [후보별 검증 예시](wardrobe-mvp.md#후보마다-비교-부위가-다른-경우)를 참고한다.

## 3. 논리 ERD

**회원 식별 규칙(확정)** — 로그인 제공자와 해당 제공자의 사용자 ID 조합으로 회원을 식별한다. 같은 조합으로 다시 로그인하면 기존 회원을 사용한다. 탈퇴 후 같은 조합으로 재가입하면 새 회원을 생성한다. 이메일이 같아도 카카오와 구글 계정은 별도 회원으로 관리하며 첫 버전에서는 계정 연동을 지원하지 않는다.

회원 한 명은 옷과 상품을 각각 0개 이상 가질 수 있다. 상품은 사이즈를 등록하기 전에도 저장할 수 있다. 구매한 사이즈를 옷장에 등록하면 실측을 복사하므로 원본을 삭제해도 옷은 남는다.

[![입던 업무 테이블 6개와 이미지 삭제 대기 테이블의 컬럼과 키, 관계](erd.svg)](erd.svg)

그림은 V4 적용 후 업무 테이블과 삭제 대기 테이블 기준이다. 별도 작업 테이블은 아래 Mermaid에 포함했다. V3에서는 기존 실측 컬럼 20개도 남아 있다. `GEN`은 MySQL이 계산하는 컬럼이다. [물리 ERD 설계](#6-물리-erd-설계)에 제약과 저장 규칙을 정리했다.

<details>
<summary>Mermaid로 보는 테이블 관계와 컬럼</summary>

```mermaid
erDiagram
    image_operations {
        VARCHAR image_key PK
        BIGINT member_id "nullable"
        VARCHAR action
    }
    members ||--o{ clothes : "보유"
    members ||--o{ saved_products : "저장"
    members ||--o{ pending_image_deletions : "삭제 대기"
    saved_products ||--o{ product_sizes : "포함"
    clothes ||--o{ clothing_measurements : "실측"
    product_sizes ||--o{ product_size_measurements : "실측"
    clothing_measurements {
        bigint id PK
        bigint clothing_id FK
        string part
        string method
        string measurement_condition
        decimal value_cm
        decimal min_cm
        decimal max_cm
    }
    product_size_measurements {
        bigint id PK
        bigint product_size_id FK
        string part
        string method
        string measurement_condition
        decimal value_cm
        decimal min_cm
        decimal max_cm
    }
    pending_image_deletions {
        bigint id PK
        bigint member_id FK
        string image_key UK
        int retry_count
        datetime next_attempt_at
        datetime created_at
        datetime updated_at
    }
    members {
        bigint id PK
        string provider
        string provider_user_id
        datetime created_at
        datetime updated_at
    }
    clothes {
        bigint id PK
        bigint member_id FK
        string name
        string category
        string brand
        string size_label
        string product_url
        string image_key
        string fit_status "NOT NULL, 기본값 UNRATED"
        string dissatisfaction_reason
        datetime created_at
        datetime updated_at
        datetime deleted_at
    }
    saved_products {
        bigint id PK
        bigint member_id FK
        string name
        string category
        string brand
        string product_url
        string image_key
        int price "원 단위, NULL 허용"
        datetime created_at
        datetime updated_at
        datetime deleted_at
    }
    product_sizes {
        bigint id PK
        bigint saved_product_id FK
        string size_label
        string normalized_size_label "DB 생성 컬럼"
        datetime created_at
        datetime updated_at
    }
```

</details>

| 테이블 | 한 행의 의미 | 키와 제약 |
| --- | --- | --- |
| `members` | 입던 회원 한 명 | `(provider, provider_user_id)` 조합에 유일 제약을 둔다. |
| `clothes` | 회원이 가진 옷 한 벌 | `member_id`로 소유자를 찾는다. 이름과 대분류만 사용자 필수 입력이다. 미평가와 불만족은 구분한다. |
| `saved_products` | 사용자가 따로 저장한 상품 하나 | `member_id`로 소유자를 찾는다. 상품명과 대분류만 필수다. 사이즈를 입력하지 않은 상품도 표현할 수 있다. |
| `product_sizes` | 저장 상품의 사이즈 하나 | `(saved_product_id, normalized_size_label)` 조합에 유일 제약을 둔다. 대분류는 상품에서 가져온다. |
| `clothing_measurements` | 내 옷의 부위별 실측 하나 | 옷·부위·측정 방식·조건 조합이 유일하다. |
| `product_size_measurements` | 상품 사이즈의 부위별 실측 하나 | 사이즈·부위·측정 방식·조건 조합이 유일하다. |
| `pending_image_deletions` | 삭제해야 할 이전 파일 하나 | 회원 ID로 대기 작업을 찾고 키의 중복 등록을 막는다. |

옷과 상품에는 브랜드, 상품 URL, 이미지 식별자를 선택 필드로 둔다. 가격은 저장 상품에만, 핏 평가와 선택적 불만족 사유는 옷에만 둔다. 옷장은 회원이 소유한 옷의 목록으로 표현한다.

### 회원 탈퇴와 재가입(확정)

탈퇴 시 유예 기간 없이 해당 회원의 `members` 행과 소셜 식별자, 소유한 `clothes`와 `saved_products` 행, 해당 상품에 속한 모든 `product_sizes` 행을 물리 삭제한다. `deleted_at` 값과 관계없이 논리 삭제된 옷과 상품도 포함한다.

해당 회원의 관련 이미지 파일도 삭제하고 모든 기기의 입던 세션을 무효화한다. 이메일이 같은 다른 회원의 데이터와 세션은 유지한다. 재가입한 회원은 이전 데이터를 이어받지 않으며 탈퇴 전 세션으로 새 계정에 접근할 수 없다. [회원 탈퇴 검증](wardrobe-mvp.md#회원-탈퇴-검증)을 참고한다.

### 핏 평가와 불만족 사유(확정)

핏 평가는 선택 입력이다. `FitStatus`는 만족(`LIKE`), 불만족(`DISLIKE`), 미평가(`UNRATED`) 세 상태를 구분한다. 옷을 등록할 때 평가를 생략하거나 기존 평가를 지우면 `UNRATED`로 저장한다. 옷 이름이나 실측만 수정할 때는 기존 평가를 유지한다.

`clothes.dissatisfaction_reason`은 `DISLIKE`일 때만 선택적으로 저장한다. `LIKE` 또는 `UNRATED`로 바꾸면 같은 저장 작업에서 기존 사유를 `NULL`로 비운다. 다시 `DISLIKE`로 바꿔도 이전 사유를 복원하지 않는다. [실측과 핏 평가 검증](wardrobe-mvp.md#실측과-핏-평가-검증)을 참고한다.

### 옷과 저장 상품의 논리 삭제

**확정 범위** — `clothes`와 `saved_products`에 논리 삭제를 적용한다. 삭제한 옷은 비교 후보에서 제외한다. 삭제한 상품에 속한 사이즈도 사용자에게 노출하지 않는다. 복사한 옷과 원본 상품은 독립적으로 삭제한다.

**삭제 시점과 복구(확정)** — 두 테이블의 `deleted_at`이 `NULL`이면 사용 중인 행이고, 값이 있으면 삭제된 행이다. 조회·변경 시 회원 ID와 삭제 여부를 함께 확인한다. 삭제 요청은 해당 회원의 활성 행에만 삭제 시각을 기록한다.

MVP에서는 휴지통과 사용자 복구 기능을 제공하지 않는다. 보관 기간과 영구 삭제 시점은 추후 결정하며, 이번 버전에는 기간에 따른 자동 삭제 작업을 두지 않는다.

상품 전체를 삭제할 때는 `saved_products`에만 삭제 시각을 기록하고 `product_sizes`는 유지한다. 사이즈 ID로 직접 접근할 때도 부모 상품의 소유자와 삭제 여부를 검사한다. [논리 삭제 검증](wardrobe-mvp.md#논리-삭제-검증)을 참고한다.

### 이미지 파일 삭제(확정)

옷과 저장 상품의 이미지를 교체하면 이전 파일을, 이미지를 제거하면 연결된 파일을 저장소에서 삭제한다. 옷이나 상품을 논리 삭제해도 해당 이미지 파일은 물리 삭제한다. `deleted_at`이 남아 있어도 사진은 복구할 수 없다. 상품의 개별 사이즈만 삭제할 때는 상품 이미지를 유지한다. 회원 탈퇴 시에는 해당 회원의 남은 이미지 파일을 모두 삭제한다.

교체 시 새 이미지 식별자를 저장하고, 이미지 제거 또는 옷·상품 논리 삭제 시 식별자를 `NULL`로 비운다. 이전 키가 있으면 같은 트랜잭션에서 [삭제 대기 작업](#v2-이미지-삭제-대기)을 기록한다. 커밋 뒤 파일 삭제를 시도하며, 실패해도 작업은 남긴다. [이미지 삭제 검증](wardrobe-mvp.md#이미지-삭제-검증)을 참고한다.

### 개별 상품 사이즈의 물리 삭제(확정)

회원이 본인의 활성 상품에서 사이즈 하나를 삭제하면 해당 상품에 속한 `product_sizes` 행 하나만 물리 삭제한다. 마지막 사이즈를 지워도 상품은 유지한다. 이미 옷장에 복사한 옷은 영향을 받지 않는다.

삭제한 표기는 같은 상품에 다시 등록할 수 있다. 새 행에는 새로 입력한 실측만 저장하고, 등록 이후에는 기존 중복 규칙을 적용한다. [개별 사이즈 삭제 검증](wardrobe-mvp.md#개별-사이즈-삭제-검증)을 참고한다.

### 상품별 사이즈 중복 처리(확정)

표기 사이즈 없이 입력한 실측도 비교하고 저장할 수 있다. ‘미입력’은 화면 표시용 문구이며 실제 사이즈 값이나 `Free`로 저장하지 않는다.

표기 사이즈가 있으면 앞뒤 공백을 제거하고 대소문자를 통일한 값으로 같은 상품 안의 중복을 검사한다. 수정할 때는 ID로 기존 행을 식별하고 추가·수정·삭제를 모두 반영한 최종 상태를 검사한다. 한 요청에서 M과 L을 맞바꿀 수 있고, 변경하지 않은 행까지 포함해 최종 표기가 겹치면 변경 전체를 거부한다. [중복 검증 예시](wardrobe-mvp.md#상품별-사이즈-중복-검증)를 기준으로 한다.

`product_sizes`는 표시용 `size_label`과 중복 검사용 `normalized_size_label`을 구분한다. 표기 사이즈를 입력하지 않으면 두 컬럼 모두 `NULL`로 둔다. 저장 전 비교 화면에서도 같은 중복 규칙을 적용한다. `clothes`에는 정규화 컬럼과 사이즈 유일 제약을 두지 않는다.

### 실측 저장 방식(확정)

옷은 `clothing_measurements`, 상품 사이즈는 `product_size_measurements`에 실측을 저장한다. 부모 ID와 `part`, `method`, `measurement_condition` 조합에 유일 제약을 둔다. 미입력 부위는 행을 만들지 않는다. 내 옷과 저장 상품 사이즈는 `DEFAULT` 조건의 단일값과 `WAIST`·`FLAT`·`ELASTIC` 조건의 밴딩 허리 범위를 다룬다. 일반 허리와 밴딩은 옷 한 벌 또는 상품 사이즈 한 개에 한 가지만 허용한다.

| 부위 코드 | 측정 방식 |
| --- | --- |
| LENGTH, SLEEVE, ARMHOLE, RISE | LENGTH |
| SHOULDER | WIDTH |
| HEM, CHEST, WAIST, HIP, THIGH | FLAT |

cm 단위로 MySQL `DECIMAL(4,1)`과 Java `BigDecimal`을 사용한다. 단일값은 `value_cm`만 채우고 범위는 `min_cm`과 `max_cm`을 함께 채운다. [이전 순서와 검증](measurement-migration.md)과 [범위 비교 설계](size-chart-model.md)를 참고한다.

**실측 입력 정책(확정)** — 값이 있으면 0.1cm 이상 300.0cm 이하, 소수점 첫째 자리까지 허용한다. `DECIMAL(4,1)`만으로는 이 범위를 보장할 수 없으므로 비교하거나 저장하기 전에 원래 입력값의 범위와 자릿수를 검증한다. [MVP의 실측 입력 검증](wardrobe-mvp.md#실측-입력-검증)에 경계값과 기대 결과를 정리했다.

### 대분류 변경 시 실측 초기화(확정)

상의에서 하의로, 또는 하의에서 상의로 변경할 때 사용자 확인을 거쳐 기존 실측을 모두 비운다. 공통 부위인 총장과 밑단 단면도 초기화한다. 변경을 취소하거나 같은 대분류를 다시 선택하면 기존 실측을 유지한다.

대분류와 실측은 함께 저장한다. 확인 후 새로 입력한 부위만 저장한다. 새 입력이 없으면 실측 행이 없다. 표기 사이즈는 실측에 포함되지 않는다.

옷장의 옷은 해당 `clothes` 한 행에 적용한다. 저장 상품은 `saved_products`의 대분류를 모든 사이즈가 공유하므로 해당 상품의 `product_sizes` 전체에 같은 규칙을 적용한다. 이미 옷장에 복사된 옷은 독립적으로 유지한다. [대분류 변경 검증](wardrobe-mvp.md#대분류-변경-검증)을 참고한다.

### 실측 매핑 검증 예시

| 저장한 값 | 다시 조회했을 때의 기대 결과 |
| --- | --- |
| 옷장에 상의 ‘회색 니트’를 실측 없이 등록 | 실측 행이 없다. 어떤 부위도 0cm로 비교하지 않는다. |
| 상의 상품 M에 총장 68cm만 입력 | 상품의 대분류를 기준으로 `TopMeasurement`에 총장만 담는다. |
| 하의 상품 30에 총장 68cm만 입력 | 동일한 총장이라도 `BottomMeasurement`에 총장만 담는다. |
| 하의 상품 30의 허리 단면 39cm를 옷장에 복사한 뒤 옷에서만 40cm로 수정 | 옷은 40cm, 저장한 상품은 39cm다. 양쪽 모두 상의 전용 실측이 없다. |

## 4. 명세를 대입한 예시

회원 A가 회색 출근 니트 한 벌을 등록한 상태에서 시작한다. 아래 수치는 가슴 단면·총장·소매 길이 순이며 단위는 cm다. 각 행은 직전 단계에서 이어진다.

| 행동 | 기대 결과 | 내 옷 수 | 저장 상품 수 | 저장한 사이즈 수 |
| --- | --- | ---: | ---: | ---: |
| 내 옷 54·66·59를 기준으로 새 상품 M 55·66·60과 L 58·70·62 비교 | 평균 차이는 M 약 0.67, L 약 3.67로 M 추천 | 1 | 0 | 0 |
| ‘겨울 니트’로 상품 저장 | 한 상품에 M과 L을 모두 보관 | 1 | 1 | 2 |
| L을 선택해 옷 등록 화면 열기 | 58·70·62를 미리 채우고 등록 전까지 옷 수 유지 | 1 | 1 | 2 |
| ‘검은 겨울 니트’로 등록 완료 | L 한 벌만 옷장에 추가 | 2 | 1 | 2 |
| 저장한 상품으로 자동 비교 | 현재 옷장의 회색 니트와 M, 검은 니트와 L이 각각 연결 | 2 | 1 | 2 |
| 다른 회원 B가 A의 상품 ID로 조회 | A의 상품과 사이즈를 볼 수 없음. A의 데이터 유지 | 2 | 1 | 2 |

## 5. 보류한 정책

1. **사이즈 입력** — 같은 상품에서 표기 사이즈가 없는 실측을 여러 건 허용할지 결정한다.
2. **논리 삭제 후 처리** — 회원 탈퇴 전까지 논리 삭제된 옷과 저장 상품에 적용할 보관 기간과 영구 삭제 시점은 보류한다.

## 6. 물리 ERD 설계

### V1 적용 범위

[첫 마이그레이션](../backend/src/main/resources/db/migration/V1__create_ipdeon_tables.sql)은 MySQL 8.4 LTS의 빈 스키마에 업무 테이블 네 개를 생성한다. [Spring Session JDBC](https://docs.spring.io/spring-session/reference/configuration/jdbc.html)의 `SPRING_SESSION`과 `SPRING_SESSION_ATTRIBUTES`는 V1에서 제외했다. 백엔드 구성 시 사용할 라이브러리 버전에 맞는 MySQL 세션 스키마를 별도로 적용한다.

테이블은 InnoDB와 `utf8mb4_0900_ai_ci`를 사용한다. 소셜 제공자가 발급한 `provider_user_id`와 정규화가 끝난 `normalized_size_label`은 `utf8mb4_0900_bin`으로 비교한다. 제공자 ID의 대소문자를 보존하고, 사이즈는 아래 정규화 규칙을 적용한 결과로 중복을 판단한다.

### V3.1 사진 작업 추적

`image_operations`는 파일 키별로 진행 중인 [업로드·복원·영구 삭제](member-withdrawal.md)를 기록한다. 업로드와 복원은 소유 회원 ID를 저장한다. 탈퇴 커밋과 함께 영구 삭제 상태로 바뀔 때는 회원 ID를 비운다. 회원 행 삭제 후에도 파일 정리가 가능하도록 회원 외래 키를 두지 않는다.

### V2 이미지 삭제 대기

[두 번째 마이그레이션](../backend/src/main/resources/db/migration/V2__create_pending_image_deletions.sql)은 `pending_image_deletions`를 추가한다. 한 행은 원본에서 분리된 파일 하나를 뜻한다. 삭제가 확인되면 행을 지우므로 별도 완료 상태를 두지 않는다.

| 컬럼 | 용도 |
| --- | --- |
| `id`, `member_id` | 작업 ID와 소유 회원 ID. 탈퇴 시 해당 회원의 대기 파일도 찾는다. |
| `image_key` | 이전 파일의 저장소 키다. 대소문자를 구분하고 같은 키는 한 번만 기록한다. |
| `retry_count`, `next_attempt_at` | 처음에는 0과 현재 시각을 넣는다. 실패하면 횟수를 늘리고 다음 시도 시각을 갱신한다. |
| `created_at`, `updated_at` | 작업 등록 시각과 마지막 변경 시각이다. |

기존 파일 키가 없으면 행을 만들지 않는다. [스케줄러](architecture.md#이미지-삭제-재시도)는 대기 행의 키만 사용한다. 옷과 상품의 현재 키를 다시 찾아 삭제하지 않는다.

### 조회용 인덱스는 구현 후 결정

V1에는 조회 최적화용 인덱스를 추가하지 않는다. DB에서 확인한 인덱스 8개는 기본 키 4개, 복합 유일 키 2개, 두 `member_id` 외래 키에 필요한 인덱스 2개다. `product_sizes`의 복합 유일 키가 `saved_product_id`로 시작해 해당 외래 키도 지원한다.

옷장 목록과 비교 기능을 구현한 뒤 실제 JPA SQL과 기존 인덱스를 확인한다. 회원별 옷 수와 논리 삭제 비율이 다른 데이터로 [EXPLAIN ANALYZE](https://dev.mysql.com/doc/refman/8.4/en/explain.html)를 실행해 후보 인덱스 추가 전후의 처리 행 수와 실행 시간을 비교한다.

### CHECK 제약 적용 범위(확정)

`members`, `clothes`, `saved_products`, `product_sizes`에 `CHECK` 제약을 두지 않는다. 가격과 실측의 허용 범위, Enum 허용값, 핏 평가와 불만족 사유의 조합은 [백엔드에서 검증](architecture.md#저장-전-입력-검증)한다. 기존 `PRIMARY KEY`, `NOT NULL`, 복합 `UNIQUE`, 외래 키와 `ON DELETE RESTRICT`는 유지한다.

두 실측 테이블은 단일값과 범위의 혼용, 불완전한 범위, 역전된 양 끝값과 허용 범위 밖의 수치를 `CHECK`로 차단한다. 소수 자릿수는 DB 변환 전에 백엔드에서 검사한다.

### 기본 키(확정)

모든 업무 테이블은 각각 `id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY`를 사용한다. 새 행을 저장할 때 MySQL이 테이블별로 ID를 발급한다. Spring Session JDBC가 관리하는 세션 테이블은 적용 대상에서 제외한다.

### 중복 검사와 복합 유일 제약(확정)

애플리케이션이 저장 전에 중복을 검사하고, Flyway에서 아래 복합 `UNIQUE` 제약을 설정한다. 두 요청이 사전 검사를 모두 통과하더라도 DB에서 같은 조합을 중복 저장할 수 없도록 한다.

| 테이블 | 복합 유일 제약 | 애플리케이션 처리 |
| --- | --- | --- |
| `members` | `UNIQUE (provider, provider_user_id)` | 같은 조합으로 등록된 회원이 있으면 해당 회원으로 로그인한다. |
| `product_sizes` | `UNIQUE (saved_product_id, normalized_size_label)` | 앞뒤 공백과 대소문자 차이를 제거한 표기로 중복을 검사한다. 수정 시 자기 행은 제외한다. |
| `clothing_measurements` | `UNIQUE (clothing_id, part, method, measurement_condition)` | 기존 행이 있으면 변경된 값만 수정한다. |
| `product_size_measurements` | `UNIQUE (product_size_id, part, method, measurement_condition)` | 사이즈마다 독립적으로 적용한다. |

다른 상품에 같은 표기 사이즈를 저장할 수 있고, 같은 이메일로 가입한 카카오와 구글 회원은 독립적으로 유지한다.

사이즈를 바꿀 때 이전 중복 키가 남지 않도록 MySQL이 `size_label`에서 `normalized_size_label`을 [생성 컬럼](https://dev.mysql.com/doc/refman/8.4/en/create-table-generated-columns.html)으로 계산해 저장한다. 식은 `NULLIF(UPPER(TRIM(size_label)), '')`이다. `M`, `m`, ` M `은 모두 `M`이 된다. 애플리케이션은 [표기 사이즈만 쓴다](architecture.md#상품-사이즈의-정규화).

표기 사이즈를 비우면 `normalized_size_label`도 `NULL`이다. [MySQL 8.4의 유일 인덱스](https://dev.mysql.com/doc/refman/8.4/en/create-index.html)는 여러 `NULL` 값을 허용하므로 이 제약으로는 미입력 사이즈의 개수를 제한하지 않는다. 개수 정책은 계속 보류한다.

동시 요청이 충돌하면 [중복 처리 방식](architecture.md#동시-요청의-중복-처리)에 따라 처리한다. [동시 요청 검증](wardrobe-mvp.md#동시-요청-검증)에서 회원 수와 최종 실측을 확인한다.

### 물리적 외래 키(확정)

MySQL에서 V1의 세 관계, V2의 삭제 대기 관계와 V3의 두 실측 관계에 `FOREIGN KEY` 제약을 설정한다. 참조 컬럼은 부모의 기본 키와 같은 `BIGINT`를 사용한다. `AUTO_INCREMENT`는 각 테이블의 기본 키에만 적용한다.

| 테이블 | 기본 키 | 외래 키 | 참조 대상 | ON DELETE |
| --- | --- | --- | --- | --- |
| `members` | `id` | 없음 | 없음 | 해당 없음 |
| `clothes` | `id` | `member_id` | `members.id` | `RESTRICT` |
| `saved_products` | `id` | `member_id` | `members.id` | `RESTRICT` |
| `product_sizes` | `id` | `saved_product_id` | `saved_products.id` | `RESTRICT` |
| `clothing_measurements` | `id` | `clothing_id` | `clothes.id` | `RESTRICT` |
| `product_size_measurements` | `id` | `product_size_id` | `product_sizes.id` | `RESTRICT` |
| `pending_image_deletions` | `id` | `member_id` | `members.id` | `RESTRICT` |

구매한 사이즈를 옷장에 등록할 때는 값을 복사하므로 `clothes`와 원본 상품 또는 사이즈 사이에 외래 키를 두지 않는다. 원본 사이즈를 물리 삭제해도 복사한 옷은 유지된다.

소셜 로그인 시 `(provider, provider_user_id)`로 회원을 찾고, 옷과 상품의 소유자는 `members.id`로 확인한다. 외래 키는 부모 행의 존재를 검사한다. 논리 삭제된 상품도 DB에 남으므로 사이즈를 조회하거나 변경할 때 애플리케이션에서 부모 상품의 소유자와 삭제 여부를 함께 확인한다.

### 외래 키 삭제 정책(확정)

네 외래 키 모두 `ON DELETE RESTRICT`를 적용한다. 참조하는 자식 행이 남아 있으면 DB가 부모 행의 물리 삭제를 거부한다. 옷과 상품의 논리 삭제는 `deleted_at`을 갱신하므로 이 제약에 걸리지 않는다. 논리 삭제된 행도 부모를 계속 참조한다.

회원 탈퇴 시 애플리케이션은 하나의 DB 트랜잭션에서 해당 회원의 데이터를 다음 순서로 물리 삭제한다. 모든 단계에서 논리 삭제된 옷과 상품도 포함한다.

1. 상품 사이즈 실측을 삭제하고 `product_sizes`에서 해당 회원의 저장 상품에 속한 사이즈를 삭제한다.
2. `saved_products`에서 해당 회원의 상품을 삭제한다.
3. 옷 실측을 삭제하고 `clothes`에서 해당 회원의 옷을 삭제한다.
4. 격리한 사진의 영구 삭제 책임을 `image_operations`로 이전하고 해당 회원의 `pending_image_deletions`와 모든 세션을 삭제한다.
5. `members`에서 회원을 삭제한다.

한 단계라도 실패하면 트랜잭션 전체를 롤백한다. 이미지 파일 삭제와 모든 기기의 세션 무효화는 [회원 탈퇴 검증](wardrobe-mvp.md#회원-탈퇴-검증)에서 별도로 확인한다.

### 외래 키 검증 사례

| 입력과 행동 | 기대 결과 |
| --- | --- |
| 회원 테이블에 없는 ID로 옷과 저장 상품을 각각 추가 | 두 요청 모두 DB가 외래 키 위반으로 거부한다. |
| 기존 사이즈의 `saved_product_id`를 존재하지 않는 상품 ID로 변경 | DB가 변경을 거부하고 기존 상품과의 연결을 유지한다. |
| 상품을 논리 삭제한 뒤 해당 사이즈 ID로 실측 변경 요청 | 부모 행이 남아 있어도 애플리케이션이 변경을 거부한다. |
| 구매한 L을 옷장에 복사한 뒤 원본 상품에서 L만 물리 삭제 | 상품과 옷장에 복사한 옷은 유지되고 원본 L 행만 사라진다. |
| 상품 없이 논리 삭제된 옷 한 벌만 있는 회원을 DB에서 직접 삭제 | `clothes.member_id`가 회원을 참조하므로 삭제가 거부된다. |
| 옷 없이 저장 상품 하나만 있는 회원을 DB에서 직접 삭제 | `saved_products.member_id`가 회원을 참조하므로 삭제가 거부된다. |
| M과 L이 있는 상품을 논리 삭제한 뒤 사이즈를 남겨 두고 상품 행을 물리 삭제 | 논리 삭제는 성공한다. `product_sizes.saved_product_id`가 상품을 참조하므로 물리 삭제는 거부되고 M과 L은 유지된다. |

### 공통 시간 컬럼(확정)

실측 행은 부모의 수정 시각을 사용한다. 기존 네 업무 테이블의 `created_at`과 `updated_at`은 모두 `DATETIME(6) NOT NULL`이다. [Spring Data JPA Auditing](architecture.md#생성-시각과-수정-시각-관리)이 등록 시 두 값을 채우고 수정 시 `updated_at`만 갱신한다. DB 기본값은 없으므로 직접 INSERT할 때도 두 시각을 전달한다. Spring Session JDBC 테이블은 이 규칙에서 제외한다.

논리 삭제를 지원하는 `clothes`와 `saved_products`에만 `deleted_at DATETIME(6) NULL`을 둔다. 사용 중에는 `NULL`이며 논리 삭제 시 삭제 시각을 기록하고 `updated_at`도 갱신한다. 회원 탈퇴와 개별 상품 사이즈 삭제에는 기존 물리 삭제 정책을 적용한다.

### 시간 컬럼 검증 사례

| 입력과 행동 | 기대 결과 |
| --- | --- |
| 옷을 등록한 뒤 나중에 이름만 수정 | `created_at`은 등록 시각을 유지하고 `updated_at`은 수정 시각으로 바뀐다. `deleted_at`은 `NULL`이다. |
| 저장 상품을 논리 삭제 | 상품의 `created_at`은 유지되고 `updated_at`과 `deleted_at`이 기록된다. 사이즈 행은 그대로 남는다. |
| 상품의 M과 L 중 M의 실측만 수정 | M과 부모 상품의 `updated_at`을 갱신한다. 두 행의 생성 시각과 L의 두 시각은 그대로다. |
| 상품에 사이즈를 추가하거나 마지막 사이즈를 삭제 | 부모 상품의 `updated_at`을 갱신해 [최신 수정순 목록](api-design.md#목록-정렬은-최신-수정순)에 반영한다. 저장에 실패해 롤백하면 기존 시각을 유지한다. |
| 벌크 업데이트로 여러 옷을 수정하는 경우 | 대상 행들의 `updated_at`이 갱신되고 `created_at`은 유지된다. 대상 밖의 행은 바뀌지 않는다. |

### 문자열 길이와 NULL 허용 여부(확정)

같은 항목을 여러 테이블에서 사용하면 동일한 길이와 `NULL` 허용 기준을 적용한다. 옷 이름과 상품명은 각각 100자와 200자로 구분한다. 브랜드, 상품 URL, 이미지 식별자는 각각 `brand`, `product_url`, `image_key`에 저장한다.

| 항목 | 대상 컬럼 | MySQL 타입 | NULL 허용 |
| --- | --- | --- | --- |
| 옷 이름 | `clothes.name` | `VARCHAR(100)` | 아니요 |
| 상품명 | `saved_products.name` | `VARCHAR(200)` | 아니요 |
| 브랜드 | `clothes.brand`, `saved_products.brand` | `VARCHAR(100)` | 예 |
| 표기 사이즈 | `clothes.size_label`, `product_sizes.size_label` | `VARCHAR(30)` | 예 |
| 정규화 사이즈 | `product_sizes.normalized_size_label` | `VARCHAR(30)` | 예 |
| 상품 URL | `clothes.product_url`, `saved_products.product_url` | `VARCHAR(2048)` | 예 |
| 이미지 식별자 | `clothes.image_key`, `saved_products.image_key` | `VARCHAR(255)` | 예 |
| 소셜 사용자 ID | `members.provider_user_id` | `VARCHAR(255)` | 아니요 |
| 로그인 제공자 | `members.provider` | `VARCHAR(20)` | 아니요 |
| 대분류 | `clothes.category`, `saved_products.category` | `VARCHAR(20)` | 아니요 |
| 핏 평가 | `clothes.fit_status` | `VARCHAR(20)` | 아니요 |
| 불만족 사유 | `clothes.dissatisfaction_reason` | `VARCHAR(50)` | 예 |

핏 평가는 선택 입력이지만 미평가를 `UNRATED`로 저장하므로 DB에서는 필수다. [문자열 길이 검증](wardrobe-mvp.md#문자열-길이-검증)에 사용자 입력의 경계값을 정리했다.

### 상품 가격(확정)

`saved_products.price`는 상품 전체에 적용되는 원화 가격이다. MySQL에서는 `INT NULL`, Java에서는 `Integer`를 사용한다. 가격을 입력하지 않으면 `NULL`로 저장하고, 사용자가 입력한 0원은 정수 `0`으로 저장한다.

입력값은 0원 이상 2,147,483,647원 이하의 정수만 허용한다. 상한은 선택한 정수 타입의 최댓값이다. 소수 금액은 반올림하거나 소수부를 버리지 않고 저장 전에 거부한다. [상품 가격 검증](wardrobe-mvp.md#상품-가격-검증)에 경계값과 기대 결과를 정리했다.

### Enum 저장 방식(확정)

Flyway에서 아래 다섯 컬럼을 MySQL `VARCHAR`로 정의한다. [JPA 엔티티](architecture.md#enum-문자열-매핑)에는 `@Enumerated(EnumType.STRING)`을 적용해 Java Enum의 상수 이름을 저장한다.

| 의미 | 대상 컬럼 | 저장값 예시 |
| --- | --- | --- |
| 소셜 로그인 제공자 | `members.provider` | `KAKAO`, `GOOGLE` |
| 옷의 대분류 | `clothes.category` | `TOP`, `BOTTOM` |
| 저장 상품의 대분류 | `saved_products.category` | `TOP`, `BOTTOM` |
| 핏 평가 | `clothes.fit_status` | `LIKE`, `DISLIKE`, `UNRATED` |
| 불만족 사유 | `clothes.dissatisfaction_reason` | `TOO_BIG`, `TOO_SMALL`, `TOO_LONG`, `TOO_SHORT` |

`clothes.fit_status`에 `NOT NULL DEFAULT 'UNRATED'`를 적용한다. `clothes.dissatisfaction_reason`은 `NULL`을 허용한다. 상수 이름을 변경하면 기존 행의 문자열도 함께 이전해야 한다.

### Enum 저장 검증 사례

| 입력과 행동 | 기대 결과 |
| --- | --- |
| MySQL에 Flyway 마이그레이션을 적용하고 Hibernate 스키마 검증 실행 | 대상 다섯 컬럼의 실제 타입이 모두 `VARCHAR`이고 엔티티 매핑과 일치한다. |
| 카카오로 가입한 회원이 옷장에 상의를 등록하고 하의 상품을 저장한 뒤 재조회 | 제공자는 카카오, 옷은 상의, 저장 상품은 하의에 해당하는 상수 이름으로 저장되고 같은 Enum 값으로 복원된다. |
| 필수값을 채우고 `fit_status`와 `dissatisfaction_reason` 컬럼을 생략해 DB에 옷을 직접 추가 | DB 기본값으로 `UNRATED`가 저장되고 사유는 `NULL`이다. JPA로 조회하면 `FitStatus.UNRATED`로 복원된다. |
| 불만족 사유가 있는 옷에서 평가를 지우고 다시 조회 | `fit_status`는 `UNRATED`, `dissatisfaction_reason`은 `NULL`이다. |
| ‘마음에 안 들어요’와 ‘너무 작음’을 저장한 뒤 ‘마음에 들어요’로 변경 | 변경 전에는 평가와 사유가 각각 상수 이름으로 저장된다. 변경 후에는 만족 평가와 `NULL`인 사유가 조회된다. |

## 7. 최종 ERD 검토와 DDL 검증

2026년 12월 20일 별도 MySQL 8.0.36 인스턴스에서 V1 SQL을 직접 실행했다. 스키마와 데이터 동작에 대한 53개 검증 항목이 통과했다.

| 검토 대상 | 확인 결과 |
| --- | --- |
| 스키마 | 4개 테이블, 55개 컬럼, 외래 키 3개를 확인했다. 옷과 상품 사이즈의 실측 컬럼 10개씩은 모두 선택 입력이다. |
| 선택값과 기본값 | 실측을 비운 옷은 미평가로 저장됐다. 가격 미입력과 0원이 구분됐고, 사이즈가 없는 상품도 저장됐다. |
| 중복과 동시 쓰기 | 두 연결에서 같은 소셜 계정 등록, 같은 상품의 사이즈 추가, 사이즈 추가와 수정이 각각 겹쳤을 때 중복 쓰기가 거부됐다. 표기를 바꾸면 정규화 값도 바뀌었다. |
| 삭제와 참조 | 상품을 논리 삭제해도 사이즈가 남고, 원본 사이즈를 물리 삭제해도 옷장 복사본은 유지됐다. 자식 행이 있는 부모의 삭제는 거부됐다. 탈퇴 도중 오류 후 롤백하면 먼저 지운 행도 복원됐다. |
| 앱에서 검사할 값 | `CHECK` 제약이 없음을 확인했다. 직접 SQL로 음수 가격이 저장되는 것을 확인한 뒤 롤백했다. 가격·실측 범위와 평가·사유 조합은 API 검증이 필요하다. |

2026년 12월 22일 별도 MySQL 8.0.36에서 V1과 V2를 차례로 실행했다. 5개 테이블, 62개 컬럼, 외래 키 4개를 확인했다. 이미지 변경과 대기 기록의 동시 커밋·롤백, 중복 키 거부, 재시도 대상 선별, 연속 교체, 대기 행이 있는 회원의 삭제 차단을 포함한 SQL 검사 14건이 통과했다.

**남은 검증**은 목표 버전인 MySQL 8.4에서 Flyway 적용, Hibernate 매핑과 Auditing, 실제 API의 소유자·삭제 여부 검사 및 중복 오류 처리, 세션과 이미지 삭제, 스케줄러의 재시도다. 위 결과에는 애플리케이션 동작이나 조회 성능 측정이 포함되지 않는다.
