package com.example.ims.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import org.springframework.beans.factory.annotation.Value;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * [기능 정의] Spring Security 웹 보안 필터 체인, CORS, CSRF/Origin 가드, 세션 관리, 인증/인가 정책을 총괄하는 설정 클래스입니다.
 *
 * [주요 역할]
 * - `SecurityFilterChain`: CORS, 쿠키 기반 CSRF(`CookieCsrfTokenRepository`), 상태 변경 API의 Origin/Referer 무결성 가드, URL별 접근 권한, 폼 로그인(`/api/auth/login`), 세션 동시 접속 제어(최대 5개), 로그아웃(`/api/auth/logout`), 401 JSON 엔트리포인트를 구성합니다.
 * - `corsConfigurationSource`: `cors.allowed-origins` 설정 또는 기본 허용 Origin 패턴 기반 CORS 정책을 제공합니다.
 * - `sessionRegistry`, `passwordEncoder`: Spring Session JDBC 연동 세션 레지스트리 및 BCrypt 비밀번호 인코더 빈을 등록합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `@EnableMethodSecurity`를 활성화하여 컨트롤러/서비스 계층의 `@PreAuthorize` 및 `@perm.can(...)` 동적 권한 검사를 지원합니다.
 * - 세션 고정 공격 방어를 위해 `migrateSession()`을 적용하고, HTTP Basic 인증은 비활성화합니다.
 * - [유지보수 경고] `/api/**`와 `/actuator/**`는 CSRF 토큰 검증 예외(`ignoringRequestMatchers`)로 두고, 대신 `CsrfFilter` 앞단의 커스텀 `OncePerRequestFilter`에서 상태 변경 요청의 `Origin`/`Referer`를 검증합니다.
 * - [유지보수 경고] `isOriginAllowed`는 `origin == null || origin.isBlank()`인 경우 `true`를 반환하며(`PreflightBypassFilter`와 함께 동작), `localhost`/`127.0.0.1`/`.kro.kr`/`.pages.dev`/`.hf.space` 및 `allowedOrigins`의 `*` 패턴을 허용합니다. 허용 도메인 또는 공개 API 예외 경로(`/api/auth/**`, `/api/bug-reports`, `/api/logs/access`, `/api/vendor-upload`, `/api/document-requests/vendor-`) 수정 시 `PreflightBypassFilter`와 반드시 동기화해야 합니다.
 *
 * [연관 컴포넌트]
 * - `PreflightBypassFilter`, `CustomAuthenticationSuccessHandler`, `CustomAuthenticationFailureHandler`, `CustomLogoutSuccessHandler`
 * - `SessionConfig`, `FindByIndexNameSessionRepository`
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CustomAuthenticationFailureHandler failureHandler;
    private final CustomAuthenticationSuccessHandler successHandler;
    private final CustomLogoutSuccessHandler logoutSuccessHandler;
    private final org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session> sessionRepository;
    private final org.springframework.core.env.Environment env;
    private final org.springframework.security.core.userdetails.UserDetailsService userDetailsService;

    @Value("${cors.allowed-origins:}")
    private String allowedOrigins;

    /**
     * 애플리케이션의 전체 HTTP 보안 필터 체인(CORS, CSRF/Origin 가드, 인가 규칙, 폼 로그인, 세션, 로그아웃, 예외 처리)을 구성합니다.
     *
     * @param http `HttpSecurity` 빌더 객체
     * @return 구성된 `SecurityFilterChain` 빈
     * @throws Exception 보안 설정 구성 중 예외 발생 시
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(org.springframework.security.web.csrf.CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        .ignoringRequestMatchers(
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/bug-reports", "POST"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/login"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/register"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/verify-company"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/find-password"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/verify-email"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/password-reset/**"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/resend-verification"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/logs/access/**"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/vendor-upload/**"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/document-requests/vendor-portal"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/document-requests/vendor-upload"),
                                new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/actuator/**")
                        )
                )
                // [P1-2] 상태 변경(POST/PUT/DELETE/PATCH) 요청에 대해 Origin/Referer 필수 및 허용 목록 엄격 검증
                .addFilterBefore(new org.springframework.web.filter.OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                                    jakarta.servlet.http.HttpServletResponse response,
                                                    jakarta.servlet.FilterChain filterChain)
                            throws jakarta.servlet.ServletException, java.io.IOException {
                        String method = request.getMethod();
                        String uri = request.getRequestURI();

                        if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) ||
                             "DELETE".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method)) &&
                             uri.startsWith("/api/")) {

                            // 비인가 익명 허용 공개 API는 검증 예외
                            if (!uri.startsWith("/api/auth/login") && !uri.startsWith("/api/auth/register") &&
                                !uri.startsWith("/api/auth/verify-company") &&
                                !uri.startsWith("/api/auth/find-password") && !uri.startsWith("/api/auth/verify-email") && !uri.startsWith("/api/auth/password-reset") && !uri.startsWith("/api/auth/resend-verification") &&
                                !uri.equals("/api/bug-reports") && !uri.startsWith("/api/logs/access") &&
                                !uri.startsWith("/api/vendor-upload") && !uri.startsWith("/api/document-requests/vendor-")) {

                                String origin = request.getHeader("Origin");
                                String referer = request.getHeader("Referer");
                                String targetOrigin = (origin != null && !origin.isBlank()) ? origin : extractOrigin(referer);

                                if (targetOrigin == null || !isOriginAllowed(targetOrigin)) {
                                    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN);
                                    response.setContentType("application/json;charset=UTF-8");
                                    response.getWriter().write("{\"error\": \"Forbidden\", \"message\": \"허용되지 않은 출처(Origin)로부터의 요청입니다.\"}");
                                    return;
                                }
                            }
                        }
                        filterChain.doFilter(request, response);
                    }
                }, org.springframework.security.web.csrf.CsrfFilter.class)
                .addFilterAfter(new org.springframework.web.filter.OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                                    jakarta.servlet.http.HttpServletResponse response,
                                                    jakarta.servlet.FilterChain filterChain)
                            throws jakarta.servlet.ServletException, java.io.IOException {
                        org.springframework.security.web.csrf.CsrfToken csrfToken =
                                (org.springframework.security.web.csrf.CsrfToken) request.getAttribute(org.springframework.security.web.csrf.CsrfToken.class.getName());
                        if (csrfToken != null) {
                            csrfToken.getToken();
                        }
                        filterChain.doFilter(request, response);
                    }
                }, org.springframework.security.web.authentication.www.BasicAuthenticationFilter.class)
                // 권한 검사 전에 현재 계정의 권한으로 교체
                .addFilterBefore(new SessionAuthorityRefreshFilter(userDetailsService),
                        org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        // [CORS & Static Resources PATCH] 정적 업로드 파일 및 OPTIONS 허용
                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/uploads/**", "/uploads/*").permitAll()
                        .requestMatchers("/error", "/favicon.ico", "/assets/**", "/index.html").permitAll()
                        // 버그 리포트 제출 (오프라인 큐/익명 충돌 리포트 POST만 permitAll 허용, 조회/수정/삭제는 인증 필요)
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/bug-reports", "/api/bug-reports/**").permitAll()
                        // 접근 로그 (페이지 이동 로그 POST만 permitAll 허용)
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/logs/access/**", "/api/logs/access/page-move").permitAll()
                        // [P1-12] 최소 노출: /api/guides, /api/admin/system/health 인증 요구 (헬스체크는 /actuator/health 로 일원화)
                        .requestMatchers("/api/debug/**").hasRole("ADMIN")
                        .requestMatchers("/", "/api/auth/login", "/api/auth/logout").permitAll()
                        .requestMatchers("/api/auth/register", "/api/auth/verify-company", "/api/auth/check-username", "/api/auth/find-password", "/api/auth/verify-email", "/api/auth/password-reset/**", "/api/auth/resend-verification").permitAll()
                        .requestMatchers("/api/vendor-upload/**", "/api/document-requests/vendor-portal", "/api/document-requests/vendor-upload").permitAll()
                        // Spring Boot Actuator 모니터링 엔드포인트 세분화 (health, info 공개 / 기타 민감정보 보호)
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").hasRole("ADMIN")
                        .requestMatchers("/api/auth/unlock/**", "/api/auth/reset-password/**").hasRole("ADMIN")
                        .requestMatchers("/api/admin/master-data/**").authenticated()
                        
                        .requestMatchers("/api/admin/system/**").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/admin/trash/**").hasRole("ADMIN")
                        // [전자결재 보안] 결재 기준정보/템플릿/알림규칙/부서 관리 API (인증된 내부 사용자 접근 허용, 제조사는 컨트롤러에서 차단)
                        .requestMatchers("/api/admin/approval-doc-types/**", "/api/admin/approval-templates/**", "/api/admin/notification-rules/**", "/api/admin/departments/**").authenticated()
                        .requestMatchers("/api/approvals/**").authenticated()
                        
                        .requestMatchers("/api/audit-templates/**").authenticated()
                        
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginProcessingUrl("/api/auth/login")
                        .successHandler(successHandler)
                        .failureHandler(failureHandler)
                        .permitAll()
                )
                .sessionManagement(session -> session
                        .sessionFixation().migrateSession() // [보안] 세션 고정 보호 강화
                        .maximumSessions(5) // [추가] 동시 세션 제한 추가
                        .sessionRegistry(sessionRegistry()) // [보안] Spring Session(JDBC) 연동
                )
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true) 
                        .deleteCookies("QMS_SESSION_V2", "QMS_SESSION", "JSESSIONID", "SESSION")
                        .logoutSuccessHandler(logoutSuccessHandler)
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            String origin = request.getHeader("Origin");
                            if (origin != null && !origin.isBlank() && isOriginAllowed(origin)) {
                                response.setHeader("Access-Control-Allow-Origin", origin);
                                response.setHeader("Access-Control-Allow-Credentials", "true");
                                response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS, PATCH");
                                response.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type, X-Requested-With, X-XSRF-TOKEN, X-Recipient-Confirm, Accept, Origin");
                            }
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType("application/json;charset=UTF-8");
                            // [SECURITY PATCH] 내부 예외 메시지 노출 차단
                            response.getWriter().write("{\"error\": \"Unauthorized\", \"message\": \"인증이 필요합니다.\"}");
                        })
                )
                .httpBasic(AbstractHttpConfigurer::disable);

        return http.build();
    }

    /**
     * `cors.allowed-origins` 프로퍼티 또는 기본 허용 도메인 패턴을 기반으로 CORS 정책 소스를 생성합니다.
     *
     * @return 전체 경로(`/**`)에 매핑된 `CorsConfigurationSource` 빈
     */
    private List<String> getExactAllowedOrigins() {
        List<String> originsList = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.contains("*"))
                .collect(Collectors.toList());

        List<String> activeProfiles = env != null ? Arrays.asList(env.getActiveProfiles()) : List.of();
        boolean isDevOrLocal = activeProfiles.contains("dev") || activeProfiles.contains("local");
        if (isDevOrLocal) {
            if (!originsList.contains("http://localhost:5173")) {
                originsList.add("http://localhost:5173");
            }
            if (!originsList.contains("http://127.0.0.1:5173")) {
                originsList.add("http://127.0.0.1:5173");
            }
        }
        return originsList;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(getExactAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Set-Cookie", "Authorization", "XSRF-TOKEN", "X-XSRF-TOKEN", "X-Response-Time-Millis", "x-response-time-millis", "Content-Disposition"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(86400L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * Spring Session(JDBC)과 연동되는 동시 세션 제어용 `SessionRegistry` 빈을 생성합니다.
     *
     * @return `SpringSessionBackedSessionRegistry` 인스턴스
     */
    @Bean
    public org.springframework.security.core.session.SessionRegistry sessionRegistry() {
        return new org.springframework.session.security.SpringSessionBackedSessionRegistry<>(sessionRepository);
    }

    /**
     * 사용자 비밀번호 해싱 및 검증에 사용할 `BCryptPasswordEncoder` 빈을 생성합니다.
     *
     * @return `BCryptPasswordEncoder` 인스턴스
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * `Referer` 헤더 URL에서 스킴과 호스트/포트(`scheme://authority`) 형태의 Origin을 추출합니다.
     *
     * @param referer HTTP `Referer` 헤더 값
     * @return 추출된 Origin 문자열 (파싱 실패 또는 빈 값이면 `null`)
     */
    private String extractOrigin(String referer) {
        if (referer == null || referer.isBlank()) return null;
        try {
            java.net.URI uri = new java.net.URI(referer);
            return uri.getScheme() + "://" + uri.getAuthority();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 요청의 `Origin`(또는 `Referer`에서 추출한 Origin)이 허용된 개발/운영 도메인 또는 설정 목록에 속하는지 검사합니다.
     *
     * @param origin 검사할 Origin 문자열
     * @return 허용된 출처이거나 Origin이 비어 있으면 `true`, 미허가 출처이면 `false`
     */
    private boolean isOriginAllowed(String origin) {
        if (origin == null || origin.isBlank()) return false;
        String trimmed = origin.trim();
        for (String allowed : getExactAllowedOrigins()) {
            if (allowed.equalsIgnoreCase(trimmed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Spring Security 6 SPA 표준 CSRF 토큰 핸들러 (헤더 전달 시 plain, 폼/속성 시 XOR BREACH 보호).
     */
    private static final class SpaCsrfTokenRequestHandler implements org.springframework.security.web.csrf.CsrfTokenRequestHandler {
        private final org.springframework.security.web.csrf.CsrfTokenRequestHandler plain =
                new org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler();
        private final org.springframework.security.web.csrf.CsrfTokenRequestHandler xor =
                new org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(jakarta.servlet.http.HttpServletRequest request,
                           jakarta.servlet.http.HttpServletResponse response,
                           java.util.function.Supplier<org.springframework.security.web.csrf.CsrfToken> csrfToken) {
            this.xor.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(jakarta.servlet.http.HttpServletRequest request,
                                            org.springframework.security.web.csrf.CsrfToken csrfToken) {
            String headerValue = request.getHeader(csrfToken.getHeaderName());
            return (org.springframework.util.StringUtils.hasText(headerValue) ? this.plain : this.xor)
                    .resolveCsrfTokenValue(request, csrfToken);
        }
    }
}
