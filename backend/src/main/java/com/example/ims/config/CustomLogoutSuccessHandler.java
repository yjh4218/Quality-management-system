package com.example.ims.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * [기능 정의] Spring Security 로그아웃 성공 시 감사 로그 기록 및 응답 반환을 담당하는 핸들러입니다.
 *
 * [주요 역할]
 * - 로그아웃한 사용자의 계정(`username`) 및 성명(`name`)을 조회하여 `AccessLogService`에 `LOGOUT` 이력을 남깁니다.
 * - 클라이언트에게 HTTP 200 OK("Logout successful") 응답을 반환합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 세션 무효화 및 쿠키 삭제는 `SecurityConfig`의 logout 설정에서 수행되며, 본 핸들러는 인증 객체가 존재하는 경우에만 감사 로그를 기록합니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig` (logoutSuccessHandler)
 * - `AccessLogService`, `UserRepository`
 */
@Component
@RequiredArgsConstructor
public class CustomLogoutSuccessHandler implements LogoutSuccessHandler {

    private final com.example.ims.service.AccessLogService accessLogService;
    private final com.example.ims.repository.UserRepository userRepository;

    /**
     * 로그아웃 완료 후 접근 감사 로그(`LOGOUT`)를 기록하고 HTTP 200 OK 응답을 작성합니다.
     *
     * @param request        현재 HTTP 요청
     * @param response       HTTP 응답 객체
     * @param authentication 로그아웃 직전의 인증 객체 (익명/만료 세션인 경우 null 가능)
     * @throws IOException      응답 출력 중 입출력 오류 발생 시
     * @throws ServletException 서블릿 처리 오류 발생 시
     */
    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) 
            throws IOException, ServletException {
        
        // 1. 유효한 인증 세션에서 로그아웃한 경우 사용자 실명을 조회해 LOGOUT 감사 로그 기록
        if (authentication != null && authentication.getName() != null) {
            String username = authentication.getName();
            String name = userRepository.findByUsername(username)
                    .map(u -> u.getName())
                    .orElse(username);
                    
            accessLogService.log(username, name, "LOGOUT", "/", "로그아웃", request);
        }

        // 2. 로그아웃 완료 200 OK 응답 반환
        response.setStatus(HttpStatus.OK.value());
        response.getWriter().write("Logout successful");
    }
}
