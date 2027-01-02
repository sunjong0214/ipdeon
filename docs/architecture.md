# 입던 백엔드 아키텍처

백엔드는 **단일 Gradle 모듈**로 빌드하고 Spring Boot 애플리케이션 하나로 배포한다. 옷장, 사이즈 비교, 상품 저장처럼 함께 변경되는 기능을 도메인별 패키지로 묶는다. 각 패키지 안에서는 계층별로 역할을 나누고, 저장소와 외부 연동에는 헥사고날 아키텍처의 포트와 어댑터를 선택적으로 적용한다.

## 도메인 모델과 JPA 엔티티를 분리하는 이유

옷장에 저장할 정보와 사이즈를 비교할 때 필요한 정보는 다르다. 예를 들어 옷 사진을 여러 장 저장하도록 DB 구조를 바꿔도 유사도 계산은 그대로 동작해야 한다. 반대로 계산 방식을 바꿀 때 옷장 테이블까지 바꿀 이유도 없다.

JPA 엔티티는 테이블과의 매핑을 담당한다. 도메인 모델은 기능에 필요한 값과 규칙을 표현하며 JPA에 의존하지 않는다. 두 모델의 필드나 클래스 수를 일대일로 맞출 필요는 없다. 단순 조회는 화면에 필요한 값만 조회할 수 있다.

## 기능 안에서의 역할

| 패키지 예시 | 역할 |
| --- | --- |
| `presentation` | 컨트롤러가 HTTP 요청을 받고 응답을 구성한다. |
| `application` | 서비스가 사용자 접근 범위를 확인하고 트랜잭션과 도메인 호출을 조율한다. |
| `domain` | 비즈니스 규칙과 값 객체를 정의한다. 저장이 필요하면 도메인 모델을 다루는 저장소 인터페이스를 둔다. |
| `infrastructure` | 저장소 구현체가 Spring Data JPA를 사용하고, 매퍼가 도메인 모델과 JPA 엔티티 사이의 변환을 담당한다. |

컨트롤러는 서비스를 직접 호출할 수 있다. 모든 서비스에 인터페이스와 유스케이스 클래스를 만들거나, 계층을 지날 때마다 같은 필드의 DTO를 만들지는 않는다.

## 적용 예시

### 업무 테이블과 세션 테이블

[Flyway V1](../backend/src/main/resources/db/migration/V1__create_ipdeon_tables.sql)으로 업무 테이블 네 개를 생성하고 [V2](../backend/src/main/resources/db/migration/V2__create_pending_image_deletions.sql)로 이미지 삭제 대기 테이블을 추가한다. [V3.1](member-withdrawal.md)은 사진 작업을 추적한다. [V3와 V4](measurement-migration.md)는 실측 행 이전과 기존 컬럼 제거를 분리한다. 백엔드를 구성할 때 MySQL용 Flyway 모듈을 포함하고 Hibernate는 `ddl-auto=validate`로 매핑을 검증한다. Spring Session JDBC의 테이블은 선택한 버전의 MySQL 스키마를 별도로 적용하고, 같은 테이블을 두 초기화 경로에서 중복 생성하지 않도록 한다.

### 세션과 쿠키의 만료 시각

