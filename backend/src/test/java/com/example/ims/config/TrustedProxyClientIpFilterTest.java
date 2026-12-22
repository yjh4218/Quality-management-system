package com.example.ims.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrustedProxyClientIpFilterTest {

    private final String secret = UUID.randomUUID().toString();

    private String seenIp(String configured, String presented, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.70.10.10");
        if (presented != null) request.addHeader(TrustedProxyClientIpFilter.SECRET_HEADER, presented);
        request.addHeader(TrustedProxyClientIpFilter.IP_HEADER, ip);
        MockFilterChain chain = new MockFilterChain();
        new TrustedProxyClientIpFilter(configured).doFilter(request, new MockHttpServletResponse(), chain);
        return chain.getRequest().getRemoteAddr();
    }

    @Test
    void usesClientIpOnlyWithMatchingSecret() throws Exception {
        assertEquals("203.0.113.5", seenIp(secret, secret, "203.0.113.5"));
        assertEquals("172.70.10.10", seenIp(secret, "wrong", "203.0.113.5"));
        assertEquals("172.70.10.10", seenIp(secret, null, "203.0.113.5"));
        assertEquals("172.70.10.10", seenIp("", "", "203.0.113.5"));
        assertEquals("172.70.10.10", seenIp(secret, secret, "not an ip\nforged"));
    }
}
