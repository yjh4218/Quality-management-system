package com.example.ims.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.ims.entity.BugReport;
import com.example.ims.repository.BugReportRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.mail.MailSendException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 메일 경로의 로그·버그리포트·알림에 수신자 주소와 API 키가 남지 않아야 한다. */
class MailLogMaskingTest {
    private static final String TO = "leak-qa@example.com";

    private String capture(Runnable action) {
        Logger logger = (Logger) LoggerFactory.getLogger("com.example.ims");
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try {
            action.run();
        } finally {
            logger.detachAppender(logs);
        }
        return logs.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (a, b) -> a + b + "\n");
    }

    private EmailService service(EmailSender sender) {
        AsyncTaskExecutor direct = Runnable::run;
        return new EmailService(mock(BugReportRepository.class), mock(NotificationService.class), sender, direct);
    }

    @Test
    void emailServiceFailure() throws Exception {
        EmailSender sender = mock(EmailSender.class);
        when(sender.isConfigured()).thenReturn(true);
        doThrow(new MailSendException("down")).when(sender).send(any(), any(), any());
        assertThat(capture(() -> service(sender).sendCustomEmail(TO, "s", "b"))).doesNotContain(TO);
    }

    @Test
    void emailServiceUnconfiguredBatch() {
        assertThat(capture(() -> service(mock(EmailSender.class))
                .sendCustomEmailBatchAsync(List.of(new EmailSender.EmailBatchItem(TO, "s", "b"))))).doesNotContain(TO);
    }

    @Test
    void resendSkip() {
        ResendEmailSender resend = new ResendEmailSender(mock(RestTemplate.class));
        assertThat(capture(() -> {
            try {
                resend.send(TO, "s", "b");
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).doesNotContain(TO);
    }

    @Test
    void resendKeyAtStartup() {
        ResendEmailSender resend = new ResendEmailSender(mock(RestTemplate.class));
        String key = "dummyKEYabcdefghXY";
        ReflectionTestUtils.setField(resend, "envResendApiKey", key);
        assertThat(capture(resend::init)).doesNotContain(key.substring(0, 4));
    }

    @Test
    void bugReportAndNotificationHoldOnlyMaskedAddresses() throws Exception {
        EmailSender sender = mock(EmailSender.class);
        when(sender.isConfigured()).thenReturn(true);
        // 401이 없는 example.com 오류문은 샌드박스 제한으로 분류돼 기록 없이 끝난다.
        doThrow(new MailSendException("401 rejected " + TO)).when(sender).send(any(), any(), any());
        BugReportRepository bugReports = mock(BugReportRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        AsyncTaskExecutor direct = Runnable::run;
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("qa", "n/a", List.of()));
        try {
            String logged = capture(() -> new EmailService(bugReports, notifications, sender, direct)
                    .sendCustomEmail(TO, "s", "b"));
            assertThat(logged).doesNotContain(TO).contains("le***@example.com");
        } finally {
            SecurityContextHolder.clearContext();
        }
        ArgumentCaptor<BugReport> report = ArgumentCaptor.forClass(BugReport.class);
        verify(bugReports).save(report.capture());
        assertThat(report.getValue().getSteps()).doesNotContain(TO).contains("le***@example.com");
        assertThat(report.getValue().getServerError()).doesNotContain(TO);
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(notifications).createNotification(any(), message.capture(), any(), any(), any(), any(), any());
        assertThat(message.getValue()).doesNotContain(TO).contains("le***@example.com");
    }
}
