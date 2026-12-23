package com.example.ims.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.ims.entity.BugReport;
import com.example.ims.repository.BugReportRepository;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * 메일 발송 흐름을 가짜 SMTP와 mock으로만 확인한다. 실제 메일 서버·Resend에는 접속하지 않는다.
 * 수신자는 모두 example.com 가짜 주소다.
 */
class MailMockVerificationTest {

    private static final String TO = "mail-qa-recipient@example.com";
    private final String secret = "dummy-" + UUID.randomUUID();

    private final Logger appLogger = (Logger) LoggerFactory.getLogger("com.example.ims");
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach
    void captureLogs() {
        logs.start();
        appLogger.addAppender(logs);
    }

    @AfterEach
    void releaseLogs() {
        appLogger.detachAppender(logs);
    }

    private String logged() {
        StringBuilder all = new StringBuilder();
        for (ILoggingEvent event : logs.list) {
            all.append(event.getFormattedMessage()).append('\n');
            for (var t = event.getThrowableProxy(); t != null; t = t.getCause()) {
                all.append(t.getMessage()).append('\n');
            }
        }
        return all.toString();
    }

    private SystemSettingService smtpSettings(int port) {
        SystemSettingService settings = mock(SystemSettingService.class);
        when(settings.getSettingValue(SystemSettingService.SMTP_HOST)).thenReturn("127.0.0.1");
        when(settings.getSettingValue(SystemSettingService.SMTP_PORT)).thenReturn(String.valueOf(port));
        when(settings.getSettingValue(SystemSettingService.SMTP_USERNAME)).thenReturn("sender@example.com");
        when(settings.getSettingValue(SystemSettingService.SMTP_FROM_ADDRESS)).thenReturn("qms@example.com");
        when(settings.getSmtpPassword()).thenReturn(secret);
        return settings;
    }

    // ---------- SMTP ----------

