package com.example.ims.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * [기능 정의] API 요청의 서버 처리 시간을 측정하고 Correlation-ID 추적 및 지연 요청 로깅을 수행하는 서블릿 필터입니다.
 *
 * [주요 역할]
 * - `/api`, `/login`, `/logout` 요청에 대해 `System.nanoTime()` 정밀도로 서버 처리 시간을 측정합니다.
 * - `X-Correlation-Id` 및 `X-Response-Time-Millis` 응답 헤더와 SLF4J `MDC`를 연동해 E2E 추적을 지원합니다.
 * - 500ms 이상 지연된 요청은 `WARN [PERF-SLOW]`, 미만 요청은 DEBUG 레벨로 기록합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 필터 우선순위는 `Ordered.HIGHEST_PRECEDENCE + 1`로 설정되어 전체 요청 처리 구간을 포괄 측정합니다.
 * - `SENSITIVE_PARAM_PATTERN`을 통해 쿼리스트링 내 `token`, `password`, `secret`, `email`, `phone` 등 민감 파라미터를 `***MASKED***`로 마스킹합니다.
 * - 요청 종료 시 `finally` 블록에서 `MDC.clear()`를 호출하여 스레드 풀 재사용 시 컨텍스트 오염을 방지합니다.
 *
 * [연관 컴포넌트]
 * - `WebConfig` (`PERF_AUTH_USERNAME` 요청 속성 보존 인터셉터)
 * - `PreflightBypassFilter` (`HIGHEST_PRECEDENCE`)
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class PerformanceLoggingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(PerformanceLoggingFilter.class);
    private static final long SLOW_THRESHOLD_MS = 500L;

    // 민감 정보 파라미터 마스킹 정규식 (token, password, secret, key, credential, auth, email, phone 등)
    private static final Pattern SENSITIVE_PARAM_PATTERN = Pattern.compile(
        "(?i)(token|password|passwd|secret|key|credential|authorization|auth|accessToken|refreshToken|email|phone)=([^&]+)"
    );

    /**
     * API 요청의 처리 시간을 측정하고 응답 헤더(`X-Response-Time-Millis`, `X-Correlation-Id`) 주입 및 지연 로깅을 수행합니다.
     *
     * @param request  서블릿 요청
     * @param response 서블릿 응답
     * @param chain    다음 필터 체인
     * @throws IOException      입출력 오류 발생 시
     * @throws ServletException 서블릿 처리 오류 발생 시
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (!(request instanceof HttpServletRequest httpRequest) || !(response instanceof HttpServletResponse httpResponse)) {
            chain.doFilter(request, response);
            return;
        }

        String uri = httpRequest.getRequestURI();
        // 정적 리소스나 헬스체크 등은 측정 제외 (API 및 데이터 요청 집중)
        boolean isApiRequest = uri.startsWith("/api") || uri.startsWith("/login") || uri.startsWith("/logout");

        if (!isApiRequest) {
            chain.doFilter(request, response);
            return;
        }

        long startNano = System.nanoTime();

        // [추적성] Correlation-ID 발급 및 MDC 로깅 연동
        String correlationId = httpRequest.getHeader("X-Correlation-Id");
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = httpRequest.getHeader("x-correlation-id");
        }
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = "CID-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }
        final String finalCorrelationId = correlationId;
        httpRequest.setAttribute("correlationId", finalCorrelationId);
        org.slf4j.MDC.put("correlationId", finalCorrelationId);

        jakarta.servlet.http.HttpServletResponseWrapper responseWrapper = new jakarta.servlet.http.HttpServletResponseWrapper(httpResponse) {
            private void injectHeader() {
                if (!isCommitted()) {
                    long durationMs = (System.nanoTime() - startNano) / 1_000_000L;
                    String durationStr = String.valueOf(durationMs);
                    setHeader("X-Response-Time-Millis", durationStr);
                    setHeader("x-response-time-millis", durationStr);
                    setHeader("X-Correlation-Id", finalCorrelationId);
                    setHeader("x-correlation-id", finalCorrelationId);
                }
            }

            @Override
            public ServletOutputStream getOutputStream() throws IOException {
                injectHeader();
                return super.getOutputStream();
            }

            @Override
            public java.io.PrintWriter getWriter() throws IOException {
                injectHeader();
                return super.getWriter();
            }

            @Override
            public void flushBuffer() throws IOException {
                injectHeader();
                super.flushBuffer();
            }
        };

        try {
            chain.doFilter(request, responseWrapper);
        } finally {
            long durationNs = System.nanoTime() - startNano;
            long durationMs = durationNs / 1_000_000L;
            String durationStr = String.valueOf(durationMs);

            // 1. 프론트엔드 RTT 분해 측정 및 Correlation-ID 헤더 주입 (커밋되지 않은 경우)
            if (!httpResponse.isCommitted()) {
                httpResponse.setHeader("X-Response-Time-Millis", durationStr);
                httpResponse.setHeader("x-response-time-millis", durationStr);
                httpResponse.setHeader("X-Correlation-Id", finalCorrelationId);
                httpResponse.setHeader("x-correlation-id", finalCorrelationId);
            }

            // 2. 민감정보 마스킹된 URI 쿼리스트링 생성
            String method = httpRequest.getMethod();
            String fullPath = getMaskedRequestPath(httpRequest);
            String username = getAuthenticatedUsername(httpRequest);

            // 3. 레이턴시 기준 조건부 로깅 (500ms 이상 WARN, 미만 DEBUG)
            if (durationMs >= SLOW_THRESHOLD_MS) {
                log.warn("⏳ [PERF-SLOW] [CID: {}] {} {} took {}ms (status: {}) | User: {}",
                        finalCorrelationId, method, fullPath, durationMs, httpResponse.getStatus(), username);
            } else if (log.isDebugEnabled()) {
                log.debug("⚡ [PERF] [CID: {}] {} {} took {}ms (status: {}) | User: {}",
                        finalCorrelationId, method, fullPath, durationMs, httpResponse.getStatus(), username);
            }
            org.slf4j.MDC.clear();
        }
    }

    /**
     * 요청 URI와 쿼리스트링에서 민감 파라미터 값을 마스킹하여 로그용 경로를 생성합니다.
     *
     * @param request 현재 HTTP 요청
     * @return 민감 정보가 마스킹된 요청 URI(쿼리스트링 포함)
     */
    private String getMaskedRequestPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String queryString = request.getQueryString();
        if (queryString == null || queryString.isBlank()) {
            return uri;
        }
        String maskedQuery = SENSITIVE_PARAM_PATTERN.matcher(queryString).replaceAll("$1=***MASKED***");
        return uri + "?" + maskedQuery;
    }

    /**
     * 요청 속성(`PERF_AUTH_USERNAME`), `SecurityContextHolder`, `Principal`, 세션(`SPRING_SECURITY_CONTEXT`) 순으로 인증 사용자명을 조회합니다.
     *
     * @param request 현재 HTTP 요청
     * @return 인증된 사용자명 (미인증 시 `"anonymous"`)
     */
    String getAuthenticatedUsername(HttpServletRequest request) {
        try {
            Object perfAttr = request.getAttribute("PERF_AUTH_USERNAME");
            if (perfAttr instanceof String attrName && !attrName.isBlank() && !"anonymousUser".equals(attrName)) {
                return attrName;
            }
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                return auth.getName();
            }
            java.security.Principal principal = request.getUserPrincipal();
            if (principal != null && principal.getName() != null && !"anonymousUser".equals(principal.getName())) {
                return principal.getName();
            }
            // SecurityContextHolderFilter가 필터 체인 종료 시 ThreadLocal을 정리한 경우 세션의 SecurityContext에서 복원
            jakarta.servlet.http.HttpSession session = request.getSession(false);
            if (session != null) {
                Object ctxObj = session.getAttribute("SPRING_SECURITY_CONTEXT");
                if (ctxObj instanceof org.springframework.security.core.context.SecurityContext secCtx) {
                    Authentication sessionAuth = secCtx.getAuthentication();
                    if (sessionAuth != null && sessionAuth.isAuthenticated()
                            && !"anonymousUser".equals(sessionAuth.getName())) {
                        return sessionAuth.getName();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "anonymous";
    }
}
