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

현재는 첫 화면, 서버 연결 확인, DB 초기화와 인증 전 요청 차단까지 구현했다. 소셜 로그인과 옷장·비교·저장 기능은 아직 구현 전이다.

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
| `backend` | `.\gradlew.bat clean build` | 실행 JAR과 인증·CSRF 응답. Docker가 실행 중이면 Testcontainers가 MySQL 8.4에서 마이그레이션과 세션 저장도 검증한다. Docker가 없으면 DB 테스트 두 건을 건너뛴다. |
| `frontend` | `npm.cmd run build` | TypeScript 타입 검사와 Vite 배포용 빌드 |

## 데이터베이스

[전체 ERD](docs/erd.svg) · [Flyway V1 업무 테이블](backend/src/main/resources/db/migration/V1__create_ipdeon_tables.sql) · [V2 이미지 삭제 대기](backend/src/main/resources/db/migration/V2__create_pending_image_deletions.sql) · [검증 결과](docs/domain-model.md#7-최종-erd-검토와-ddl-검증)

V1은 회원, 옷, 저장 상품, 상품 사이즈를 위한 MySQL 업무 테이블을 생성한다. V2는 [이전 사진 삭제 재시도](docs/architecture.md#이미지-삭제-재시도)에 필요한 파일 키를 보관한다. Spring Session JDBC가 제공하는 MySQL 스크립트로 세션 테이블 두 개를 별도로 초기화한다. Hibernate는 매핑만 검증한다. 조회용 인덱스는 기능 구현 후 실제 SQL과 실행 계획을 확인해 결정한다.

## 작업과 병합

`main`에서 작업 브랜치를 만들고 변경에 맞는 검증을 마친 후 병합한다.

| 변경 범위 | 예시 | 병합 방식 |
| --- | --- | --- |
| 주요 기능이나 핵심 동작 변경 | 소셜 로그인, 계정별 옷장 접근, 사이즈 추천 기준 변경 | PR에 변경 이유와 검증 결과를 남기고 `main`에 병합 |
| 영향 범위가 작은 작업 | 오탈자 수정, 화면 여백 조정, 동작을 바꾸지 않는 이름 정리 | PR 없이 작업 브랜치를 `main`에 직접 병합 가능 |

변경한 줄이 적어도 추천 결과나 데이터 접근 권한이 달라지면 주요 변경으로 다룬다. AI 코드 리뷰는 PR 생성 여부와 관계없이 개발자가 요청할 때만 진행한다.
