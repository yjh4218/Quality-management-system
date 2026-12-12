package com.example.ims.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * [기능 정의] Bucket4j와 Caffeine 캐시를 결합한 전역 API 요청 속도 제한(Rate Limiting) 서블릿 필터입니다.
 *
 * [주요 역할]
 * - 제조사 서류 제출/조회(`/api/vendor-upload/`), 로그인(`/api/auth/login`), 회사 식별코드 인증(`/api/auth/verify-company`), 파일 업로드, 이메일 발송, 메일 설정 변경, 버그 리포트, 접근 로그 엔드포인트에 분당 요청 한도를 적용합니다.
 * - 한도 초과 시 HTTP 429 Too Many Requests와 제한 사유 JSON을 반환합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `Ordered.HIGHEST_PRECEDENCE + 1` 순서로 동작하며, `OPTIONS` Preflight 요청은 제한 대상에서 제외합니다.
 * - 캐시 키에서 토큰 등 경로 변수를 배제하고 `clientIp:category` 형태로 통일하여 토큰 무차별 대입 우회를 차단합니다.
 * - Caffeine 캐시에 10분 미사용 만료(`expireAfterAccess`)와 최대 10,000개 제한을 두어 인메모리 OOM을 방지합니다.
 *
 * [연관 컴포넌트]
 * - `PreflightBypassFilter` (`HIGHEST_PRECEDENCE`)
 * - `CustomAuthenticationFailureHandler` (로그인 IP별 실패 횟수 기반 429 방어)
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@Slf4j
public class RateLimitFilter implements Filter {

    @Value("${app.rate-limit.login-per-minute:20}")
    private int loginLimit;

    // IP + Category 기준 Caffeine Cache 버킷
    private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(10, TimeUnit.MINUTES)
            .maximumSize(10000)
            .build();