[로그인 유지 기간](api-design.md#로그인-유지-기간)에 맞춰 Spring Session JDBC의 비활동 한도는 `spring.session.timeout=7d`, 브라우저의 `SESSION` 쿠키는 `Max-Age=604800`으로 설정한다. 서버는 세션별 마지막 접근 시각을 기준으로 만료를 판정한다. 재배포 시 남은 기간을 유지한다.

[Spring Session의 쿠키 설정](https://docs.spring.io/spring-session/reference/guides/java-custom-cookie.html)은 쿠키를 발급할 때 적용된다. [기본 필터](https://github.com/spring-projects/spring-session/blob/main/spring-session-core/src/main/java/org/springframework/session/web/http/SessionRepositoryFilter.java)는 유효한 세션 ID가 그대로면 매번 쿠키를 다시 쓰지 않는다. 인증된 요청으로 서버 만료가 연장될 때 응답의 `Set-Cookie`도 갱신하도록 구현한다. 로그아웃·탈퇴 시에는 현재 브라우저의 쿠키를 삭제하고 이전 세션을 다시 발급하지 않는다.

구현 후 [로그인 유지 검증](wardrobe-mvp.md#로그인-유지-검증)에서 서버 만료 시각, 응답 쿠키, 브라우저를 다시 열었을 때의 로그인 상태를 함께 확인한다.

### 로그인 성공 시 CSRF 토큰 준비

카카오·구글 로그인 직후 같은 세션에서 첫 조회 요청이 겹치면 두 요청이 각각 CSRF 토큰을 만들고 같은 세션 속성을 삽입할 수 있다. [Spring Security의 인증 처리](https://docs.spring.io/spring-security/reference/servlet/authentication/architecture.html)에서 기존 토큰을 정리한 뒤 실행되는 `SocialLogin.success`에서 요청 속성의 `CsrfToken.getToken()`을 호출한다. 이때 지연된 생성을 완료하면 Spring Session JDBC가 리다이렉트 응답을 보내기 전에 인증 정보와 CSRF 토큰을 저장한다.

브라우저는 기존대로 `GET /api/v1/me`에서 토큰을 받는다. [Spring Security의 요청별 마스킹](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)으로 응답 문자열이 달라질 수 있다. [로그인 직후 CSRF 검증](wardrobe-mvp.md#로그인-직후-csrf-검증)에서는 첫 조회 전후에 저장된 속성과 각 응답 토큰으로 로그아웃할 수 있는지를 확인한다.

### API 응답과 예외 처리

컨트롤러는 성공 시 응답 DTO를 반환한다. 201의 `Location`이나 204처럼 상태·헤더를 지정할 때는 `ResponseEntity`를 사용한다. [오류 응답 형식](api-design.md#7-오류와-구현-전-확인-사항)은 웹 계층에서 [Spring ProblemDetail](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html)로 만든다. 도메인에는 HTTP 타입을 두지 않는다.

`@RestControllerAdvice`에서 MVC 예외와 비즈니스 예외를 변환한다. `setProperty`로 넣은 `code`와 `errors`는 JSON 최상위에 표시한다. 컨트롤러에 도달하기 전에 Spring Security가 반환하는 401·403에도 같은 오류 생성 규칙을 적용한다.

[소셜 로그인 실패와 취소](api-design.md#소셜-로그인-실패와-취소)는 OAuth2 로그인 실패 핸들러에서 구분하고 01 로그인 화면으로 리다이렉트한다. 명시적인 사용자 취소만 조용히 처리한다. 실패 원인을 진단할 수 있도록 서버 로그에는 제공자와 실패 단계, 원인 코드를 기록한다. 인가 코드, 토큰, 세션 ID, 콜백 URL 원문은 기록하지 않는다.

#### 사진 응답 중 연결 종료 검증

응답 전송이 이미 불가능하면 새 오류 본문을 쓰지 않는다. 아래 1~3과 6은 `AsyncRequestNotUsableException`을 받은 상황이다.

| 번호 | 입력 | 기대 결과 |
| --- | --- | --- |
| 1 | 내 옷 사진 전송 중 원인이 Tomcat의 `ClientAbortException` | DEBUG 기록, ERROR 없음 |
| 2 | 저장 상품 사진 전송 중 예외 체인 안에 `ClientAbortException` 포함 | DEBUG 기록, ERROR 없음 |
| 3 | PNG 응답 일부를 보낸 뒤 연결 종료 | 기존 응답 유지, JSON 추가 전송과 변환 예외 없음 |
| 4 | 응답 전 사진 파일 읽기 실패 | ERROR와 500 `INTERNAL_ERROR`, 저장 경로 미노출 |
| 5 | 응답 전 DB 조회 실패 | ERROR와 500 `INTERNAL_ERROR`, 내부 정보 미노출 |
| 6 | 클라이언트 종료를 확인할 수 없는 응답 전송 실패 | ERROR 유지, 추가 응답 없음 |
| 7 | 개발 화면에서 옷장과 저장 상품 목록 진입 | 취소 후 정상 사진 표시, 연결 종료에 따른 ERROR와 변환 예외 없음 |
| 8 | 배포 빌드에서 정상 조회와 로딩 중 탭 이동 | 정상 사진 표시, 중단된 요청에도 연결 종료에 따른 ERROR와 변환 예외 없음 |

### PATCH 요청에서 필드 생략과 null 구분

옷과 저장 상품의 [부분 수정](api-design.md#부분-수정은-patch로-확정)에서 생략과 `null`을 구분해야 하는 필드에는 [`JsonNullable<T>`](https://github.com/OpenAPITools/jackson-databind-nullable)를 쓴다. 사용 범위는 `presentation`의 PATCH 요청 DTO와 그 안의 사이즈·실측 DTO로 한정한다. Jackson 3용 `JsonNullableJackson3Module`이 JSON 본문과 멀티파트의 `data`를 읽는 매퍼에 적용되는지 확인한다.

| 요청에서 받은 값 | 요청 DTO의 상태 | 처리 |
| --- | --- | --- |
| 키 생략 | `JsonNullable.undefined()` | 해당 필드의 변경을 요청하지 않는다. |
| 명시적 `null` | `JsonNullable.of(null)` | 브랜드·상품 URL·가격·사이즈 표기·불만족 사유·개별 실측은 지울 수 있다. 이름·대분류처럼 `null`을 허용하지 않는 필드는 400으로 거절한다. |
| 값 전달 | `JsonNullable.of(value)` | 검증 후 반영한다. 가격 `0`도 값이다. |

요청을 변환할 때 `isPresent()`로 키가 왔는지 먼저 확인한다. 처음부터 `orElse(null)`로 풀면 생략과 삭제를 구분할 수 없다. 서비스에는 변경 대상과 값을 구분해 전달한다. 도메인과 JPA 엔티티, 등록 요청과 응답에는 이 타입을 사용하지 않는다. 별도 범용 PATCH 처리기는 만들지 않는다.

구현 후에는 [수정 시나리오](api-design.md#부분-수정은-patch로-확정)로 요청 바인딩을 검증하고, PATCH 직후 같은 리소스를 GET으로 다시 조회한다. 수정한 값과 생략한 값이 모두 기대대로 남았는지, 400으로 거절한 요청이 기존 값을 바꾸지 않았는지 확인한다.

### 이미지 업로드와 저장소 분리

[이미지 통합 업로드](api-design.md#이미지-통합-업로드)에서 컨트롤러는 멀티파트의 `data`를 JSON 요청과 같은 DTO로 읽고 `image`를 파일로 받는다. 서비스는 `ImageStorage` 인터페이스를 통해 파일을 저장·삭제한다. 저장소 업체별 코드는 `infrastructure`에 두고 옷과 상품에는 이미지 식별자만 저장한다. 저장소를 바꿔도 등록·수정 요청 형식은 유지할 수 있다.

서버는 저장 전에 파일 개수, 크기와 실제 이미지 형식을 확인한다. 전체 요청 크기 한도는 5MB 파일에 JSON과 멀티파트 헤더를 더한 요청도 통과하도록 설정한다. [업로드 경계값 검증](wardrobe-mvp.md#이미지-업로드-검증)에서 멀티파트 처리 중 용량을 초과한 경우에도 413과 `ProblemDetail`이 반환되는지 확인한다.

[이미지 조회](api-design.md#이미지-조회와-파일-관리)에서는 옷이나 상품의 ID로 `imageUrl`을 만든다. 목록이나 상세 JSON을 만들 때 파일을 읽지 않는다. 이미지 GET 요청에서 서비스가 현재 회원 소유의 활성 항목과 이미지 식별자를 확인한 뒤에만 `ImageStorage`를 통해 파일을 읽는다. 웹 계층은 파일의 미디어 타입을 설정하고 본문으로 전송한다. 저장소의 내부 키와 서명된 URL은 클라이언트에 전달하지 않는다.

기존 사진을 교체할 때마다 재사용하지 않는 새 키로 파일을 저장한다. 파일 키는 다른 항목과 공유하지 않는다. DB 변경이 롤백되면 이전 파일을 유지하고 새 파일만 정리한다. [파일 삭제 검증](wardrobe-mvp.md#이미지-삭제-검증)에서 교체 전후의 파일과 DB 연결을 함께 확인한다.

### 이미지 삭제 재시도

DB에서 A를 B로 교체한 직후 서버가 종료되면 A를 지우는 코드가 실행되지 않을 수 있다. 저장소가 삭제를 끝냈어도 응답이 늦으면 서버는 성공 여부를 모른다. 그래서 삭제할 키를 변경 시점에 MySQL에 남긴다.

1. **변경과 함께 기록한다.** 옷·상품의 사진을 교체하거나 제거하거나 항목을 논리 삭제할 때, 해당 회원의 활성 행에서 기존 키 A를 읽고 같은 트랜잭션에서 [삭제 대기 행](domain-model.md#v2-이미지-삭제-대기)을 추가한다. 원본의 키를 B 또는 `NULL`로 변경한다. 동시에 교체할 때는 기존 키가 여전히 A인지 확인하고, 변경되지 않은 행에 대한 삭제 작업은 남기지 않는다. 첫 사진 등록과 개별 사이즈 삭제에는 이전 파일을 지울 일이 없다.
2. **커밋 후 바로 시도한다.** DB 트랜잭션을 종료한 뒤 대기 행에 기록된 A만 삭제한다. 성공하거나 파일이 이미 없음을 확인하면 별도 트랜잭션에서 대기 행을 지운다. 같은 작업이 두 번 실행돼도 현재 사진 B에 영향을 주지 않는다.
3. **실패한 작업을 다시 실행한다.** 실패하면 `retry_count`를 늘리고 `next_attempt_at`을 뒤로 미룬다. Spring의 `@Scheduled` 작업이 실행 시각이 지난 행을 `next_attempt_at, id` 순으로 나눠 처리한다. 커밋 직후 서버가 종료된 경우도 이 경로로 복구한다. 권한 부족이나 반복 실패는 운영자가 원인을 확인할 수 있도록 작업 ID와 오류 유형을 남긴다. 실패 횟수만으로 행을 버리지 않는다.

**회원 탈퇴는 별도 처리한다.** 해당 회원의 대기 중인 이전 파일도 재시도 시각을 기다리지 않고 정리 대상에 포함한다. 현재 이미지와 대기 이미지 삭제를 모두 확인하고 모든 세션을 무효화해야 탈퇴 완료를 알린다. 일반 변경 요청의 [성공 응답 기준](api-design.md#이전-이미지-삭제-실패)을 그대로 적용하지 않는다.

[회원 탈퇴 구현과 검증](member-withdrawal.md)에서 회원 단위 동시 요청 처리, 격리와 복원, 커밋 이후 재시도를 다룬다.

### 내 옷 사진 구현 설계

[사진 기능 검증표 56건](wardrobe-mvp.md#내-옷-사진-기능-검증)에 따라 검증한다. 07 내 옷장, 08 상세, 09 등록·수정 화면과 해당 API가 대상이다. 저장 상품의 생성과 이미지 조회는 [상품 저장 검증표](save-compared-product.md)에서 다룬다.

#### 확정한 세 가지 결정

| 항목 | 선택 | 적용 범위 |
| --- | --- | --- |
| ① 개발 저장소 | A · 로컬 파일 시스템 | 비공개 폴더를 사용한다. 배포용 저장소 업체는 배포 전에 결정한다. |
| ② 업로드 중단 | B · V3.1부터 업로드 추적 | 쓰기 전 작업 기록을 남기고 연결과 함께 해제한다. 중단된 작업은 자동 복구하고 추적 도입 전 파일은 수동 점검한다. |
| ③ 삭제 재시도 | B · 실패할수록 간격 증가 | 커밋 직후 바로 시도한다. 매 실패 시점을 기준으로 1분, 5분, 15분, 이후 60분씩 다음 시각을 예약한다. 성공 또는 파일 부재 확인 시 종료한다. |

**강제 종료 시점에 따른 복구 차이**

- 새 파일 B를 쓴 뒤 DB 커밋 전에 프로세스가 종료되면 기존 사진 A가 유지된다. B의 업로드 기록이 남으면 참조 확인 후 자동 정리한다. 추적 도입 전 파일은 다음과 같이 점검한다. 쓰기를 멈추고 진행 중인 작업이 끝난 뒤 저장소 파일을 옷·저장 상품의 전체 키 및 삭제 대기 키와 대조해 미연결 후보를 수동 확인한다. 논리 삭제 행에 남은 키는 별도로 조사한다. 대조 결과만으로 파일을 자동 삭제하지 않는다.
- 커밋 후 종료되면 새 사진 B가 연결되고 이전 사진 A의 삭제 작업이 DB에 남는다. 재시작 후 스케줄러가 A만 정리한다.
- 업로드 추적 기록이 없으면 미연결 파일 소유자를 DB만으로 판별하기 어려울 수 있다. 파일명만으로 소유자를 추측해 삭제하지 않는다.

#### 구현 구조

| 위치 | 책임 |
| --- | --- |
| wardrobe/presentation · ClothingController, ClothingPatchRequest, ClothingResponse | 기존 JSON 처리 유지. multipart용 메서드에서 같은 DTO로 data를 해석하고 누락·중복·예상 밖 파트를 검사한다. removeImage는 PATCH만 허용한다. 등록·수정·상세와 목록에서 같은 규칙으로 imageUrl을 만든다. |
| common/web · ApiExceptionHandler, UploadExceptionHandler | 잘못된 파트·JSON·파일 개수는 400, 크기 초과는 413, 미지원 형식은 415로 구분한다. 컨트롤러 진입 전의 멀티파트 오류도 실제 HTTP로 확인한다. |
| wardrobe/application · ClothingCreateService, ClothingUpdateService, ClothingDeleteService | 등록·수정·논리 삭제를 조율한다. 기존 변경용 행 잠금을 유지하고 옷 정보와 사진 변경 여부를 독립적으로 판단한다. 사진만 변경해도 수정 시각이 갱신된다. |
| wardrobe/application · ClothingImageQueryService | 회원 ID와 옷 ID로 활성 옷의 사진 키만 조회한다. 키가 있을 때만 저장소에서 읽는다. 교체와 읽기가 엇갈려 예전 파일이 없으면 최신 DB 연결을 한 번 다시 확인한다. |
| wardrobe/infrastructure · ClothingEntity, 조회·저장 어댑터 | image_key와 삭제 시각을 갱신한다. 상세 응답에 사진 유무를 공급한다. 옷의 실측·핏 도메인에는 업로드 파일이나 저장소 SDK를 넣지 않는다. |
| image/application · ImageValidator, ImageStorage, ImageUploadService | 웹 계층에서 변환한 HTTP Part의 파일 형식과 크기를 검사한다. 새 키로 저장하고 트랜잭션 롤백 시 새 파일을 정리한다. |
| image/infrastructure · LocalImageStorage, PendingImageDeletionRepository | 설정한 비공개 디렉터리에 서버가 새로 발급한 키로 저장한다. 요청 파일명을 경로로 쓰지 않는다. 기존 V2 테이블로 삭제 대기 기록을 관리한다. |
| image/application · ImageDeletionService 및 Spring 스케줄러 | 커밋 직후 처리와 재시도에 동일한 삭제 절차를 사용한다. 파일이 이미 없어도 완료 처리한다. 대기 키로만 삭제하고 작업 결과는 별도 트랜잭션에 반영한다. |
| frontend/src/wardrobe | ClothingPhotoField에서 기존 사진 유지·새 파일 선택·제거·되돌리기를 구분한다. ClothingForm, clothingChanges.ts, clothes.ts와 연결한다. ClothingCard와 ClothingDetail은 사진 또는 기본 그림을 표시한다. DeleteClothingDialog는 사진이 함께 지워짐을 안내한다. |

#### 교체 실행 순서

1. 세션과 CSRF를 확인하고 파트 구조, 파일 크기와 실제 이미지 내용을 검증한다. ImageIO와 TwelveMonkeys WebP 플러그인으로 파일을 읽어 확인한다. 변환·압축·메타데이터 제거 없이 원본을 저장한다.
2. 수정 트랜잭션에서 기존 PESSIMISTIC_WRITE 조회로 본인 소유의 활성 옷을 잠근다. 생략·null을 구분해 변경 후 옷 정보를 검증한다. 기존 키 A는 이 시점에 얻는다.
3. 새 키 B를 발급하고 롤백 정리를 준비한 뒤 파일을 저장한다. 파일 크기와 형식 검사는 잠금 전에 마친다. 로컬 파일 쓰기가 끝날 때까지 잠금이 유지되므로 원격 저장소를 도입할 때 다시 검토한다.
4. DB에는 B를 연결하고 A의 삭제 작업을 같은 트랜잭션에 넣는다. 사진 제거·옷 삭제는 B 대신 NULL을 넣는다. 최초 등록·추가에는 이전 키가 없다.
5. 롤백이 확정되면 B만 정리한다. 즉시 정리에 실패하면 별도 트랜잭션에서 B를 삭제 대기로 기록한다. 커밋 결과가 불명확할 때는 B를 지우지 않고 DB 연결을 재확인한다.
6. 커밋 후 대기 중인 A의 삭제를 시도한다. 삭제 결과 기록까지 실패하더라도 이미 커밋된 사용자 요청의 성공을 유지한다. 재시도는 next_attempt_at, id 순서로 제한된 건수씩 실행한다.
7. 구현 활성화 전에 기존 삭제 행의 잔존 키를 확인한다. 활성 키와 중복되거나 소유·저장 위치를 확인할 수 없는 파일은 자동 삭제하지 않는다. 실제 데이터 정리는 이 설계 승인과 별개다.

#### 확정한 세부 기준

- 스케줄러는 1분마다 기한이 된 작업을 최대 50건씩 읽는다. 5회 연속 실패 시 경고를 남기고 권한 거부는 즉시 경고한다. 이는 확정한 재시도 간격과 별개의 운영 설정이다.
- 이미지의 MIME과 실제 형식이 다르거나 파일이 손상되면 415로 거절한다. 실제 형식을 우선해 허용하는 대안은 호환성이 높지만 OpenAPI의 파트 제약을 다시 검토해야 한다.
- 사진 없는 옷에서 사진만 제거하면 200과 현재 상세를 반환하고 수정 시각을 유지한다. 400은 클라이언트 오류를 감지하기 쉽지만 동일한 제거 요청을 반복하면 오류가 발생한다.
- 세부 기대값은 검증표의 P07·P08·P10·P20·P28·P40·P42를 확인한다.

### 저장 전 입력 검증

등록과 수정에 같은 백엔드 검증 규칙을 적용한다. [실측 테이블의 CHECK](domain-model.md#check-제약-적용-범위확정)는 Flyway에서 관리한다. DB가 소수 자릿수를 변환하기 전에 원래 값으로 검사한다.

- [상품 가격](wardrobe-mvp.md#상품-가격-검증)은 입력한 경우 0원 이상인 정수인지, `Integer` 범위에 속하는지 확인한다. 미입력과 0원을 구분한다.
- [실측](wardrobe-mvp.md#실측-입력-검증)은 비교하거나 저장하기 전에 입력값이 0.1~300.0cm 범위이고 소수점 첫째 자리 이내인지 확인한다. 가격과 실측 모두 원래 입력값의 자릿수를 검증하기 전에 반올림하거나 버리지 않는다.
- 지원하는 Enum 값만 허용한다. [핏 평가](wardrobe-mvp.md#실측과-핏-평가-검증)가 `DISLIKE`일 때만 불만족 사유를 저장할 수 있다. `LIKE` 또는 `UNRATED`로 바꾸면 사유를 비운다.

직접 SQL로 값을 변경하면 애플리케이션 검증을 거치지 않으므로 데이터 보정 시에도 같은 기준을 확인한다.

### 상품 사이즈의 정규화

저장 전 비교와 중복 검사에서 표기의 앞뒤 공백을 제거하고 대문자로 통일해 비교한다. 빈 입력은 `NULL`로 저장한다. MySQL의 기본 `TRIM`은 일반 공백을 제거하므로 탭이나 줄바꿈 등은 저장 전에 애플리케이션에서 제거한다.

`ProductSizeEntity`는 표시용 `size_label`만 쓴다. MySQL이 [중복 검사용 컬럼](domain-model.md#중복-검사와-복합-유일-제약확정)을 계산한다. `normalized_size_label`을 조회용 필드로 매핑하면 `@Column(insertable = false, updatable = false)`를 적용한다. 구현 후 같은 입력에 대해 사전 검사와 DB 제약이 일치하는지 확인한다.

### 사이즈 표기 교환

[저장 상품 PATCH](api-design.md#사이즈-표기-교환)는 한 트랜잭션에서 처리한다. M과 L을 직접 순서대로 바꾸면 첫 UPDATE에서 기존 표기와 충돌할 수 있다. 복합 유일 제약을 유지하면서 다음 순서로 교환한다.

1. 회원 소유의 활성 상품과 사이즈를 조회하고 요청의 ID를 확인한다. 요청에서 생략한 행을 포함해 변경 후의 전체 표기를 계산한다. 정규화한 표기가 중복이면 409로 거부한다.
2. 교환에 참여하는 기존 행의 `size_label`만 임시로 `NULL`로 바꾸고 `flush()`한다. 최종 표기는 별도로 보관한다. 이 단계에서는 커밋하지 않는다.
3. 같은 행에 ID별 최종 표기를 넣고 나머지 요청 변경과 상품 수정 시각을 함께 반영한다. 실측 변경 요청이 없으면 각 행의 실측은 유지한다. 저장에 실패하면 임시 변경까지 전부 롤백한다.

구현 후에는 [교환 검증 사례](wardrobe-mvp.md#상품별-사이즈-중복-검증)로 SQL 실행 순서와 재조회 결과를 확인한다. 임시 `NULL`은 DB 내부 처리에만 쓰며 표기 미입력 개수 정책에는 영향을 주지 않는다.

### 동시 요청의 중복 처리

서비스는 저장 전에 [두 복합 키](domain-model.md#중복-검사와-복합-유일-제약확정)로 기존 데이터를 확인한다. 저장 중 유일 제약 위반이 발생하면 어떤 제약에서 충돌했는지 구분한다.

- 같은 소셜 계정의 첫 로그인 요청이 겹치면 회원 생성에 실패한 트랜잭션을 롤백한 뒤, 같은 제공자와 사용자 ID로 먼저 등록된 회원을 다시 조회해 로그인한다.
- 같은 상품의 사이즈가 중복되면 먼저 저장된 실측을 유지하고 기존 사이즈 수정을 안내한다. 추가와 수정에 같은 규칙을 적용한다.

다른 무결성 오류는 위 두 중복 상황과 구분해 처리한다.

### 생성 시각과 수정 시각 관리

영속성 계층에 `@MappedSuperclass`로 선언한 `BaseTimeEntity`를 두고 회원, 옷, 저장 상품, 상품 사이즈의 JPA 엔티티가 상속한다. Spring Data JPA Auditing을 활성화하고 `BaseTimeEntity`에 `AuditingEntityListener`를 등록한다. `createdAt`에는 `@CreatedDate`, `updatedAt`에는 `@LastModifiedDate`를 적용한다. 두 컬럼 모두 DB 기본값이 없으므로 처음 저장할 때 생성 시각과 수정 시각을 함께 채운다.

`deletedAt`은 옷과 저장 상품 엔티티에만 두고 논리 삭제 시 직접 설정한다. 도메인 모델에는 비즈니스 규칙에 필요한 시각만 전달한다. 벌크 업데이트를 사용할 때는 쿼리에서 `updated_at`도 명시적으로 갱신한다. [시간 컬럼 검증 사례](domain-model.md#시간-컬럼-검증-사례)를 참고한다.

[최신 수정순 목록](api-design.md#목록-정렬은-최신-수정순)은 저장 상품의 `updated_at`을 기준으로 정렬한다. 상품 자체의 필드가 그대로여도 사이즈를 추가·수정·삭제하면 같은 트랜잭션에서 부모 상품의 수정 시각까지 갱신한다. 상세 조회나 재비교는 수정 시각을 바꾸지 않는다.

### Enum 문자열 매핑

[Enum 대상 컬럼](domain-model.md#enum-저장-방식확정)은 Flyway에서 `VARCHAR`로 정의한다. JPA 엔티티의 각 Enum 필드에 `@Enumerated(EnumType.STRING)`과 `@JdbcTypeCode(SqlTypes.VARCHAR)`를 함께 적용한다. 도메인 모델에는 JPA나 Hibernate 어노테이션을 붙이지 않는다.

[Hibernate 공식 가이드](https://docs.hibernate.org/stable/orm/introduction/html_single/)에 따르면 MySQL에서 문자열 Enum의 기본 매핑은 `ENUM`이다. [Hibernate의 매핑 변경 안내](https://docs.hibernate.org/orm/6.5/migration-guide/)에 따라 JDBC 타입을 명시해 Flyway 스키마와 맞춘다. 구현 후 MySQL에서 실제 컬럼 타입과 저장·재조회 결과를 확인한다.

새 옷의 핏 평가가 생략되면 생성 시 `FitStatus.UNRATED`를 지정한다. Flyway에도 같은 기본값을 둔다. 기존 옷을 수정할 때는 평가를 명시적으로 지운 경우에만 `UNRATED`로 되돌리고, 평가와 무관한 수정에서는 기존 상태와 사유를 보존한다.

### 실측 저장과 복원

옷은 `ClothingEntity`에서 `ClothingMeasurementEntity`를 일대다로 관리한다. 등록 시 입력한 부위만 저장한다. 수정 시 부모의 쓰기 잠금을 얻고 같은 트랜잭션에서 실측을 읽어 변경된 값만 반영한다. 빠진 행은 추가하고 지운 행은 `orphanRemoval`로 제거한다. 대분류가 바뀌면 공통 부위도 새 입력 기준으로 초기화한다. 논리 삭제 시 실측 행을 유지한다.

실측만 바뀌면 부모의 `markUpdated()`로 수정 시각 갱신을 유도한다. `BigDecimal.compareTo`로 66.0과 66을 같은 값으로 처리한다. 목록은 활성 옷 요약을 정렬해 읽고, 결과가 있으면 해당 ID의 실측을 한 번 더 읽어 부모별로 묶는다. 상세는 한 벌의 실측만 읽는다.

구매 후 등록은 `ClothingCreateService`에서 `ProductRepository.lockPurchaseSource`를 호출한다. 상품 수정·삭제와 같은 순서로 본인의 활성 상품과 해당 사이즈를 잠근 뒤 새 사진과 옷을 저장한다. [실측](domain-model.md#실측-저장-방식확정)은 사용자가 확인한 최종값으로 저장하며 원본 ID는 남기지 않는다.

`MeasurementMapper`는 옷의 대분류 또는 해당 사이즈가 속한 상품의 대분류를 받아 `TopMeasurement`와 `BottomMeasurement` 중 하나로 복원한다. 총장과 밑단 단면은 공통이므로 입력된 부위만으로 대분류를 추측하지 않는다. 실측 전체가 비어 있어도 미입력 상태를 유지한다. 도메인 타입에는 JPA 어노테이션을 붙이지 않는다.

### 비교 상품 저장

`savedproduct`의 `SizeInput`과 `ProductSize`가 비교와 저장에 공통인 실측 변환과 사이즈 중복 검사를 담당한다. 표기가 없는 행은 중복 검사에서 제외한다. `ProductService`는 로그인한 회원 ID를 사용한다. `ImageUploadService`에 파일 저장과 롤백 정리를 맡기고 `ProductRepositoryAdapter`가 상품, 입력 순서대로 생성한 사이즈, 각 사이즈의 실측을 한 트랜잭션에서 저장한다. `MeasurementMapper`의 부위 코드와 측정 방식을 옷장과 공유한다. 기존 테이블과 유일 제약을 사용한다.

### 저장 상품 목록·상세 조회

`ProductQueryService`가 읽기 전용 트랜잭션으로 조회한다. `ProductQueryAdapter`는 로그인한 회원의 삭제되지 않은 상품에 사이즈를 왼쪽 조인한다. 목록에서는 실측을 읽지 않고, 상세에서만 실측을 함께 조회해 옷장과 같은 `MeasurementMapper`로 변환한다. 목록과 상세 모두 SQL 한 번으로 조회한다. 사이즈 ID로 행을 구분해 표기가 비어 있는 사이즈도 유지한다.

`SavedProducts`는 목록과 상세의 조회 키를 분리하고 대분류 필터를 유지한다. 비교 화면을 유지한 채 상품을 열어 비교 결과로 돌아갈 때 재계산하지 않는다. 저장 성공 시 목록을 무효화하고 상세 404는 목록을 다시 읽어 안내한다. [검증 데이터 28건](saved-product-query.md)에 기대 동작을 정리했다.

### 저장 상품 수정·삭제

`ProductUpdateService`와 `ProductDeleteService`는 본인 소유의 활성 상품에 쓰기 잠금을 건 다음 변경한다. 편집 화면을 열어 두는 동안에는 잠그지 않는다. 같은 필드는 나중에 잠금을 얻어 성공한 요청의 값이 남는다. 먼저 삭제가 완료되면 이후 수정과 삭제는 404다.

`ProductPatchRequest`는 생략과 명시적 null을 구분한다. `ProductChanges`가 현재 상세에 입력을 합쳐 사이즈 소속, 삭제 목록, 최종 표기와 실측을 검증한다. `ProductRepositoryAdapter`가 변경된 사이즈만 반영하고 상품 수정 시각을 갱신한다. 일반 수정은 API가 다루는 실측만 바꾸고 대분류 변경은 이전 분류의 실측을 모두 초기화한다. 사진 처리와 실패 시 정리는 기존 업로드·삭제 서비스를 사용한다.

`ProductEditForm`은 새 상품 저장과 기본 입력을 공유하고 별도 화면에서 사이즈와 사진을 편집한다. `productChanges`가 변경된 필드와 삭제한 사이즈 ID를 계산한다. 수정 성공 시 상세를 교체하고 목록을 갱신한다. 상품을 수정하거나 삭제해도 기존 비교 결과를 다시 계산하지 않는다. [검증 데이터 50건](saved-product-edit.md)에 기대 결과를 정리했다.

### 사이즈표 인식

`sizechart`는 옷장과 이미지 검증기를 공유한다. `SizeChartRecognitionService`는 검증 후 메모리 한도를 차감하고 `ChartReader`로 원문을 얻는다. `GeminiClient`가 고정 지시문과 출력 스키마, HTTP 통신을 담당한다. `OptionResolver`는 미해결 좌표만 추가 질문 대상으로 고르고 근거를 대조한다. `SizeChartNormalizer`는 원문에 있는 값으로 비교 초안을 구성한다. DB 트랜잭션이나 영속 저장소를 사용하지 않는다.

### 사이즈 비교

[비교 API](api-design.md#3-자동-비교와-기준-옷-추천)는 하나로 유지하고 서비스에서 상품 입력 준비, 비교 대상 선택, 유사도 계산을 분리한다. 직접 입력은 요청의 대분류와 사이즈를 사용한다. 저장 상품은 로그인한 회원의 활성 상품에서 현재 대분류와 사이즈를 읽어 같은 비교 로직에 전달한다.

1. 서비스가 로그인한 사용자의 옷장에서 삭제되지 않은 옷만 조회한다. 자동 비교는 같은 대분류의 옷 전체를, 기준 옷 추천은 지정한 한 벌을 대상으로 한다. 옷의 ID와 이름은 결과를 해당 옷에 연결할 때 사용한다.
2. 비교 로직은 [MVP 비교 규칙](wardrobe-mvp.md#비교-규칙)에 따라 같은 대분류의 옷과 상품 사이즈를 한 쌍씩 비교한다. 각 쌍에서 양쪽 모두 실측이 있는 부위의 차이를 구한다. 공통 부위가 없는 쌍은 계산기를 호출하지 않고 순위에서 제외한다.
3. `MeasurementComparator`가 단일값의 부호 있는 차이를 구하고 `RangeMatcher`가 허리 포함·겹침·경계·범위 밖을 구분한다. 양쪽 모두 밴딩이면 양 끝의 절대 차이 평균을 한 부위로 합산한다. `SimilarityCalculator`는 합과 개수를 보존하고 두 분수의 교차 곱으로 반올림 전 점수를 비교한다.
4. `ComparisonRanker`가 [우선순위와 평균](size-comparison.md)으로 공동 1위를 선택한다. 점수가 없는 범위 판정은 순위에서 제외한다. `ComparisonService`는 읽기 전용 트랜잭션에서 조회한 후보를 모든 사이즈에 재사용한다. 핏 평가와 부위 수는 동점 해소에 사용하지 않는다. 직접 입력과 인식 후 확인한 초안, 저장 상품 모두 같은 비교 경로를 사용한다.

`ComparisonService.compareSaved`는 읽기 전용 트랜잭션에서 `ProductQueryService`로 상품을 조회하고 사이즈 ID와 실측을 공통 계산에 전달한다. 새 상품의 사이즈 ID는 null이다. 프론트엔드는 `ComparisonView`의 기준 옷 선택과 결과 카드를 공유한다. `SavedComparison`은 새 상품 초안과 별도로 기준 옷을 관리하며 최신 옷장 목록을 읽는다. 상품과 기준 옷을 함께 요청해 404가 발생하면 상품이 남아 있는 경우에만 기준을 해제하고 자동 비교한다. [검증 데이터 30건](saved-product-recompare.md)을 참고한다.

### 옷 정보 수정

도메인 객체를 수정한 뒤 서비스가 저장소에 저장을 요청한다. 저장소 구현체는 트랜잭션 안에서 변경 내용을 JPA가 관리하는 엔티티에 반영한다. 도메인 객체만 변경하면 JPA의 변경 감지가 동작하지 않는다.

매핑 과정에서 수정 대상이 아닌 값이 사라지지 않는지 확인한다. 예를 들어 실측을 입력하지 않은 옷에 표기 사이즈 M만 추가했다면 다시 조회해도 실측은 비어 있어야 한다.

### 내 옷 상세 조회·수정·삭제 구현 설계

등록 이후의 [옷장 관리 검증표](wardrobe-mvp.md#내-옷-상세-조회수정삭제-검증)에 적용할 설계다. 기존 DB 컬럼과 API 경로를 유지한다. 이번 범위는 사진 없는 옷의 상세 조회, JSON 부분 수정, 논리 삭제다.

| 요청 | 처리와 응답 |
| --- | --- |
| `GET /api/v1/clothes/{clothingId}` | `ClothingQueryService`에서 읽기 전용 트랜잭션으로 조회한다. 200과 상세 정보, `Cache-Control: no-store`를 반환한다. 조회로 수정 시각을 갱신하지 않는다. |
| `PATCH /api/v1/clothes/{clothingId}` | `ClothingUpdateService`에서 기존 옷과 변경값을 합쳐 검증하고 저장한다. 200과 수정된 상세 정보, `Cache-Control: no-store`를 반환한다. |
| `DELETE /api/v1/clothes/{clothingId}` | `ClothingDeleteService`에서 `deleted_at`을 기록한다. 커밋 성공 시 본문 없이 204를 반환한다. 다른 옷과 원본 상품은 유지한다. |

**인증과 접근 권한.** `ClothingController`는 세션에서 회원 ID를 가져온다. 모든 경로에서 옷 ID, 회원 ID, `deleted_at IS NULL`을 함께 검사한다. 타인 소유·삭제·미존재는 `ClothingNotFound`로 통일하고 웹 계층에서 404 `NOT_FOUND`와 “대상을 찾을 수 없어요.”, 빈 `errors`를 반환한다. 비로그인·만료는 401, 로그인 상태의 변경 요청에서 CSRF 검증 실패는 403이다.

**부분 수정.** [기존 PATCH 규칙](#patch-요청에서-필드-생략과-null-구분)에 따라 `ClothingPatchRequest`와 `MeasurementPatchRequest`에서만 `JsonNullable`을 사용한다. Jackson 3 모듈 등록과 실제 역직렬화를 검증한다. `ClothingChanges`는 변경 여부와 값을 라이브러리와 무관한 형태로 전달한다. 대분류가 바뀌면 공통 부위까지 모두 초기화한 뒤 새로 전달한 실측만 반영한다. 같은 대분류면 생략된 값은 유지한다. 만족·미평가로 바꾸면 이전 불만족 사유를 지우고, 이때 새 사유까지 지정하면 요청 전체를 거절한다. 모든 검증을 통과한 새 `Clothing`을 기존 행에 반영한다.

**빈 변경 요청.** 편집 전후 값이 같으면 저장 버튼을 비활성화한다. 직접 `{}`를 보내도 소유권과 삭제 여부를 확인한다. 현재 값과 변경 결과가 동일하면 관리 중인 엔티티에 다시 대입하지 않고 200과 현재 상세를 반환한다. 수정 시각과 목록 정렬은 유지된다.

**실측 매핑.** `Measurement`를 sealed interface로 두고 `TopMeasurement`와 `BottomMeasurement`가 각각 여섯 부위를 표현한다. [실측 저장과 복원](#실측-저장과-복원)에 따라 `MeasurementMapper`가 실측 행과 도메인 사이를 변환한다. 등록 및 목록 조회도 함께 회귀 검증한다. 실측이 전부 비어 있어도 대분류는 유지하고 API에 `measurements: {}`를 반환한다. 비교용 공통 변환은 사이즈 비교 기능에서 다룬다.

**동시 변경.** `ClothingRepository`의 변경용 조회를 `ClothingRepositoryAdapter`와 `ClothingJpaRepository`에서 `PESSIMISTIC_WRITE`로 구현한다. 수정·삭제 트랜잭션 안에서 잠금을 획득한 후 최신 상태에 요청을 적용하고 커밋 또는 롤백으로 잠금을 해제한다. 목록·상세 조회와 사용자의 편집 시간에는 쓰기 잠금을 잡지 않는다. 같은 필드의 연속 수정은 나중에 잠금을 얻어 성공한 변경이 남는다. 이전 화면에서 시작된 편집을 별도 버전으로 감지하지 않는다.

**화면과 캐시.** 07 목록의 `ClothingCard`에서 08 `ClothingDetail`로 이동한다. 09 `ClothingForm`과 `MeasurementFields`는 등록·수정에 공통으로 사용하고 `clothingChanges.ts`가 최초 상세값과 입력값의 차이를 계산한다. `DeleteClothingDialog`는 옷 이름과 복구 불가 안내를 표시한다. `useClothes.ts`에서 목록과 상세 캐시를 구분한다. 등록·수정 응답으로 상세 캐시를 채우고 목록만 갱신해 등록 직후 추가 상세 요청을 피한다. 삭제 성공 또는 404 시 대상 상세 캐시를 제거하고 목록으로 돌아간다. 401은 입력과 계정 캐시를 비우고, 403은 세션과 토큰을 재확인하고 변경 요청을 자동 재전송하지 않는다.

**사진 기능 도입 전후의 차이**. 도입 전 논리 삭제된 행에는 `image_key`가 남아 있을 수 있어 시작 시 잔존 건수와 공유 여부를 확인한다. 현재는 옷을 삭제할 때 키를 비우고 [삭제 재시도 정책](#이미지-삭제-재시도)에 따라 이전 파일을 정리한다.