    @Test
    void smtpSendsHtmlMessageToTheRequestedRecipient() throws Exception {
        try (MockedConstruction<JavaMailSenderImpl> construction = mockConstruction(JavaMailSenderImpl.class, (impl, context) -> {
            when(impl.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
            when(impl.getJavaMailProperties()).thenReturn(new Properties());
            when(impl.getPort()).thenReturn(587);
        })) {
            new SmtpEmailSender(smtpSettings(587)).send(TO, "제목", "<p>본문</p>");

            ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
            verify(construction.constructed().get(0)).send(sent.capture());
            assertThat(sent.getValue().getRecipients(Message.RecipientType.TO))
                    .extracting(a -> ((InternetAddress) a).getAddress()).containsExactly(TO);
            assertThat(((InternetAddress) sent.getValue().getFrom()[0]).getAddress()).isEqualTo("qms@example.com");
            assertThat(sent.getValue().getSubject()).isEqualTo("제목");
        }
    }

    @Test
    void smtpDoesNotSendCredentialsOrMailToServerWithoutStartTls() throws Exception {
        List<String> received = new CopyOnWriteArrayList<>();
        try (ServerSocket server = new ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
            Thread fake = new Thread(() -> serveWithoutStartTls(server, received));
            fake.setDaemon(true);
            fake.start();

            assertThatThrownBy(() -> new SmtpEmailSender(smtpSettings(server.getLocalPort())).send(TO, "s", "b"))
                    .hasMessageNotContaining(secret);
            fake.join(10_000);
        }
        assertThat(received).isNotEmpty();
        assertThat(received).noneMatch(line -> line.startsWith("AUTH") || line.startsWith("MAIL") || line.startsWith("DATA"));
        assertThat(logged()).doesNotContain(secret, TO);
    }

    private static void serveWithoutStartTls(ServerSocket server, List<String> received) {
        try (Socket socket = server.accept();
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), false, StandardCharsets.US_ASCII)) {
            out.print("220 fake.example.com ESMTP\r\n");
            out.flush();
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                received.add(line);
                if (line.startsWith("QUIT")) {
                    out.print("221 bye\r\n");
                    out.flush();
                    return;
                }
                out.print(line.startsWith("EHLO") ? "250 fake.example.com\r\n" : "502 not implemented\r\n");
                out.flush();
            }
        } catch (Exception ignored) {
            // 클라이언트가 먼저 끊으면 끝낸다.
        }
    }

    // ---------- EmailService: 실패 기록과 재시도 ----------

    private final EmailSender sender = mock(EmailSender.class);
    private final BugReportRepository bugReports = mock(BugReportRepository.class);
    private final AsyncTaskExecutor direct = Runnable::run;
    private final EmailService emailService =
            new EmailService(bugReports, mock(NotificationService.class), sender, direct);

    @Test
    void failedSendIsRecordedWithoutPropagatingAndCanBeSentAgain() throws Exception {
        when(sender.isConfigured()).thenReturn(true);
        doThrow(new MailSendException("connection refused")).doNothing().when(sender).send(any(), any(), any());

        emailService.sendCustomEmail(TO, "알림", "본문");
        ArgumentCaptor<BugReport> report = ArgumentCaptor.forClass(BugReport.class);
        verify(bugReports).save(report.capture());
        assertThat(report.getValue().getServerError()).contains("connection refused");

        emailService.sendCustomEmail(TO, "알림", "본문");
        verify(sender, times(2)).send(eq(TO), any(), any());
        verifyNoMoreInteractions(bugReports);
    }

    @Test
    void batchSkipsEntriesWithoutRecipient() throws Exception {
        when(sender.isConfigured()).thenReturn(true);

        emailService.sendCustomEmailBatchAsync(java.util.Arrays.asList(
                new EmailSender.EmailBatchItem(null, "a", "b"),
                new EmailSender.EmailBatchItem("  ", "a", "b"),
                null));
        verify(sender, never()).sendBatch(any());

        emailService.sendCustomEmailBatchAsync(java.util.Arrays.asList(
                new EmailSender.EmailBatchItem("  ", "a", "b"),
                new EmailSender.EmailBatchItem(TO, "a", "b")));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<EmailSender.EmailBatchItem>> items = ArgumentCaptor.forClass(List.class);
        verify(sender).sendBatch(items.capture());
        assertThat(items.getValue()).extracting(EmailSender.EmailBatchItem::to).containsExactly(TO);
    }

    @Test
    void secretMailFailureLogsNeitherAddressNorBody() throws Exception {
        when(sender.isConfigured()).thenReturn(true);
        doThrow(new MailSendException("rejected " + TO)).when(sender).sendSecret(any(), any(), any());

        emailService.sendSecretEmailAsync(TO, "s", secret);
        emailService.sendVerificationEmail(TO, secret, "http://localhost");

        verify(sender, times(2)).sendSecret(eq(TO), any(), any());
        assertThat(logged()).doesNotContain(TO, secret);
    }

    // ---------- 인증번호·비밀번호 재설정 ----------

    @Test
    void verificationCodeFailureIsReportedAndRetrySucceeds() throws Exception {
        MailService mailService = new MailService(null);
        ReflectionTestUtils.setField(mailService, "emailSender", sender);

        assertThatThrownBy(() -> mailService.sendVerificationCode(TO, "홍길동", "482913"))
                .isInstanceOf(IllegalStateException.class);
        verify(sender, never()).sendSecret(any(), any(), any());

        when(sender.isConfigured()).thenReturn(true);
        doThrow(new MailSendException("down " + TO)).doNothing().when(sender).sendSecret(any(), any(), any());
        assertThatThrownBy(() -> mailService.sendVerificationCode(TO, "홍길동", "482913"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining(TO);
        mailService.sendVerificationCode(TO, "홍길동", "482913");

        verify(sender, times(2)).sendSecret(eq(TO), any(), contains("482913"));
        assertThat(logged()).doesNotContain(TO, "482913");
    }

    @Test
    void resetLinkFailureLogsNeitherAddressNorToken() throws Exception {
        when(sender.isConfigured()).thenReturn(true);
        doThrow(new MailSendException("down " + TO)).when(sender).sendSecret(any(), any(), any());
        EmailPasswordResetTokenNotifier notifier = new EmailPasswordResetTokenNotifier(sender);
        ReflectionTestUtils.setField(notifier, "frontendUrl", "http://localhost");

        notifier.notifyResetToken(TO, "홍길동", secret);
        // 1분 안의 재요청은 앞선 발송이 실패했어도 보내지 않는다(현재 동작).
        notifier.notifyResetToken(TO, "홍길동", secret);

        verify(sender, times(1)).sendSecret(eq(TO), any(), contains(secret));
        assertThat(logged()).doesNotContain(TO, secret);
    }

    // ---------- Resend (MockRestServiceServer) ----------

    @Test
    void resendDeliversSecretMailAndSurfacesServerError() throws Exception {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer api = MockRestServiceServer.createServer(rest);
        ResendEmailSender resend = new ResendEmailSender(rest);
        ReflectionTestUtils.setField(resend, "envResendApiKey", secret);
        ReflectionTestUtils.setField(resend, "resendApiUrl", "http://resend.invalid/emails");
        ReflectionTestUtils.setField(resend, "envFromAddress", "qms@example.com");
        ReflectionTestUtils.setField(resend, "fromName", "QMS");

        api.expect(requestTo("http://resend.invalid/emails"))
                .andExpect(header("Authorization", "Bearer " + secret))
                .andExpect(jsonPath("$.to[0]").value(TO))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        api.expect(requestTo("http://resend.invalid/emails")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        resend.sendSecret(TO, "s", "b");
        assertThatThrownBy(() -> resend.sendSecret(TO, "s", "b")).hasMessageNotContaining(secret);
        api.verify();
        assertThat(logged()).doesNotContain(TO, secret);
    }
}
