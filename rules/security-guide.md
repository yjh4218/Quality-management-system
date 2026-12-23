# 🔒 QMS 보안 가이드 (security-guide.md)

**목적**: Spring Security 기반 인증/인가 체계, 세션 운영 규칙, API 보호 정책, 민감 정보 관리를 표준화하여  
일관되고 유지보수가 쉬운 보안 구조를 유지한다.  
**대원칙**: 모든 API는 기본적으로 인증 필요. 예외 허용 경로만 명시적으로 열 것.

---

## 1. 역할(Role) 체계 (RBAC)

### 1-1. 역할 정의

| Role | 한국어 명칭 | 접근 범위 |
|------|-----------|---------|
| `ADMIN` | 관리자 | 전체 기능 + 시스템 설정 + 사용자 관리 |
| `QUALITY` | 품질팀 | 문서관리, 부적합관리, 감사관리 전체 |
| `MANUFACTURER` | 제조사 | 본인 관련 건만 조회/입력 (`sharedWithManufacturer=true` 항목) |

### 1-2. RBAC 적용 규칙

```java
// Controller 메서드 레벨 권한 적용 표준
@RestController
@RequestMapping("/api/claims")
public class ClaimController {

    // 전체 조회: ADMIN, QUALITY만 허용
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY')")
    public ResponseEntity<List<ClaimDto>> getAllClaims(...) { ... }

    // 제조사 공유 건 조회: MANUFACTURER도 허용
    @GetMapping("/shared")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUALITY', 'MANUFACTURER')")
    public ResponseEntity<List<ClaimDto>> getSharedClaims(...) { ... }

    // 삭제: ADMIN만 허용
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteClaim(@PathVariable Long id) { ... }
}
```

---

## 2. Spring Security 설정 표준

### 2-1. SecurityConfig 구성 (실제 구현: `config/SecurityConfig.java`)

- 모든 API 기본 인증 필요. 로그인은 폼 로그인(`/api/auth/login`), 로그아웃은 `/api/auth/logout`
- 서버 세션(Spring Session JDBC) + 쿠키. 세션 고정 보호, 사용자당 동시 세션 최대 5개
- CSRF 보호 사용: `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 전달
- 상태 변경 요청(`/api/**`)은 Origin/Referer 허용 목록 검증
- 메서드 권한은 `@PreAuthorize`, 관리자 판정은 역할 목록에서 `ROLE_ADMIN` 정확 비교(부분 일치 금지)

### 2-2. 허용 경로 관리 원칙

- **추가 시**: PR + 코드 리뷰 후 반영 (임의 추가 금지)
- 인증 없는 경로 목록은 `SecurityConfig`의 `permitAll` 선언이 기준
- 신규 공개 API 필요 시 SecurityConfig에 명시적으로 추가하고 주석으로 사유 기재

---

## 3. 세션 표준

| 항목 | 값 |
|------|-----|
| 쿠키 이름 | `QMS_SESSION_V2` |
| 속성(운영) | `HttpOnly`, `Secure`, `SameSite=None`, 만료 30분 |
| 속성(로컬) | `HttpOnly`, `SameSite=Lax` |
| 저장 | Spring Session JDBC |

토큰(JWT) 방식은 사용하지 않는다.

---

## 4. API 보안 표준

### 4-1. 엔드포인트 설계 원칙

| 원칙 | 내용 |
|------|------|
| 인증 기본값 | 모든 엔드포인트는 인증 필요. 예외만 명시 |
| 역할 검증 | `@PreAuthorize`를 Controller 메서드마다 명시 |
| 데이터 격리 | MANUFACTURER는 `sharedWithManufacturer=true` 데이터만 접근 |
| Soft Delete | 삭제 API는 물리 삭제 금지, `is_deleted=true` 처리만 허용 |

### 4-2. API 응답 표준 (에러 포맷)

```java
// 표준 에러 응답 DTO
public record ApiErrorResponse(
    int status,       // HTTP 상태코드
    String code,      // 내부 오류 코드 (예: "CLM-001")
    String message,   // 사용자 표시 메시지 (한국어)
    String timestamp  // ISO-8601
) {}

// GlobalExceptionHandler 예시
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(AccessDeniedException e) {
        return ResponseEntity.status(403).body(
            new ApiErrorResponse(403, "AUTH-002", "접근 권한이 없습니다.", now())
        );
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(EntityNotFoundException e) {
        return ResponseEntity.status(404).body(
            new ApiErrorResponse(404, "DATA-001", e.getMessage(), now())
        );
    }
}
```

### 4-3. MANUFACTURER 데이터 격리 패턴

```java
/**
 * 제조사 사용자의 데이터 접근 제어
 * - MANUFACTURER 역할은 자신과 관련된 sharedWithManufacturer=true 항목만 조회 가능
 * - 비즈니스 근거: 제조사에게 민감 내부 정보(원가, 전체 클레임 목록) 노출 방지
 */
