package com.example.ims.config;

import com.example.ims.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * [기능 정의] Spring Security 폼 로그인 성공 시 후처리를 담당하는 핸들러입니다.
 *
 * [주요 역할]
 * - 로그인 성공 시 해당 클라이언트 IP의 로그인 실패 카운트를 초기화합니다.
 * - 사용자의 `failedAttempts`를 0으로 리셋하고 `lastLogin` 시각을 현재 시각으로 갱신합니다.
 * - `AccessLogService`를 통해 `LOGIN` 접근 감사 로그를 기록하고 HTTP 200 OK를 반환합니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - 브루트포스 방어 카운터를 정상 인증 시 즉시 해제하여 정상 사용자의 오탐 차단을 방지합니다.
 *
 * [연관 컴포넌트]
 * - `SecurityConfig` (formLogin successHandler)
 * - `CustomAuthenticationFailureHandler`
 * - `UserRepository`, `AccessLogService`
 */
@Component
@RequiredArgsConstructor
public class CustomAuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final com.example.ims.service.AccessLogService accessLogService;
    private final CustomAuthenticationFailureHandler failureHandler;

    /**
     * 인증 성공 시 실패 카운트 초기화, 사용자 로그인 정보 갱신, 접근 로그 기록 및 200 OK 응답을 수행합니다.
     *
     * @param request        현재 HTTP 요청
     * @param response       HTTP 응답 객체
     * @param authentication 인증이 완료된 `Authentication` 객체
     * @throws IOException      응답 출력 중 입출력 오류 발생 시
     * @throws ServletException 서블릿 처리 오류 발생 시
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        // 1. 인증 주체 이름 및 클라이언트 IP 추출 후 브루트포스 실패 카운터 초기화
        String username = authentication.getName();
        String clientIp = getClientIp(request);
        failureHandler.resetFailureCount(clientIp);

        // 2. 사용자 로그인 이력 갱신(실패 횟수 0 초기화, 최종 로그인 시각 기록) 및 접근 감사 로그 저장
        userRepository.findByUsername(username).ifPresent(user -> {
            user.setFailedAttempts(0);
            user.setLastLogin(java.time.LocalDateTime.now()); // Update last login
            userRepository.save(user);
            
            accessLogService.log(username, user.getName(), "LOGIN", "/", "로그인", request);
        });

        // 3. 프론트엔드 JSON/텍스트 로그인 처리용 200 OK 응답 반환
        response.setStatus(HttpServletResponse.SC_OK);
        response.getWriter().write("Login successful");
    }

    /**
     * `X-Forwarded-For` 헤더 또는 `remoteAddr`에서 실제 클라이언트 IP를 추출합니다.
     *
     * @param request 현재 HTTP 요청
     * @return 추출된 클라이언트 IP 문자열
     */
    private String getClientIp(HttpServletRequest request) {
        // 프록시(Cloudflare/HF) 경유 시 첫 번째 원본 클라이언트 IP 우선 사용
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isEmpty()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
