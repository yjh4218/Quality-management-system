package com.example.ims.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 세션으로 로그인한 요청마다 현재 계정의 상태와 권한을 DB에서 다시 읽는다.
 * 정지·잠금·삭제된 계정은 세션을 끝내고, 조회에 실패하면 요청을 처리하지 않는다.
 */
@Slf4j
@RequiredArgsConstructor
public class SessionAuthorityRefreshFilter extends OncePerRequestFilter {

    private final UserDetailsService userDetailsService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals("/") || path.equals("/index.html") || path.equals("/favicon.ico") || path.startsWith("/assets/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session == null
                || session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) == null) {
            chain.doFilter(request, response);
            return;
        }
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current == null || !current.isAuthenticated() || current instanceof AnonymousAuthenticationToken) {
            chain.doFilter(request, response);
            return;
        }

        UserDetails user;
        try {
            user = userDetailsService.loadUserByUsername(current.getName());
        } catch (UsernameNotFoundException e) {
            endSession(session, response);
            return;
        } catch (RuntimeException e) {
            log.error("권한 재조회 실패", e);
            SecurityContextHolder.clearContext();
            write(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "{\"error\": \"Service Unavailable\", \"message\": \"잠시 후 다시 시도해 주세요.\"}");
            return;
        }
        if (!user.isEnabled() || !user.isAccountNonLocked()) {
            endSession(session, response);
            return;
        }
        if (user instanceof CredentialsContainer credentials) {
            credentials.eraseCredentials();
        }

        UsernamePasswordAuthenticationToken refreshed =
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        refreshed.setDetails(current.getDetails());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(refreshed);
        SecurityContextHolder.setContext(context);
        chain.doFilter(request, response);
    }

    private static void endSession(HttpSession session, HttpServletResponse response) throws IOException {
        SecurityContextHolder.clearContext();
        session.invalidate();
        write(response, HttpServletResponse.SC_UNAUTHORIZED,
                "{\"error\": \"Unauthorized\", \"message\": \"인증이 필요합니다.\"}");
    }

    private static void write(HttpServletResponse response, int status, String body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(body);
    }
}
