package com.example.ims.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 재설정 링크를 계정의 이메일로만 보낸다. 토큰은 URL 조각(#)에 넣어 서버 접속 로그와 Referer 에 남지 않게 한다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EmailPasswordResetTokenNotifier implements PasswordResetTokenNotifier {

    private static final int MAX_PER_HOUR = 5;

    private final EmailSender emailSender;
    private final Map<String, Deque<Instant>> sent = new ConcurrentHashMap<>();

    @Value("${app.frontend.url}")
    private String frontendUrl;

    @Override
    @Async("mailExecutor")
    public void notifyResetToken(String email, String name, String rawToken) {
        if (!emailSender.isConfigured()) {
            log.warn("[MAIL] Password reset link not sent: mail sender is not configured");
            return;
        }
        if (!allow(email)) {
            log.warn("[MAIL] Password reset link not sent: too many requests for one address");
            return;
        }
        String link = frontendUrl.replaceAll("/+$", "") + "/#reset-token=" + rawToken;
        String body = "<html><body><h3>비밀번호 재설정</h3>"
                + "<p>아래 링크에서 20분 안에 새 비밀번호를 설정해 주세요. 요청하지 않았다면 이 메일을 무시하세요.</p>"
                + "<p><a href=\"" + link + "\">비밀번호 재설정하기</a></p><p>" + link + "</p></body></html>";
        try {
            emailSender.sendSecret(email.trim(), "[QMS] 비밀번호 재설정 링크", body);
        } catch (Exception e) {
            log.error("[MAIL] Failed to send password reset link: {}", e.getClass().getSimpleName());
        }
    }

    /** 1분 간격, 시간당 5회까지. */
    private boolean allow(String email) {
        boolean[] allowed = {false};
        sent.compute(email.trim().toLowerCase(), (key, times) -> {
            Deque<Instant> q = times != null ? times : new ArrayDeque<>();
            Instant now = Instant.now();
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(Duration.ofHours(1)))) q.pollFirst();
            if (q.size() < MAX_PER_HOUR
                    && (q.isEmpty() || q.peekLast().isBefore(now.minus(Duration.ofMinutes(1))))) {
                q.addLast(now);
                allowed[0] = true;
            }
            return q;
        });
        return allowed[0];
    }
}
