package com.example.ims.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @org.springframework.beans.factory.annotation.Value("${cors.allowed-origins:}")
    private String allowedOrigins;



    @Override
    public void addResourceHandlers(
            org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry registry) {
        // /uploads/**는 FileServingController에서 자가 복구 캐시(Self-Healing Cache) 및 DB 영구 저장소 연동으로 전담 처리
    }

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

    @Override
    public void addViewControllers(org.springframework.web.servlet.config.annotation.ViewControllerRegistry registry) {
        // 모든 비-API 경로를 index.html로 리다이렉트하여 프론트엔드 라우팅 지원
        registry.addViewController("/{path:[^\\.]*}")
                .setViewName("forward:/index.html");
    }
}
