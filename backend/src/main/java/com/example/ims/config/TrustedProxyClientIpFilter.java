package com.example.ims.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * 공유 비밀값을 제시한 프록시(Cloudflare Pages Function)가 전달한 사용자 IP를 {@code remoteAddr}로 사용합니다.
 * 비밀값이 없거나 틀리면 헤더를 무시합니다. 속도 제한 필터보다 먼저 실행됩니다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class TrustedProxyClientIpFilter extends OncePerRequestFilter {

    static final String IP_HEADER = "X-QMS-Client-IP";
    static final String SECRET_HEADER = "X-QMS-Proxy-Secret";
    private static final Pattern IP_LITERAL = Pattern.compile("[0-9a-fA-F:.]{3,45}");

    private final byte[] secret;

    public TrustedProxyClientIpFilter(@Value("${PROXY_SHARED_SECRET:}") String secret) {
        this.secret = secret.trim().getBytes(StandardCharsets.UTF_8);
        if (this.secret.length == 0) {
            log.warn("PROXY_SHARED_SECRET 미설정: 프록시 뒤의 사용자들이 같은 IP로 속도 제한을 받을 수 있습니다.");
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String presented = request.getHeader(SECRET_HEADER);
        String ip = request.getHeader(IP_HEADER);
        if (secret.length > 0 && presented != null && ip != null && IP_LITERAL.matcher(ip).matches()
                && MessageDigest.isEqual(secret, presented.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(new HttpServletRequestWrapper(request) {
                @Override
                public String getRemoteAddr() {
                    return ip;
                }
            }, response);
            return;
        }
        chain.doFilter(request, response);
    }
}
