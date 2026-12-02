package com.example.ims.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PerformanceLoggingFilterTest {

    private final PerformanceLoggingFilter filter = new PerformanceLoggingFilter();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("SecurityContextHolder가 필터 체인 종료 시 비워져도 세션의 SPRING_SECURITY_CONTEXT에서 사용자명을 복원한다")
    void resolvesUsernameFromSessionWhenSecurityContextCleared() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/products");
        MockHttpServletResponse response = new MockHttpServletResponse();

        MockHttpSession session = new MockHttpSession();
        SecurityContext secCtx = new SecurityContextImpl(
                new UsernamePasswordAuthenticationToken("qa_user", "N/A", List.of())
        );
        session.setAttribute("SPRING_SECURITY_CONTEXT", secCtx);
        request.setSession(session);

        FilterChain chain = (req, res) -> SecurityContextHolder.clearContext();
        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("qa_user", filter.getAuthenticatedUsername(request));
    }
}
