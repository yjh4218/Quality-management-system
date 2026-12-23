package com.example.ims.service;

import static com.example.ims.util.EmailMask.mask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Async;
import com.example.ims.entity.Announcement;
import com.example.ims.repository.BugReportRepository;

/**
 * <p>QMS 통합 이메일 발송 및 템플릿 치환 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 계정 인증, 클레임 접수, 신제품 생산감리 사진 등록, 전체공지, 커스텀/배치 메일 발송 및 클레임/생산감리 템플릿 변수 치환을 제공합니다.</li>
 *   <li>[주요 역할] {@code mailExecutor}/{@code mailTaskExecutor} 기반 비동기 발송, HTML 본문 자동 래핑, 발송기 미설정 시 로컬 Mock HTML 파일 저장, 발송 실패 시 BugReport/인앱 알림 자동 등록을 수행합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] {@code @Async("mailExecutor")} 비동기 실행으로 API 응답 지연을 방지하며, Resend 무료 플랜 정책 제한 오류는 경고 로그 후 정상 스킵합니다.</li>
 *   <li>[연관 컴포넌트] {@link EmailSender}, {@link BugReportRepository}, {@link NotificationService}</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final BugReportRepository bugReportRepository;
    private final NotificationService notificationService;
    private final EmailSender emailSender;
    private final org.springframework.core.task.AsyncTaskExecutor mailExecutor;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.beans.factory.annotation.Qualifier("mailTaskExecutor")
    private java.util.concurrent.Executor mailTaskExecutor;

    @Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    @Value("${app.backend.url:http://localhost:8080}")
    private String backendUrl;

    /**
     * 메일 발송 실패 시 Resend 무료 플랜 제한 여부를 판별하여 스킵하거나, BugReport 및 사용자 인앱 알림을 자동 생성합니다.
     *
     * @param toEmail     수신자 이메일
     * @param mailSubject 메일 제목
     * @param e           발생한 예외
     */
    private void handleMailFailure(String toEmail, String mailSubject, Exception e) {
        String errMsg = e.getMessage() != null ? e.getMessage() : e.toString();
        boolean isResendFreeTierRestriction = !errMsg.contains("401")
                && (errMsg.contains("403 Forbidden")
                || errMsg.contains("own email address")
                || errMsg.contains("You can only send testing emails")
                || errMsg.contains("Invalid `to` field")
                || errMsg.contains("Invalid to field")
                || errMsg.contains("testing email address")
                || errMsg.contains("example.com"));

        if (isResendFreeTierRestriction) {
            log.warn("[MAIL NOTICE] Resend 무료 플랜 정책 제한으로 외부 도메인 수신자({}) 메일 발송이 스킵되었습니다. (Subject: {}) - 시스템 및 인앱 알림은 정상 동작합니다.", mask(toEmail), mask(mailSubject));
            return;
        }

        log.error("[MAIL ERROR] Failed to send email to: {}, Subject: {}, Error: {}", mask(toEmail), mask(mailSubject), mask(e));

        // 1. 버그 리포트 등록 (DB 직접 입력으로 CORS 우회)
        try {
            com.example.ims.entity.BugReport bug = com.example.ims.entity.BugReport.builder()
                    .description("[시스템 자동 감지 - 메일 전송 실패]")
                    .steps(String.format("메일 발송에 실패했습니다. (이메일: %s)\n제목: %s\n\n[예외 내용]\n%s", 
                            mask(toEmail), mask(mailSubject), mask(e)))
                    .screenName("QMS 메일 발송기 (EmailService)")
                    .url("EmailService.java")
                    .severity("CRITICAL")
                    .serverError(mask(errMsg))
                    .build();
            bugReportRepository.save(bug);
            log.info("BugReport generated directly for mail failure: to={}", mask(toEmail));
        } catch (Exception bugErr) {
            log.error("Failed to create BugReport for mail failure: {}", mask(bugErr));
        }

        // 2. 실시간 알림 등록
        try {
            org.springframework.security.core.Authentication auth = 
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String currentUsername = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;

            if (currentUsername != null && !"anonymousUser".equals(currentUsername)) {
                notificationService.createNotification(
                        "이메일 발송 실패 알림",
                        String.format("수신자 %s 대상 메일('%s') 발송에 실패했습니다. 잠시 후 다시 시도해 주십시오.", mask(toEmail), mask(mailSubject)),
                        "EMAIL_FAILURE",
                        currentUsername,
                        null,
                        null,
                        null
                );
            }
        } catch (Exception notifErr) {
            log.error("Failed to create User Notification for mail failure: {}", mask(notifErr));
        }
    }

    /**
     * 신규 가입 사용자에게 이메일 인증 링크를 비동기로 발송합니다.
     *
     * @param toEmail 수신자 이메일
     * @param token   이메일 인증 토큰
     * @param baseUrl 인증 링크 베이스 URL
     */
    @Async("mailExecutor")
    public void sendVerificationEmail(String toEmail, String token, String baseUrl) {
        String verifyUrl = baseUrl + "/verify-email?token=" + token;
        
        String subject = "계정 인증을 완료해주세요.";
        String content = "<html><body>" +
                "<h2>통합 품질 관리 시스템 (QMS)</h2>" +
                "<p>안녕하세요, 가입해주셔서 감사합니다.</p>" +
                "<p>아래 링크를 클릭하여 이메일 인증을 완료하시면 관리자 승인 절차가 진행됩니다.</p>" +
                "<p><a href=\"" + verifyUrl + "\" style=\"display: inline-block; padding: 10px 20px; color: white; background-color: #003366; text-decoration: none; border-radius: 5px;\">이메일 인증하기</a></p>" +
                "<p>링크가 동작하지 않는다면 아래 주소를 복사하여 브라우저에 붙여넣어주세요.</p>" +
                "<p>" + verifyUrl + "</p>" +
                "</body></html>";

        // 인증 링크는 본인에게만 보낸다(다른 주소로 대신 보내지 않음).
        if (!emailSender.isConfigured()) {
            log.warn("[MAIL] Verification email not sent: mail sender is not configured");
            return;
        }
        try {
            emailSender.sendSecret(toEmail, subject, content);
        } catch (Exception e) {
            log.error("[MAIL] Failed to send verification email: {}", e.getClass().getSimpleName());
        }
    }

    /**
     * 클레임 접수 및 원인 분석 요청 안내 이메일을 비동기로 발송합니다.
     *
     * @param toEmail 수신자 이메일
     * @param claim   클레임 엔티티
     */
    @Async("mailExecutor")
    public void sendClaimNotificationEmail(String toEmail, com.example.ims.entity.Claim claim) {
        String prodName = claim.getProductName() != null ? claim.getProductName() : "제품";
        
        java.time.LocalDate deadline = java.time.LocalDate.now().plusDays(7);
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd");
        String replyDeadline = deadline.format(formatter);
        
        String subject = "클레임 접수 안내 (" + prodName + ") - " + replyDeadline + "까지 회신";

        String content = "<html>\n<body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">\n" +
                "  <div style=\"max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);\">\n" +
                "    <h2 style=\"color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;\">통합 품질 관리 시스템 (QMS)</h2>\n" +
                "    <p>안녕하세요, 귀사에 <b>클레임 접수 및 원인 분석 요청</b>이 접수되어 안내 드립니다.</p>\n" +
                "    <div style=\"background-color: #f8fafc; padding: 15px; border-radius: 8px; margin: 20px 0;\">\n" +
                "      <ul style=\"margin: 0; padding-left: 20px; color: #475569;\">\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>클레임 번호:</b> " + (claim.getClaimNumber() != null ? claim.getClaimNumber() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>품목 코드:</b> " + (claim.getItemCode() != null ? claim.getItemCode() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>제품명:</b> " + (claim.getProductName() != null ? claim.getProductName() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>LOT 번호:</b> " + (claim.getLotNumber() != null ? claim.getLotNumber() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>발생 수량:</b> " + (claim.getOccurrenceQty() != null ? claim.getOccurrenceQty().toString() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>내용:</b> " + (claim.getClaimContent() != null ? claim.getClaimContent() : "") + "</li>\n" +
                "      </ul>\n" +
                "    </div>\n" +
                "    <p>자세한 사항은 QMS 시스템에 접속하여 해당 클레임에 대한 원인 분석 및 재발 방지 대책을 작성하여 제출해 주시기 바랍니다.</p>\n" +
                "    <div style=\"text-align: center; margin: 30px 0;\">\n" +
                "      <a href=\"" + frontendUrl + "/?claimId=" + claim.getId() + "&amp;fromEmail=true\" style=\"display: inline-block; padding: 12px 24px; color: #ffffff; background-color: #4f46e5; text-decoration: none; border-radius: 6px; font-weight: bold;\">상세 클레임 확인하기</a>\n" +
                "    </div>\n" +
                "    <hr style=\"border: none; border-top: 1px solid #cbd5e1; margin: 20px 0;\" />\n" +
                "    <p style=\"font-size: 12px; color: #94a3b8; text-align: center;\">본 메일은 QMS 시스템에서 자동으로 발송된 메일입니다.</p>\n" +
                "  </div>\n" +
                "</body>\n" +
                "</html>";

        sendCustomEmail(toEmail, subject, content);
    }

    /**
     * 신제품 생산감리 사진 등록 요청 이메일을 비동기로 발송합니다.
     *
     * @param toEmail 수신자 이메일
     * @param product 대상 품목 엔티티
     */
    @Async("mailExecutor")
    public void sendProductionAuditNotificationEmail(String toEmail, com.example.ims.entity.Product product) {
        String subject = "신제품 생산감리 사진 등록 요청 (" + product.getProductName() + ")";
        
        try {
            String content = "<html>\n<body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">\n" +
                    "  <div style=\"max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);\">\n" +
                    "    <h2 style=\"color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;\">통합 품질 관리 시스템 (QMS)</h2>\n" +
                    "    <p>안녕하세요, 귀사에 <b>신제품 생산감리 사진 등록</b>이 요청되었습니다.</p>\n" +
                    "    <div style=\"background-color: #f8fafc; padding: 15px; border-radius: 8px; margin: 20px 0;\">\n" +
                    "      <ul style=\"margin: 0; padding-left: 20px; color: #475569;\">\n" +
                    "        <li style=\"margin-bottom: 8px;\"><b>품목코드:</b> " + (product.getItemCode() != null ? product.getItemCode() : "") + "</li>\n" +
                    "        <li style=\"margin-bottom: 8px;\"><b>제품명:</b> " + (product.getProductName() != null ? product.getProductName() : "") + "</li>\n" +
                    "      </ul>\n" +
                    "    </div>\n" +
                    "    <p>QMS 시스템에 접속하여 해당 제품에 대한 용기, 단상자, 적재 사진을 업로드해 주시기 바랍니다.</p>\n" +
                    "    <div style=\"text-align: center; margin: 30px 0;\">\n" +
                    "      <a href=\"" + frontendUrl + "/?itemCode=" + (product.getItemCode() != null ? java.net.URLEncoder.encode(product.getItemCode(), "UTF-8") : "") + "\" style=\"display: inline-block; padding: 12px 24px; color: #ffffff; background-color: #003366; text-decoration: none; border-radius: 6px; font-weight: bold;\">📸 생산감리 사진 등록하러 가기</a>\n" +
                    "    </div>\n" +
                    "    <hr style=\"border: none; border-top: 1px solid #cbd5e1; margin: 20px 0;\" />\n" +
                    "    <p style=\"font-size: 12px; color: #94a3b8; text-align: center;\">본 메일은 QMS 시스템에서 자동으로 발송된 메일입니다.</p>\n" +
                    "  </div>\n" +
                    "</body>\n" +
                    "</html>";

            sendCustomEmail(toEmail, subject, content);
        } catch (Exception e) {
            handleMailFailure(toEmail, subject, e);
        }
    }

    /**
     * 전체공지사항 등록 알림 이메일을 비동기로 발송합니다.
     *
     * @param toEmail      수신자 이메일
     * @param announcement 공지사항 엔티티
     * @param baseUrl      시스템 접속 기본 URL
     */
    @Async("mailExecutor")
    public void sendAnnouncementNotificationEmail(String toEmail, Announcement announcement, String baseUrl) {
        String categoryName = announcement.getCategory() != null ? announcement.getCategory().getName() : "일반";
        String subject = "전체공지 (" + categoryName + ") - " + announcement.getTitle();
        
        String systemUrl = baseUrl != null ? baseUrl : frontendUrl;
        String content = "<html>\n<body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">\n" +
                "  <div style=\"max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);\">\n" +
                "    <h2 style=\"color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;\">통합 품질 관리 시스템 (QMS) 전체공지</h2>\n" +
                "    <p>시스템에 새로운 전체공지사항이 등록되었습니다.</p>\n" +
                "    <div style=\"background-color: #f8fafc; padding: 15px; border-radius: 8px; margin: 20px 0;\">\n" +
                "      <ul style=\"margin: 0; padding-left: 20px; color: #475569;\">\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>공지 분류:</b> " + categoryName + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>공지 번호:</b> " + (announcement.getAnnouncementNumber() != null ? announcement.getAnnouncementNumber() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>공지 제목:</b> " + (announcement.getTitle() != null ? announcement.getTitle() : "") + "</li>\n" +
                "        <li style=\"margin-bottom: 8px;\"><b>작성자:</b> " + (announcement.getCreatedByName() != null ? announcement.getCreatedByName() : "") + "</li>\n" +
                "      </ul>\n" +
                "      <div style=\"margin-top: 15px; border-top: 1px dashed #cbd5e1; padding-top: 15px; color: #1e293b;\">\n" +
                "        " + (announcement.getContent() != null ? announcement.getContent().replace("\n", "<br/>") : "") + "\n" +
                "      </div>\n" +
                "    </div>\n" +
                "    <div style=\"text-align: center; margin: 30px 0;\">\n" +
                "      <a href=\"" + systemUrl + "\" style=\"display: inline-block; padding: 12px 24px; color: #ffffff; background-color: #0f172a; text-decoration: none; border-radius: 6px; font-weight: bold;\">QMS 시스템 바로가기</a>\n" +
                "    </div>\n" +
                "    <hr style=\"border: none; border-top: 1px solid #cbd5e1; margin: 20px 0;\" />\n" +
                "    <p style=\"font-size: 12px; color: #94a3b8; text-align: center;\">본 메일은 QMS 시스템에서 자동으로 발송된 메일입니다.</p>\n" +
                "  </div>\n" +
                "</body>\n" +
                "</html>";

        sendCustomEmail(toEmail, subject, content);
    }

    /**
     * 동적 메일 템플릿을 클레임 정보로 치환하여 비동기 발송합니다.
     *
     * @param toEmail  수신자 이메일
     * @param template 메일 템플릿 엔티티
     * @param claim    클레임 엔티티
     */
    @Async("mailExecutor")
    public void sendDynamicEmail(String toEmail, com.example.ims.entity.MailTemplate template, com.example.ims.entity.Claim claim) {
        String content = processClaimTemplate(template.getBody(), claim);
        String subject = processClaimTemplate(template.getSubject(), claim);

        sendCustomEmail(toEmail, subject, content);
    }

    /**
     * 사용자 정의 제목/본문 이메일을 비동기로 발송합니다.
     *
     * @param toEmail 수신자 이메일
     * @param subject 메일 제목
     * @param body    메일 본문
     */
    /** 일회용 링크처럼 지정한 수신자 외에는 보내면 안 되는 메일. */
    @Async("mailExecutor")
    public void sendSecretEmailAsync(String toEmail, String subject, String body) {
        if (!emailSender.isConfigured()) {
            log.warn("[MAIL] Secret email not sent: mail sender is not configured");
            return;
        }
        try {
            emailSender.sendSecret(toEmail, subject, body);
        } catch (Exception e) {
            log.error("[MAIL] Failed to send secret email: {}", e.getClass().getSimpleName());
        }
    }

    @Async("mailExecutor")
    public void sendCustomEmailAsync(String toEmail, String subject, String body) {
        sendCustomEmail(toEmail, subject, body);
    }

    private String normalizeHtmlBody(String body) {
        String htmlBody = body;
        if (htmlBody != null) {
            String lowerBody = htmlBody.trim().toLowerCase();
            if (!lowerBody.startsWith("<html>") && !lowerBody.startsWith("<!doctype")) {
                htmlBody = htmlBody.replace("\r\n", "<br/>").replace("\n", "<br/>");
                htmlBody = htmlBody.replaceAll("(?<!href=\")https?://[a-zA-Z0-9./?=&_~#%+-]+", "<a href=\"$0\" style=\"color: #4f46e5; text-decoration: underline; font-weight: bold;\">$0</a>");
                htmlBody = "<html>\n<body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">\n" +
                        "  <div style=\"max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);\">\n" +
                        "    <h2 style=\"color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;\">통합 품질 관리 시스템 (QMS)</h2>\n" +
                        "    <div style=\"margin: 20px 0; color: #334155;\">\n" +
                        "      " + htmlBody + "\n" +
                        "    </div>\n" +
                        "    <hr style=\"border: none; border-top: 1px solid #cbd5e1; margin: 20px 0;\" />\n" +
                        "    <p style=\"font-size: 12px; color: #94a3b8; text-align: center;\">본 메일은 QMS 시스템에서 자동으로 발송된 메일입니다.</p>\n" +
                        "  </div>\n" +
                        "</body>\n" +
                        "</html>";
            }
        }
        return htmlBody;
    }

    private String normalizeSubject(String subject) {
        if (subject != null && !subject.startsWith("[QMS 시스템]")) {
            return "[QMS SYSTEM] " + subject;
        }
        return subject;
    }

    /**
     * 다수의 이메일 항목을 정규화하여 백그라운드 스레드풀에서 일괄 발송합니다.
     *
     * @param items 발송할 이메일 배치 항목 목록
     */
    public void sendCustomEmailBatchAsync(java.util.List<EmailSender.EmailBatchItem> items) {
        // 1. 빈 목록 가드 및 유효 수신자 항목의 제목/HTML 본문 정규화
        if (items == null || items.isEmpty()) return;
        java.util.List<EmailSender.EmailBatchItem> prepared = new java.util.ArrayList<>(items.size());
        for (EmailSender.EmailBatchItem item : items) {
            if (item == null || item.to() == null || item.to().trim().isEmpty()) continue;
            prepared.add(new EmailSender.EmailBatchItem(
                    item.to().trim(),
                    normalizeSubject(item.subject()),
                    normalizeHtmlBody(item.body())
            ));
        }
        if (prepared.isEmpty()) return;

        // 2. 발송기 미설정 환경에서는 Mock 로그만 출력하고 종료
        if (!emailSender.isConfigured()) {
            for (EmailSender.EmailBatchItem item : prepared) {
                log.info("[MOCK BATCH EMAIL] To: {}, Subject: {}", mask(item.to()), mask(item.subject()));
            }
            return;
        }

        // 3. 전용 메일 스레드풀(mailTaskExecutor)에서 일괄 발송 실행 및 실패 시 장애 리포트 기록
        java.util.concurrent.Executor executor = mailTaskExecutor != null ? mailTaskExecutor : mailExecutor;
        executor.execute(() -> {
            try {
                emailSender.sendBatch(prepared);
            } catch (Exception e) {
                handleMailFailure("BATCH(" + prepared.size() + "건)", prepared.get(0).subject(), e);
            }
        });
    }

    /**
     * 단건 커스텀 이메일을 발송하며, 발송기 미설정 시 mock_emails 디렉터리에 HTML 파일로 저장합니다.
     *
     * @param toEmail 수신자 이메일
     * @param subject 메일 제목
     * @param body    메일 본문
     * @return Mock 저장 시 true, 실제 비동기 발송 위임 시 false
     */
    public boolean sendCustomEmail(String toEmail, String subject, String body) {
        // 1. 본문 HTML 래핑 및 제목 접두어 정규화
        String htmlBody = normalizeHtmlBody(body);
        subject = normalizeSubject(subject);

        // 2. 발송기 미설정(개발/로컬) 환경에서는 mock_emails 디렉터리에 HTML 파일로 대체 저장
        if (!emailSender.isConfigured()) {
            log.info("==== [MOCK CUSTOM EMAIL SEND (EmailSender not configured)] bodyLength={} ====", htmlBody != null ? htmlBody.length() : 0);
            try {
                java.io.File dir = new java.io.File("mock_emails");
                if (!dir.exists()) dir.mkdirs();
                String safeSubject = subject.replaceAll("[\\\\/:*?\"<>|]", "_");
                java.io.File file = new java.io.File(dir, "email_" + System.currentTimeMillis() + "_" + safeSubject + ".html");
                java.nio.file.Files.writeString(file.toPath(), "To: " + toEmail + "\nSubject: " + subject + "\n\n" + htmlBody);
                log.info("Mock email saved to: {}", mask(file.getAbsolutePath()));
            } catch (Exception ex) {
                log.error("Failed to write mock email to file: {}", mask(ex));
            }
            return true;
        }

        // 3. 비동기 메일 스레드풀에서 실제 단건 전송 실행
        final String finalSubject = subject;
        final String finalHtmlBody = htmlBody;
        java.util.concurrent.Executor executor = mailTaskExecutor != null ? mailTaskExecutor : mailExecutor;
        executor.execute(() -> {
            try {
                emailSender.send(toEmail, finalSubject, finalHtmlBody);
            } catch (Exception e) {
                handleMailFailure(toEmail, finalSubject, e);
            }
        });
        return false;
    }

    /**
     * 메일 템플릿 본문 내 클레임 관련 플레이스홀더(${claimNumber}, ${claimPhotos} 등)를 실제 값으로 치환합니다.
     *
     * @param content 원본 템플릿 문자열
     * @param claim   클레임 엔티티
     * @return 치환 완료된 문자열
     */
    public String processClaimTemplate(String content, com.example.ims.entity.Claim claim) {
        if (content == null || claim == null) return content;
        
        // 1. 클레임 첨부 사진 목록을 HTML <img> 태그 블록으로 변환 (상대 경로는 backendUrl 보완)
        StringBuilder photosHtml = new StringBuilder();
        if (claim.getClaimPhotos() != null && !claim.getClaimPhotos().isEmpty()) {
            for (String photoUrl : claim.getClaimPhotos()) {
                String fullUrl = photoUrl;
                if (photoUrl.startsWith("/")) {
                    fullUrl = backendUrl + photoUrl;
                }
                photosHtml.append("<div><img src=\"").append(fullUrl).append("\" style=\"max-width:400px; margin:8px 0; border:1px solid #e2e8f0; border-radius:8px; box-shadow:0 1px 3px rgba(0,0,0,0.1);\" /></div>");
            }
        } else {
            photosHtml.append("<p style=\"color: #94a3b8; font-style: italic;\">첨부된 사진이 없습니다.</p>");
        }

        // 2. 이메일 내 클레임 상세 딥링크 버튼 및 기본 회신 기한(+7일) 계산
        String claimLinkUrl = frontendUrl + "/?claimId=" + claim.getId() + "&fromEmail=true";
        String linkHtml = "<a href=\"" + claimLinkUrl + "\" style=\"display: inline-block; padding: 12px 24px; color: #ffffff; background-color: #4f46e5; text-decoration: none; border-radius: 6px; font-weight: bold; box-shadow: 0 4px 6px -1px rgba(79, 70, 229, 0.2); margin: 15px 0;\">🔍 클레임 상세 내용 확인하기</a>";

        java.time.LocalDate deadline = java.time.LocalDate.now().plusDays(7);
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd");
        String replyDeadline = deadline.format(formatter);

        // 3. 템플릿 플레이스홀더 일괄 치환
        return content.replace("${claimNumber}", claim.getClaimNumber() != null ? claim.getClaimNumber() : "")
                     .replace("${itemCode}", claim.getItemCode() != null ? claim.getItemCode() : "")
                     .replace("${productName}", claim.getProductName() != null ? claim.getProductName() : "")
                     .replace("${lotNumber}", claim.getLotNumber() != null ? claim.getLotNumber() : "")
                     .replace("${occurrenceQty}", claim.getOccurrenceQty() != null ? claim.getOccurrenceQty().toString() : "")
                     .replace("${claimContent}", claim.getClaimContent() != null ? claim.getClaimContent() : "")
                     .replace("${claimPhotos}", photosHtml.toString())
                     .replace("${claimLink}", linkHtml)
                     .replace("${replyDeadline}", replyDeadline);
    }

    /**
     * 메일 템플릿 본문 내 생산감리 관련 플레이스홀더(${itemCode}, ${auditLink} 등)를 실제 값으로 치환합니다.
     *
     * @param content 원본 템플릿 문자열
     * @param audit   생산감리 엔티티
     * @return 치환 완료된 문자열
     */
    public String processAuditTemplate(String content, com.example.ims.entity.ProductionAudit audit) {
        if (content == null || audit == null) return content;

        String auditLinkUrl;
        if (audit.getId() != null) {
            auditLinkUrl = frontendUrl + "/?auditId=" + audit.getId();
        } else {
            try {
                auditLinkUrl = frontendUrl + "/?itemCode=" + java.net.URLEncoder.encode(audit.getItemCode() != null ? audit.getItemCode() : "", "UTF-8");
            } catch (Exception e) {
                auditLinkUrl = frontendUrl + "/?itemCode=" + audit.getItemCode();
            }
        }
        String linkHtml = "<a href=\"" + auditLinkUrl + "\" style=\"display: inline-block; padding: 12px 24px; color: #ffffff; background-color: #003366; text-decoration: none; border-radius: 6px; font-weight: bold; margin: 15px 0;\">📸 생산감리 사진 등록하러 가기</a>";

        return content.replace("${itemCode}", audit.getItemCode() != null ? audit.getItemCode() : "")
                     .replace("${productName}", audit.getProductName() != null ? audit.getProductName() : "")
                     .replace("${auditLink}", linkHtml)
                     .replace("${productionAuditLink}", linkHtml);
    }
}
