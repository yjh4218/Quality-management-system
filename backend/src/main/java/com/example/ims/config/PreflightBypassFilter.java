package com.example.ims.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;

/**
 * [기능 정의] 프록시/CDN 환경에서의 CORS Preflight 우회, CSRF Origin/Referer 검증, HTTP 메서드/콘텐츠 타입 복원을 담당하는 최상위 서블릿 필터입니다.
 *
 * [주요 역할]
 * - 허가된 공식 Origin(`ALLOWED_ORIGINS` 및 `cors.allowed-origins` 설정)에 대해서만 `Access-Control-Allow-*` 응답 헤더를 주입합니다.
 * - `OPTIONS` Preflight 요청은 `_method` 파싱 및 Spring Security 인증 필터 진입 전에 즉시 200 OK로 종결합니다.
 * - 상태 변경 메서드(POST, PUT, DELETE, PATCH — `_method` 오버라이드 포함)에 대해 Origin 및 Referer 출처를 검증하여 미허가 Cross-Origin 요청을 403 Forbidden으로 차단합니다.
 * - `POST + _method` 파라미터 오버라이드 및 `text/plain` Content-Type을 `application/json;charset=UTF-8`로 투명하게 래핑하여 프록시 제약을 우회합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `Ordered.HIGHEST_PRECEDENCE`로 Spring Security 필터 체인보다 먼저 실행됩니다.
 * - [유지보수 경고] `ALLOWED_ORIGINS`, `isAllowedOrigin`, `SecurityConfig.isOriginAllowed`, `SecurityConfig.corsConfigurationSource` 간 허용 도메인 정책이 분산되어 있으므로 도메인 추가/변경 시 반드시 함께 점검해야 합니다.
 * - [유지보수 경고] `isAllowedOrigin`은 `localhost`, `127.0.0.1` 및 `.kro.kr`, `.pages.dev`, `.hf.space` 서픽스를 허용하므로, 호스팅 도메인 변경 시 보안 범위를 재검토해야 합니다.
 * - [사내 이관 전환 가이드] 이 필터는 외부 무료 호스팅 프록시(Cloudflare Pages ↔ Hugging Face)의 Cross-Origin 제약을 우회하기 위한 임시 계층입니다. 사내 동일 도메인/리버스 프록시 환경으로 이관 시 환경변수 `APP_SECURITY_PREFLIGHT_BYPASS_ENABLED=false` 1줄로 즉시 비활성화하는 것을 권장합니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig` (CORS 및 Origin/Referer 검증 필터)
 * - `RateLimitFilter`, `PerformanceLoggingFilter` (`HIGHEST_PRECEDENCE + 1`)
 */
