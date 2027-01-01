# 입던 (ipdeon)

온라인에서 사려는 옷의 사이즈표를 내 옷장에 등록한 옷의 실측과 비교해, 원하는 핏에 가까운 사이즈를 찾는 반응형 웹 서비스다.

[AI와 함께한 기획·설계 기록](docs/ai-collaboration.md)에서 MVP 범위와 추천 규칙, 데이터 모델을 정할 때 검토한 대안과 최종 판단을 확인할 수 있다.

## 저장소 구조

프론트엔드와 백엔드를 하나의 Git 저장소에서 관리한다. API와 화면이 함께 바뀌는 기능은 같은 작업 브랜치에서 개발한다.

| 경로 | 역할 |
| --- | --- |
| [backend/](backend/) | Java 21, Spring Boot 기반 API |
| [frontend/](frontend/) | React, TypeScript, Vite 기반 웹 화면 |
| [docs/](docs/) | [MVP 명세](docs/wardrobe-mvp.md) · [화면 목록과 사용자 흐름](docs/screen-flow.md) · [와이어프레임](docs/screen-flow.md#와이어프레임-살펴보기) · [백엔드 아키텍처](docs/architecture.md) · [도메인과 ERD](docs/domain-model.md) · [AI 개발 원칙](docs/ai-development.md) |

## API 설계

[화면별 API와 요청 예시](docs/api-design.md) · [OpenAPI 3.1 명세](docs/openapi.yaml)

사이즈 비교는 결과만 계산한다. 상품 저장은 입력한 모든 사이즈를 보관하고, 구매 후 옷장 등록은 선택한 한 사이즈를 독립된 옷으로 복사한다.

카카오·구글 로그인, 회원 생성, 세션 확인·갱신, 현재 기기 로그아웃, [내 옷장 목록 조회](docs/api-design.md#옷장과-저장-상품의-전체-목록-조회)와 [내 옷 직접 등록](docs/wardrobe-mvp.md#내-옷-직접-등록-검증)을 구현했다. 사이즈 비교 탭에서 첫 옷을 등록하면 선택한 대분류의 옷 수가 갱신된다. 내 옷장 탭에서 등록하면 방금 저장한 옷의 상세 정보를 확인하고 목록으로 돌아갈 수 있다.

`POST /api/v1/clothes`로 직접 등록할 때 옷 이름과 대분류만 필수다. 등록 직후의 상세 화면은 등록 응답을 사용한다. 사진을 첨부할 때는 multipart로, 그 외에는 JSON으로 보낸다.

내 옷장의 카드를 선택하면 [상세 조회·수정·삭제](docs/wardrobe-mvp.md#내-옷-상세-조회수정삭제-검증)를 할 수 있다. `/api/v1/clothes/{clothingId}`에서 GET으로 상세를 읽고 PATCH로 변경한 항목만 저장한다. 대분류를 바꾸면 총장과 밑단을 포함한 기존 실측을 모두 지운다. DELETE는 옷을 논리 삭제하며 사용자 복구 기능은 제공하지 않는다. [범위 입력과 사이즈 비교](docs/size-comparison.md)는 새 상품의 [사이즈표를 인식](docs/size-chart-recognition.md)하거나 직접 입력해 사용한다. `POST /api/v1/comparisons`로 각 사이즈와 가장 비슷한 옷을 찾거나 기준 옷에 맞는 사이즈를 추천받는다. 결과에서 [상품 저장](docs/save-compared-product.md)을 선택하면 상품명과 비교한 모든 사이즈를 저장한다. 브랜드·가격·URL·상품 사진 한 장은 선택 사항이다. 저장 후에는 기준 옷과 비교 결과를 유지한다. 사이즈 비교 탭에서 [저장한 상품 목록과 상세](docs/saved-product-query.md)를 열거나 저장 직후 해당 상품을 바로 볼 수 있다. 상세에서 [상품과 사이즈를 수정하거나 삭제](docs/saved-product-edit.md)할 수 있다. 기존 비교 결과와 기준 옷은 유지한다. [다시 비교하기](docs/saved-product-recompare.md)로 저장한 실측과 현재 옷장을 비교할 수 있다. [내 옷장에 등록하기](docs/purchase-to-wardrobe.md)에서 구매한 사이즈를 선택하고 실측을 확인해 옷 한 벌을 추가한다. 상단 계정 메뉴에서 [회원 탈퇴](docs/member-withdrawal.md)를 확인하면 해당 입던 계정과 데이터를 영구 삭제하고 모든 기기의 세션을 종료한다.

사이즈표 인식을 사용하려면 백엔드 환경변수 `GEMINI_API_KEY`를 설정한다. 키가 없어도 직접 입력과 비교는 가능하다. 인식 버튼을 누르면 선택한 이미지가 Google Gemini 3.1 Flash-Lite로 전송되고 API 비용이 발생할 수 있다. 한국 시간 기준 회원별 하루 20장으로 제한하며 단일 서버 재시작 시 초기화된다.

옷마다 [사진 한 장](docs/wardrobe-mvp.md#내-옷-사진-기능-검증)을 등록·교체·제거할 수 있다. JPEG·PNG·WebP 원본을 최대 5MB(5,242,880바이트)까지 저장한다. 백엔드의 `IPDEON_IMAGE_DIR`은 DB별로 분리한 비공개 영구 폴더로 지정한다. 기본값은 `~/.ipdeon/images`다.

사진 교체·제거 또는 옷 삭제가 커밋되면 이전 파일을 삭제하고 실패 시 재시도한다. 새 업로드는 쓰기 전부터 추적한다. 강제 종료 시 재시작 후 [중단된 작업을 복구](docs/member-withdrawal.md)한다. 추적 도입 전 미연결 파일은 소유권 확인이 필요하다.

## 로컬 실행

JDK 21(`JAVA_HOME`), MySQL 8.4, Node.js 24와 npm을 준비한다. 아래 명령은 저장소 루트에서 연 PowerShell 창 두 개에서 각각 실행한다.

### 1. 백엔드

처음에는 비어 있는 개발용 DB와 해당 DB의 테이블을 생성·변경할 수 있는 계정을 준비한다. 기본 주소는 `jdbc:mysql://localhost:3306/ipdeon`이다. 다른 주소를 쓰면 실행 전에 `DB_URL` 환경 변수를 지정한다.

```powershell
Set-Location backend
$env:DB_USERNAME = 'ipdeon'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL 비밀번호' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = 'local'
.\gradlew.bat bootRun
```

[서버 상태](http://localhost:8080/actuator/health)가 `{"status":"UP"}`이면 준비된 상태다. 로컬 프로필에서는 [Swagger UI](http://localhost:8080/swagger-ui/index.html)에서 구현한 컨트롤러를 확인할 수 있다. 설계한 API 전체는 [OpenAPI 명세](docs/openapi.yaml)에 있다.

#### 카카오·구글 로그인 활성화

기본 `local` 프로필은 키 없이 서버를 실행할 때 사용한다. 이 경우 로그인 버튼을 누르면 로그인 실패 안내가 표시된다. 실제 로그인에는 다음 두 콜백 주소를 각각 등록하고 백엔드에서 `oauth` 프로필을 함께 켠다.

| 제공자 | 로컬 웹 앱의 리다이렉트 URI | 백엔드 환경변수 |
| --- | --- | --- |
| [카카오 로그인](https://developers.kakao.com/docs/ko/kakaologin/rest-api) | `http://localhost:5173/login/oauth2/code/kakao` | REST API 키 `KAKAO_CLIENT_ID`, 해당 키의 `KAKAO_CLIENT_SECRET` |
| [Google OpenID Connect](https://developers.google.com/identity/openid-connect/openid-connect) | `http://localhost:5173/login/oauth2/code/google` | 웹 애플리케이션용 `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` |

카카오는 REST API 키에서 카카오 로그인을 활성화한다. 구글은 `openid` 범위만 요청한다. 테스트용 앱이라면 로그인할 계정의 접근 권한도 확인한다. 아래 명령은 앞에서 DB 변수를 설정한 뒤 `backend`에서 실행한다. 키를 소스나 프론트엔드 환경변수에 넣지 않는다.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local,oauth'
$env:KAKAO_CLIENT_ID = Read-Host '카카오 REST API 키'
$env:KAKAO_CLIENT_SECRET = [System.Net.NetworkCredential]::new('', (Read-Host '카카오 시크릿' -AsSecureString)).Password
$env:GOOGLE_CLIENT_ID = Read-Host '구글 클라이언트 ID'
$env:GOOGLE_CLIENT_SECRET = [System.Net.NetworkCredential]::new('', (Read-Host '구글 시크릿' -AsSecureString)).Password
.\gradlew.bat bootRun
```

브라우저에서 `http://localhost:5173`으로 접속한다. 포트나 호스트를 바꾸면 등록한 주소도 일치시킨다. 로그인 버튼은 [카카오 디자인 리소스](https://developers.kakao.com/tool/resource/login)와 [Google 브랜드 리소스](https://developers.google.com/identity/branding-guidelines)를 사용한다.

### 2. 프론트엔드

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev
```

[첫 화면](http://localhost:5173)에서 ‘서버 연결됨’을 확인한다. Vite는 `/api`, 소셜 로그인 시작·콜백과 `/actuator/health`를 백엔드로 전달한다. 백엔드 주소를 바꾸려면 Vite 실행 전에 `BACKEND_URL`을 지정한다. 기본값은 `http://127.0.0.1:8080`이다.

Windows x64에서 기존 Node.js 버전을 유지하려면 위 npm 명령 두 개를 아래와 같이 실행할 수 있다.

```powershell
npm.cmd exec --yes --package=node-win-x64@24 --package=npm@11 -- npm ci
npm.cmd exec --yes --package=node-win-x64@24 --package=npm@11 -- npm run dev
```

### 빌드와 테스트

| 실행 위치 | 명령 | 확인 범위 |
| --- | --- | --- |
| `backend` | `.\gradlew.bat clean build` | 실행 JAR과 인증·CSRF 응답, 옷 등록·변경 규칙. MySQL 8.4에서 마이그레이션, 회원 생성, 로그인 콜백, 세션과 쿠키, 회원별 옷 등록·조회·수정·삭제와 동시 변경을 검증한다. |
| `frontend` | `npm.cmd test` | Node.js 24 내장 테스트로 세션 조회, 로그아웃, 옷장 응답, 허리 입력과 비교 요청·응답 확인 |
| `frontend` | `npm.cmd run build` | TypeScript 타입 검사와 Vite 배포용 빌드 |

DB 테스트는 기본적으로 Docker와 Testcontainers를 사용한다. 별도 MySQL로 실행하려면 **테스트 전용 DB**를 준비하고 `IPDEON_TEST_DB_URL`, `IPDEON_TEST_DB_USERNAME`, `IPDEON_TEST_DB_PASSWORD`를 설정한다. 지정한 DB에는 마이그레이션과 테스트 회원·세션이 남는다. Docker와 별도 테스트 DB가 모두 없으면 DB 테스트를 건너뛴다. V2부터 이전하는 검증에는 Docker 또는 같은 테스트 계정의 **별도 빈 DB** 주소 `IPDEON_MIGRATION_TEST_DB_URL`을 사용한다. 로그인 테스트는 로컬에서 제공자 응답을 모의하므로 실제 키가 필요 없다.

## 데이터베이스

[전체 ERD](docs/erd.svg) · [Flyway V1 업무 테이블](backend/src/main/resources/db/migration/V1__create_ipdeon_tables.sql) · [V2 이미지 삭제 대기](backend/src/main/resources/db/migration/V2__create_pending_image_deletions.sql) · [검증 결과](docs/domain-model.md#7-최종-erd-검토와-ddl-검증)

V1은 회원, 옷, 저장 상품, 상품 사이즈를 위한 MySQL 업무 테이블을 생성한다. V2는 [이전 사진 삭제 재시도](docs/architecture.md#이미지-삭제-재시도)에 필요한 파일 키를 보관한다. [실측 이전](docs/measurement-migration.md)은 V3에서 두 실측 테이블을 생성하고 데이터를 대조한다. V4의 기존 컬럼 제거는 전환 검증 후 별도로 적용한다. Spring Session JDBC가 제공하는 MySQL 스크립트로 세션 테이블 두 개를 별도로 초기화한다. Hibernate는 매핑만 검증한다. 조회용 인덱스는 기능 구현 후 실제 SQL과 실행 계획을 확인해 결정한다.

기본 Flyway 대상은 `3.1`이다. [V3.1](backend/src/main/resources/db/migration/V3_1__track_image_operations.sql)은 업로드와 탈퇴 사진 처리를 추적한다. **이미 V4를 적용했다면** [기존 DB 이전 절차](docs/measurement-migration.md#적용-순서)에 따라 V3.1을 한 번만 추가 적용한다.

## 작업과 병합

`main`에서 작업 브랜치를 만들고 변경에 맞는 검증을 마친 후 병합한다.

| 변경 범위 | 예시 | 병합 방식 |
| --- | --- | --- |
| 주요 기능이나 핵심 동작 변경 | 소셜 로그인, 계정별 옷장 접근, 사이즈 추천 기준 변경 | PR에 변경 이유와 검증 결과를 남기고 `main`에 병합 |
| 영향 범위가 작은 작업 | 오탈자 수정, 화면 여백 조정, 동작을 바꾸지 않는 이름 정리 | PR 없이 작업 브랜치를 `main`에 직접 병합 가능 |

변경한 줄이 적어도 추천 결과나 데이터 접근 권한이 달라지면 주요 변경으로 다룬다. AI 코드 리뷰는 PR 생성 여부와 관계없이 개발자가 요청할 때만 진행한다.