@Service
public class ClaimService {

    public List<ClaimDto> getClaims(Authentication auth) {
        UserPrincipal user = (UserPrincipal) auth.getPrincipal();

        if (user.getRole() == Role.MANUFACTURER) {
            // 제조사: 공유 허용된 건만 반환
            return claimRepository.findByManufacturerCodeAndShared(
                user.getManufacturerCode(), true
            );
        }
        // ADMIN, QUALITY: 전체 반환
        return claimRepository.findAllActive(); // is_deleted=false 조건 포함
    }
}
```

---

## 5. 민감 정보 관리 (Secrets Management)

### 5-1. 절대 금지 사항

```
❌ 절대 코드 또는 Git에 포함 금지:
   - APP_ENCRYPTION_SECRET_KEY, APP_AUDIT_HMAC_KEY 값
   - DB 비밀번호
   - Supabase API Key
   - 외부 API Key 전체
```

### 5-2. 환경별 설정 분리

```
backend/src/main/resources/
├── application.properties          # 공통 (민감 정보 없음)
├── application-local.properties    # 로컬 개발 (Git 추적, H2 DB)
└── application-prod.properties     # 운영 (환경변수 참조만)
```

```properties
# application-prod.properties 예시 (값 없음, 환경변수 참조)
spring.datasource.url=${SUPABASE_URL}
spring.datasource.password=${SUPABASE_KEY}
app.encryption.secret-key=${APP_ENCRYPTION_SECRET_KEY}
cors.allowed-origins=${CORS_ALLOWED_ORIGINS}
```

### 5-3. .gitignore 필수 항목

```gitignore
# 환경 변수 파일
.env
.env.local
.env.production

# 로컬 설정 (민감 정보 포함 가능)
backend/src/main/resources/application-local.properties

# 빌드 산출물
backend/target/
frontend/dist/
```

---

## 6. CORS 설정 표준

- 허용 출처는 `cors.allowed-origins`(`CORS_ALLOWED_ORIGINS`) 정확한 목록만 사용. 와일드카드 금지
- 세션 쿠키를 보내야 하므로 credentials 허용
- 구현: `config/SecurityConfig.java`의 `corsConfigurationSource()`

---

## 7. 보안 체크리스트 (배포 전 필수 확인)

```
□ APP_ENCRYPTION_SECRET_KEY(16자 이상), APP_AUDIT_HMAC_KEY 환경변수 등록 확인
□ 운영 DB 비밀번호 환경변수 처리 확인
□ application-prod.properties에 하드코딩된 비밀 정보 없음
□ 인증 불필요 경로가 최소화되어 있음 (화이트리스트 검토)
□ ADMIN 전용 엔드포인트에 @PreAuthorize("hasRole('ADMIN')") 적용
□ MANUFACTURER 접근 시 데이터 격리 로직 동작 확인
□ CORS allowed-origins에 운영 프론트 도메인만 등록됨
□ Git 커밋 이력에 민감 정보 포함 여부 확인 (git log 검토)
```
