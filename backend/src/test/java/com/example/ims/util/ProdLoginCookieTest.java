package com.example.ims.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class ProdLoginCookieTest {

    @Test
    @DisplayName("[Part A] Hugging Face 운영(Prod) 프로파일 세션 쿠키 및 프록시 설정 전수 검증")
    void testProdSessionCookieAndProxyProperties() throws IOException {
        ClassPathResource resource = new ClassPathResource("application-prod.properties");
        assertTrue(resource.exists(), "application-prod.properties 파일이 존재해야 합니다.");

        Properties props = PropertiesLoaderUtils.loadProperties(resource);

        // 1. 세션 쿠키 정책 검증 (HF 프록시 및 브라우저 타사 쿠키 차단 방어)
        assertEquals("QMS_SESSION_V2", props.getProperty("server.servlet.session.cookie.name"),
                "운영 환경 세션 쿠키 이름은 QMS_SESSION_V2여야 합니다.");
        assertEquals("true", props.getProperty("server.servlet.session.cookie.secure"),
                "HTTPS 전송을 위해 secure=true여야 합니다.");
        assertEquals("true", props.getProperty("server.servlet.session.cookie.http-only"),
                "XSS 탈취 방어를 위해 http-only=true여야 합니다.");
        assertEquals("none", props.getProperty("server.servlet.session.cookie.same-site"),
                "Cross-origin 통신을 위해 same-site=none이어야 합니다.");

        // 2. 리버스 프록시 헤더 전략 검증 (HF Spaces SSL termination)
        assertEquals("framework", props.getProperty("server.forward-headers-strategy"),
                "HF 리버스 프록시 뒤에서 HTTPS 및 클라이언트 IP 복원을 위해 forward-headers-strategy=framework여야 합니다.");

        // 3. CORS 운영 허용 도메인 검증
        String corsOrigins = props.getProperty("cors.allowed-origins");
        assertNotNull(corsOrigins, "CORS 허용 목록이 정의되어 있어야 합니다.");
        assertTrue(corsOrigins.contains("https://qms-test.kro.kr"), "운영 도메인 허용 필수");
        assertTrue(corsOrigins.contains("https://qualitymange.pages.dev"), "Cloudflare Pages 허용 필수");
        assertTrue(corsOrigins.contains("https://*.hf.space"), "Hugging Face 서브도메인 허용 필수");

        System.out.println("================================================================");
        System.out.println("✅ [PROD CONFIG VERIFIED] Hugging Face Spaces 배포 설정 검증 통과");
        System.out.println("   - Cookie Name  : " + props.getProperty("server.servlet.session.cookie.name"));
        System.out.println("   - SameSite     : " + props.getProperty("server.servlet.session.cookie.same-site"));
        System.out.println("   - Secure       : " + props.getProperty("server.servlet.session.cookie.secure"));
        System.out.println("   - HttpOnly     : " + props.getProperty("server.servlet.session.cookie.http-only"));
        System.out.println("   - Proxy Strategy: " + props.getProperty("server.forward-headers-strategy"));
        System.out.println("   - CORS Origins : " + corsOrigins);
        System.out.println("================================================================");
    }
}