@Component
@ConditionalOnProperty(name = "app.security.preflight-bypass.enabled", havingValue = "true", matchIfMissing = false)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PreflightBypassFilter implements Filter {

    private static final Set<String> LOCAL_DEV_ORIGINS = Set.of(
        "http://localhost:5173",
        "http://127.0.0.1:5173"
    );

    @org.springframework.beans.factory.annotation.Value("${cors.allowed-origins:}")
    private String configuredAllowedOrigins;

    @org.springframework.beans.factory.annotation.Value("${app.security.preflight-bypass.method-override-enabled:false}")
    private boolean methodOverrideEnabled;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.core.env.Environment env;

    private volatile Set<String> mergedAllowedOrigins;

    /**
     * 설정 프로퍼티(`cors.allowed-origins`)에서 와일드카드를 제외한 정확한 허용 Origin 집합만 반환합니다.
     * 로컬 개발 Origin(`http://localhost:5173`, `http://127.0.0.1:5173`)은 `dev`/`local` 프로파일에서만 허용합니다.
     *
     * @return 정확한 허용 Origin 문자열 불변 집합
     */
    private Set<String> getMergedAllowedOrigins() {
        if (mergedAllowedOrigins == null) {
            synchronized (this) {
                if (mergedAllowedOrigins == null) {
                    Set<String> set = new java.util.HashSet<>();
                    if (env != null) {
                        List<String> active = java.util.Arrays.asList(env.getActiveProfiles());
                        if (active.contains("dev") || active.contains("local")) {
                            set.addAll(LOCAL_DEV_ORIGINS);
                        }
                    }
                    if (configuredAllowedOrigins != null && !configuredAllowedOrigins.trim().isEmpty()) {
                        for (String part : configuredAllowedOrigins.split(",")) {
                            String trimmed = part.trim().toLowerCase();
                            if (!trimmed.isEmpty() && !trimmed.contains("*")) {
                                set.add(trimmed);
                            }
                        }
                    }
                    mergedAllowedOrigins = Collections.unmodifiableSet(set);
                }
            }
        }
        return mergedAllowedOrigins;
    }

    /**
     * 요청의 `Origin`이 정확한 허용 목록(`getMergedAllowedOrigins()`)에 일치하는지 엄격히 판별합니다.
     *
     * @param origin 검사할 Origin 헤더 값
     * @return 허용된 출처이면 `true`, null/공백 또는 미허가 출처이면 `false`
     */
    private boolean isAllowedOrigin(String origin) {
        if (origin == null || origin.trim().isEmpty()) {
            return false;
        }
        return getMergedAllowedOrigins().contains(origin.trim().toLowerCase());
    }

    /**
     * `Referer` 헤더 URL에서 스킴, 호스트, 비표준 포트를 포함한 Origin 문자열을 추출합니다.
     *
     * @param referer HTTP `Referer` 헤더 값
     * @return 추출된 Origin 문자열 (파싱 불가 또는 빈 값인 경우 `null`)
     */
    private String extractOriginFromReferer(String referer) {
        if (referer == null || referer.trim().isEmpty()) return null;
        try {
            java.net.URI uri = java.net.URI.create(referer.trim());
            if (uri.getHost() == null) return null;
            int port = uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + (port > 0 && port != 80 && port != 443 ? ":" + port : "");
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * CORS 헤더 주입, `OPTIONS` Preflight 즉시 응답, 상태 변경 요청의 Origin/Referer CSRF 검증, `_method` 및 `text/plain` 요청 래핑을 수행합니다.
     *
     * @param req   서블릿 요청
     * @param res   서블릿 응답
     * @param chain 다음 필터 체인
     * @throws IOException      입출력 오류 발생 시
     * @throws ServletException 서블릿 처리 오류 발생 시
     */
    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        // Origin 헤더 대소문자 무관 추출
        String origin = request.getHeader("Origin");
        if (origin == null || origin.trim().isEmpty()) {
            origin = request.getHeader("origin");
        }

        boolean isAllowed = isAllowedOrigin(origin);

        // [1] 허가된 공식 도메인에 대해서만 정확한 CORS 헤더 주입
        if (isAllowed) {
            response.setHeader("Access-Control-Allow-Origin", origin.trim());
            response.setHeader("Access-Control-Allow-Credentials", "true");
            response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS, PATCH");
            response.setHeader("Access-Control-Allow-Max-Age", "3600");
            response.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type, X-Requested-With, X-XSRF-TOKEN, X-Recipient-Confirm, Accept, Origin, Access-Control-Request-Method, Access-Control-Request-Headers");
            response.setHeader("Access-Control-Expose-Headers", "Set-Cookie, Authorization, XSRF-TOKEN, X-XSRF-TOKEN, X-Response-Time-Millis, x-response-time-millis, ETag, Content-Disposition");
        }

        // [2] OPTIONS Preflight 요청은 _method 파싱 전 즉시 200 OK 반환 (Security 인증 필터 간섭 차단)
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }

        // [보안 S-1 / P1-1] GET/HEAD 요청에는 _method 오버라이드를 어떤 경우에도 적용하지 않음
        String requestMethod = request.getMethod();
        boolean isGetOrHead = "GET".equalsIgnoreCase(requestMethod) || "HEAD".equalsIgnoreCase(requestMethod);
        String methodParam = (!isGetOrHead && methodOverrideEnabled) ? request.getParameter("_method") : null;
        String effectiveMethod = requestMethod;
        if (methodParam != null && !methodParam.trim().isEmpty()) {
            effectiveMethod = methodParam.trim();
        }
        boolean isMutating = "POST".equalsIgnoreCase(effectiveMethod) || "PUT".equalsIgnoreCase(effectiveMethod)
                || "DELETE".equalsIgnoreCase(effectiveMethod) || "PATCH".equalsIgnoreCase(effectiveMethod);

        if (isMutating) {
            if (origin != null && !isAllowed) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"error\": \"Forbidden\", \"message\": \"Cross-Origin CSRF 검증에 실패하였습니다.\"}");
                return;
            }
            String referer = request.getHeader("Referer");
            if (origin == null && referer != null) {
                String refererOrigin = extractOriginFromReferer(referer);
                if (refererOrigin != null && !isAllowedOrigin(refererOrigin)) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"error\": \"Forbidden\", \"message\": \"Cross-Origin CSRF(Referer) 검증에 실패하였습니다.\"}");
                    return;
                }
            }
        }

        // [3] Non-OPTIONS 실제 데이터 요청에 대해서만 _method 파라미터 오버라이드 적용
        final String overrideMethod = (methodParam != null && !methodParam.trim().isEmpty()) 
                ? methodParam.toUpperCase().trim() 
                : null;

        HttpServletRequest wrappedRequest = request;

        if (overrideMethod != null || (request.getContentType() != null && request.getContentType().toLowerCase().startsWith("text/plain"))) {
            wrappedRequest = new HttpServletRequestWrapper(request) {
                @Override
                public String getMethod() {
                    if (overrideMethod != null) {
                        return overrideMethod;
                    }
                    return super.getMethod();
                }

                @Override
                public String getContentType() {
                    String contentType = super.getContentType();
                    if (contentType != null && contentType.toLowerCase().startsWith("text/plain")) {
                        return "application/json;charset=UTF-8";
                    }
                    return contentType;
                }

                @Override
                public String getHeader(String name) {
                    if ("Content-Type".equalsIgnoreCase(name)) {
                        String contentType = super.getContentType();
                        if (contentType != null && contentType.toLowerCase().startsWith("text/plain")) {
                            return "application/json;charset=UTF-8";
                        }
                    }
                    return super.getHeader(name);
                }

                @Override
                public Enumeration<String> getHeaders(String name) {
                    if ("Content-Type".equalsIgnoreCase(name)) {
                        String contentType = super.getContentType();
                        if (contentType != null && contentType.toLowerCase().startsWith("text/plain")) {
                            return Collections.enumeration(List.of("application/json;charset=UTF-8"));
                        }
                    }
                    return super.getHeaders(name);
                }
            };
        }

        chain.doFilter(wrappedRequest, res);
    }
}