    /**
     * 서블릿 필터 초기화 훅입니다.
     *
     * @param filterConfig 서블릿 필터 설정 객체
     * @throws ServletException 초기화 오류 발생 시
     */
    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        // Initialization if needed
    }

    /**
     * 요청 경로와 HTTP 메서드를 기반으로 속도 제한 정책을 조회하고, 버킷 토큰이 고갈된 경우 429 응답을 반환합니다.
     *
     * @param servletRequest  서블릿 요청
     * @param servletResponse 서블릿 응답
     * @param filterChain     다음 필터 체인
     * @throws IOException      입출력 오류 발생 시
     * @throws ServletException 서블릿 처리 오류 발생 시
     */
    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) servletRequest;
        HttpServletResponse httpResponse = (HttpServletResponse) servletResponse;

        String path = httpRequest.getRequestURI();
        String method = httpRequest.getMethod();
        String clientIp = getClientIp(httpRequest);

        BucketLimitConfig limitConfig = getLimitConfig(path, method);

        if (limitConfig != null) {
            // [보안 PATCH] 경로 변수(토큰)를 키에서 제외하고 IP + Category 만으로 버킷 생성
            String cacheKey = clientIp + ":" + limitConfig.getCategory();
            Bucket bucket = buckets.get(cacheKey, key -> createNewBucket(limitConfig));

            if (bucket != null && !bucket.tryConsume(1)) {
                log.warn("[RATE LIMIT EXCEEDED] Client IP: {}, Path: {}, Category: {}", clientIp, path, limitConfig.getCategory());

                httpResponse.setStatus(429); // Too Many Requests
                httpResponse.setContentType("application/json;charset=UTF-8");
                httpResponse.getWriter().write(String.format(
                        "{\"error\": \"Too Many Requests\", \"message\": \"%s\", \"limit\": %d, \"period\": \"1 minute\"}",
                        limitConfig.getErrorMessage(),
                        limitConfig.getLimit()
                ));
                return;
            }
        }

        filterChain.doFilter(servletRequest, servletResponse);
    }

    /**
     * 서블릿 필터 종료 시 리소스 정리 훅입니다.
     */
    @Override
    public void destroy() {
        // Destroy if needed
    }

    /**
     * 제한 설정(`BucketLimitConfig`)에 따라 1분 주기 리필(`Refill.intervally`) 기반 Bucket4j 토큰 버킷을 생성합니다.
     *
     * @param config 카테고리별 분당 한도 설정
     * @return 생성된 `Bucket` 인스턴스
     */
    private Bucket createNewBucket(BucketLimitConfig config) {
        return Bucket.builder()
                .addLimit(Bandwidth.classic(config.getLimit(), Refill.intervally(config.getLimit(), Duration.ofMinutes(1))))
                .build();
    }

    /**
     * 요청 URI와 HTTP 메서드에 매칭되는 Rate Limit 정책을 반환합니다.
     *
     * @param path   요청 URI
     * @param method HTTP 메서드
     * @return 매칭된 `BucketLimitConfig` (제한 대상이 아니거나 `OPTIONS` 요청이면 `null`)
     */
    private BucketLimitConfig getLimitConfig(String path, String method) {
        // [CORS] OPTIONS Preflight 요청은 Rate Limit 대상에서 완전 제외
        if ("OPTIONS".equalsIgnoreCase(method)) {
            return null;
        }

        // 1. 제조사 서류 제출 및 토큰 정보 조회 (GET /info, POST /file 등): 분당 10회 제한 (토큰 무차별 대입 방지)
        if (path.startsWith("/api/vendor-upload/")) {
            return new BucketLimitConfig("VENDOR_UPLOAD", 10, "제조사 서류 제출/조회 요청 한도를 초과했습니다. 1분 뒤 다시 시도해 주십시오.");
        }

        // 2. 로그인 엔드포인트: 설정값(기본 분당 20회) 제한
        if (path.equals("/api/auth/login") && "POST".equalsIgnoreCase(method)) {
            return new BucketLimitConfig("LOGIN", loginLimit, "로그인 시도 한도를 초과했습니다. 잠시 후(1분 뒤) 다시 시도해 주십시오.");
        }

        // 2-1. 회원가입 전 회사 식별코드 인증: 분당 10회 제한 (식별코드 무차별 대입 방지)
        if (path.equals("/api/auth/verify-company") && "POST".equalsIgnoreCase(method)) {
            return new BucketLimitConfig("VERIFY_COMPANY", 10, "회사 식별코드 인증 시도 한도를 초과했습니다. 잠시 후(1분 뒤) 다시 시도해 주십시오.");
        }

        // 3. 일반 파일 업로드 엔드포인트: 분당 10회 제한
        if ((path.contains("/upload") || path.contains("/file") || path.contains("/image"))
                && ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))) {
            return new BucketLimitConfig("UPLOAD", 10, "파일 업로드 요청 빈도가 너무 높습니다. 1분 뒤에 다시 업로드해 주십시오.");
        }

        // 4. 이메일 실제 발송 엔드포인트: 분당 10회 제한 (Claim 메일 발송, 리마인드 등 쓰기 요청)
        if ((path.contains("/send-email") || path.contains("/re-request") || path.contains("/send-reminder") || path.endsWith("/send") || path.endsWith("/remind"))
                && "POST".equalsIgnoreCase(method)) {
            return new BucketLimitConfig("EMAIL", 10, "메일 발송 요청 한도를 초과했습니다. 1분 뒤에 다시 시도해 주십시오.");
        }

        // 4-1. 메일 템플릿/카테고리 수정/삭제: 분당 30회 제한 (설정 쓰기 작업 보호, GET 조회는 제한 분리)
        if ((path.startsWith("/api/mail-templates") || path.startsWith("/api/mail-categories"))
                && ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) || "DELETE".equalsIgnoreCase(method))) {
            return new BucketLimitConfig("MAIL_MUTATION", 30, "메일 설정 변경 요청 빈도가 너무 높습니다. 잠시 후 다시 시도해 주십시오.");
        }

        // 5. 버그 리포트 전송 엔드포인트: 분당 10회 제한
        if (path.startsWith("/api/bug-reports") && "POST".equalsIgnoreCase(method)) {
            return new BucketLimitConfig("BUG_REPORT", 10, "버그 리포트 제출 한도를 초과했습니다. 1분 뒤 시도해 주십시오.");
        }

        // 6. 페이지 이동 및 접근 로그 엔드포인트: 분당 60회 제한 (플러딩 방지)
        if (path.startsWith("/api/logs/access") && "POST".equalsIgnoreCase(method)) {
            return new BucketLimitConfig("ACCESS_LOG", 60, "접근 로그 전송 빈도가 너무 높습니다. 잠시 후 다시 시도해 주십시오.");
        }

        return null; // 제한 대상이 아님
    }

    /**
     * `X-Forwarded-For` 헤더(유효한 첫 번째 IP) 또는 `remoteAddr`에서 클라이언트 IP를 추출합니다.
     *
     * @param request 현재 HTTP 요청
     * @return 추출된 클라이언트 IP 문자열 (확인 불가 시 `"0.0.0.0"`)
     */
    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank() && !"unknown".equalsIgnoreCase(xff)) {
            String[] ips = xff.split(",");
            for (String rawIp : ips) {
                String clientIp = rawIp.trim();
                if (!clientIp.isEmpty() && !"unknown".equalsIgnoreCase(clientIp)) {
                    return clientIp;
                }
            }
        }
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "0.0.0.0";
    }

    @lombok.Data
    @lombok.AllArgsConstructor
    private static class BucketLimitConfig {
        private String category;
        private int limit;
        private String errorMessage;
    }
}
