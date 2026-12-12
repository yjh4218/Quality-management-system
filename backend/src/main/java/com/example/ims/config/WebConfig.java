package com.example.ims.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * [기능 정의] Spring MVC 인터셉터, 리소스 핸들러, SPA 뷰 포워딩을 구성하는 웹 설정 클래스입니다.
 *
 * [주요 역할]
 * - `/uploads/**` 요청에 보안 헤더(`X-Content-Type-Options: nosniff`, `Content-Security-Policy`) 및 비-인라인 파일 다운로드(`Content-Disposition: attachment`) 헤더를 부여합니다.
 * - `/api/**`, `/login`, `/logout` 요청에서 `PerformanceLoggingFilter`가 인증 사용자명을 기록할 수 있도록 `PERF_AUTH_USERNAME` 요청 속성을 보존합니다.
 * - `/v3/api-docs/**` GET 응답에 비공개 브라우저 캐시(`Cache-Control: private, max-age=300`)를 적용합니다.
 * - 확장자가 없는 프론트엔드 SPA 경로를 `index.html`로 포워딩합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `/uploads/**` 정적 리소스 핸들러는 등록하지 않고 `FileServingController`의 자가 복구 캐시 및 DB 영구 저장소 연동으로 전담 처리합니다.
 * - 이미지/PDF 외 파일은 `attachment`로 강제 다운로드하여 브라우저 내 임의 스크립트 실행을 방지합니다.
 *
 * [연관 컴포넌트]
 * - `PerformanceLoggingFilter` (`PERF_AUTH_USERNAME` 속성 소비)
 * - `FileServingController`, `OpenApiConfig`
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @org.springframework.beans.factory.annotation.Value("${cors.allowed-origins:}")
    private String allowedOrigins;



    /**
     * 정적 리소스 핸들러 등록 훅입니다. `/uploads/**` 경로는 `FileServingController`에서 전담 처리하므로 비워 둡니다.
     *
     * @param registry Spring MVC `ResourceHandlerRegistry`
     */
    @Override
    public void addResourceHandlers(
            org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry registry) {
        // /uploads/**는 FileServingController에서 자가 복구 캐시(Self-Healing Cache) 및 DB 영구 저장소 연동으로 전담 처리
    }

    /**
     * `/uploads/**` 보안·다운로드 헤더, `PERF_AUTH_USERNAME` 보존, `/v3/api-docs/**` 캐시 헤더 인터셉터를 등록합니다.
     *
     * @param registry Spring MVC `InterceptorRegistry`
     */
    @Override
    public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
        registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor() {
            @Override
            public boolean preHandle(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, Object handler) {
                String uri = request.getRequestURI().toLowerCase();
                if (uri.startsWith("/uploads/")) {
                    response.setHeader("Access-Control-Allow-Origin", "*");
                    response.setHeader("Access-Control-Allow-Methods", "GET, OPTIONS");
                    response.setHeader("Access-Control-Allow-Headers", "*");
                    response.setHeader("X-Content-Type-Options", "nosniff");
                    response.setHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");

                    boolean isInlineMedia = uri.endsWith(".jpg") || uri.endsWith(".jpeg") || uri.endsWith(".png")
                            || uri.endsWith(".gif") || uri.endsWith(".webp") || uri.endsWith(".pdf");

                    if (!isInlineMedia) {
                        int lastSlash = uri.lastIndexOf('/');
                        String fileName = (lastSlash >= 0) ? uri.substring(lastSlash + 1) : "file";
                        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
                    }
                }
                return true;
            }
        }).addPathPatterns("/uploads/**");

        // PerformanceLoggingFilter가 SecurityContextHolderFilter 종료 후에도 실제 인증 사용자명을 기록할 수 있도록 보존
        registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor() {
            @Override
            public boolean preHandle(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, Object handler) {
                org.springframework.security.core.Authentication auth =
                        org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                    request.setAttribute("PERF_AUTH_USERNAME", auth.getName());
                }
                return true;
            }
        }).addPathPatterns("/api/**", "/login", "/logout");

        // ROLE_ADMIN 인증 완료 후 /v3/api-docs/** 응답에 안전한 비공개 브라우저 캐시 헤더 적용
        registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor() {
            @Override
            public boolean preHandle(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, Object handler) {
                if ("GET".equalsIgnoreCase(request.getMethod())) {
                    response.setHeader("Cache-Control", "private, max-age=300");
                }
                return true;
            }
        }).addPathPatterns("/v3/api-docs/**");
    }

    /**
     * 확장자가 없는 모든 비-API 경로를 `/index.html`로 포워딩하여 SPA 클라이언트 라우팅을 지원합니다.
     *
     * @param registry Spring MVC `ViewControllerRegistry`
     */
    @Override
    public void addViewControllers(org.springframework.web.servlet.config.annotation.ViewControllerRegistry registry) {
        // 모든 비-API 경로를 index.html로 리다이렉트하여 프론트엔드 라우팅 지원
        registry.addViewController("/{path:[^\\.]*}")
                .setViewName("forward:/index.html");
    }
}
