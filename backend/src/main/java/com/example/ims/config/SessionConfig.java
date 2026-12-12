package com.example.ims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

/**
 * [기능 정의] Spring Session JDBC 쿠키 직렬화 및 브라우저 세션 수명 정책을 설정하는 클래스입니다.
 *
 * [주요 역할]
 * - 세션 쿠키 이름을 `QMS_SESSION_V2`로 지정하고 루트 경로(`/`) 전체에서 유효하도록 구성합니다.
 * - `HttpOnly`, `CookieMaxAge(-1)`, `Base64Encoding(false)`, 환경별 `SameSite` 및 `Secure` 플래그를 적용합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `cookieMaxAge(-1)` 설정으로 브라우저 종료 시 쿠키가 만료되도록 하여 자동 로그인을 방지합니다.
 * - `useHttpOnlyCookie(true)`로 클라이언트 스크립트의 세션 쿠키 탈취(XSS)를 차단합니다.
 * - Base64 인코딩을 비활성화하여 쿠키 파싱 레이턴시와 호환성 오버헤드를 줄입니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig` (로그아웃 시 `QMS_SESSION_V2` 쿠키 삭제, `SpringSessionBackedSessionRegistry`)
 * - `OpenApiConfig` (`sessionCookieAuth` 스키마)
 */
@Configuration
public class SessionConfig {

    @org.springframework.beans.factory.annotation.Value("${server.servlet.session.cookie.secure:false}")
    private boolean useSecureCookie;

    @org.springframework.beans.factory.annotation.Value("${server.servlet.session.cookie.same-site:lax}")
    private String sameSite;

    /**
     * QMS 보안/성능 정책이 반영된 Spring Session `CookieSerializer` 빈을 생성합니다.
     *
     * @return `QMS_SESSION_V2` 쿠키 정책이 적용된 `DefaultCookieSerializer`
     */
    @Bean
    public CookieSerializer cookieSerializer() {
        DefaultCookieSerializer serializer = new DefaultCookieSerializer();
        
        // 1. 쿠키 이름 설정 (application.properties와 통일)
        serializer.setCookieName("QMS_SESSION_V2");
        
        // 2. 쿠키 경로 설정
        serializer.setCookiePath("/");
        
        // 3. 보안 설정: 자바스크립트에서 쿠키 접근 방지
        serializer.setUseHttpOnlyCookie(true);
        
        // 4. [핵심] 쿠키 유효기간 설정
        // -1로 설정하면 브라우저 종료 시 쿠키가 삭제되어 자동 로그인을 방지합니다.
        serializer.setCookieMaxAge(-1);

        // 5. [인코딩 패치] 쿠키 값을 Base64로 인코딩하는 기능은 레이턴시 및 호환성을 위해 끕니다. (V2 이름 변경으로 충분)
        serializer.setUseBase64Encoding(false);

        // 6. [동적 설정] 로컬(HTTP)은 lax/false, 운영(HTTPS)은 none/true 자동 적용
        serializer.setSameSite(sameSite != null ? sameSite : "lax");
        serializer.setUseSecureCookie(useSecureCookie);
        
        return serializer;
    }
}
