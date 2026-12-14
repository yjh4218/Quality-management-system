package com.example.ims.service;


/**
 * <p>Spring {@link org.springframework.mail.javamail.JavaMailSender} 기반 계정/인증 메일 발송 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 회원가입 승인 안내, 임시 비밀번호 발급, 본인확인 6자리 인증번호 이메일 발송을 수행합니다.</li>
 *   <li>[주요 역할] {@code mail.enabled} 설정 및 {@code JavaMailSender} 빈 존재 여부에 따라 실제 SMTP 메일을 전송하고 발송 로그를 기록합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 임시 비밀번호 로그 출력 시 앞 2자리 외 마스킹({@code maskPassword})을 적용하여 민감정보 노출을 방지하며, 발송 예외는 로깅 후 흐름을 중단하지 않습니다.</li>
 *   <li>[연관 컴포넌트] {@link org.springframework.mail.javamail.JavaMailSender}</li>
 * </ul>
 */
@org.springframework.context.annotation.Configuration
@lombok.extern.slf4j.Slf4j
public class MailService {

    private final org.springframework.mail.javamail.JavaMailSender mailSender;

    /**
     * MailService 생성자.
     *
     * @param mailSender JavaMailSender 빈 (미설정 환경에서는 null 허용)
     */
    public MailService(@org.springframework.beans.factory.annotation.Autowired(required = false) org.springframework.mail.javamail.JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @org.springframework.beans.factory.annotation.Value("${spring.mail.username:noreply@example.com}")
    private String fromEmail;

    @org.springframework.beans.factory.annotation.Value("${mail.enabled:false}")
    private boolean mailEnabled;

    /**
     * 메일 발송 시 보안을 위해 비밀번호의 앞 2자리만 제외하고 마스킹 처리하여 로그에 남깁니다.
     */
    private String maskPassword(String password) {
        if (password == null || password.length() < 2) return "***";
        return password.substring(0, 2) + "*".repeat(password.length() - 2);
    }

    /**
     * 회원가입 승인 완료 안내 이메일을 발송합니다.
     *
     * @param toEmail 수신자 이메일
     * @param name    수신자 이름
     */
    public void sendApprovalEmail(String toEmail, String name) {
        log.info("[MAIL] Sending Approval Email to: {} (Enabled: {})", toEmail, mailEnabled);
        
        // 메일 발송 활성화 및 JavaMailSender 빈 존재 시에만 실제 SMTP 전송 수행
        if (mailEnabled && mailSender != null) {
            try {
                org.springframework.mail.SimpleMailMessage message = new org.springframework.mail.SimpleMailMessage();
                message.setFrom(fromEmail);
                message.setTo(toEmail);
                message.setSubject("[TND \uAD00\uB9AC\uC790 \uC2DC\uC2A4\uD15C] \uD68C\uC6D0\uAC00\uC785\uC774 \uC2B9\uC778\uB418\uC5C8\uC2B8\uB2C8\uB2E4.");
                message.setText("\uC548\uD558\uC138\uC694, " + name + "\uB2D8.\n\n" +
                                "\uC2E0\uCCAD\uD558\uC120 \uD68C\uC6D0\uAC00\uC785\uC774 \uAD00\uB9AC\uC790\uC5D0 \uC758\uD574 \uC2B9\uC778\uB418\uC5C8\uC2B8\uB2C8\uB2E4.\n" +
                                "\uC774\uC81C \uC815\uC0C1\uC801\uC73C\uB85C \uB85C\uADF8\uC778\uD558\uC5EC \uC2DC\uC2A4\uD15C\uC744 \uC774\uC6A9\uD558\uC2E4 \uC218 \uC748\uC2B5\uB2C8\uB2E4.\n\n" +
                                "\uAC10\uC0AC\uD569\uB2C8\uB2E4.");
                mailSender.send(message);
            } catch (Exception e) {
                log.error("[MAIL] Failed to send approval email: {}", e.getMessage());
            }
        }
    }

    /**
     * 발급된 임시 비밀번호 안내 이메일을 발송합니다. (로그에는 마스킹된 비밀번호만 기록)
     *
     * @param toEmail 수신자 이메일
     * @param name    수신자 이름
     * @param tempPw  발급된 임시 비밀번호
     */
    public void sendTemporaryPassword(String toEmail, String name, String tempPw) {
        // [보안] 로그에는 마스킹된 비밀번호만 출력
        log.info("[MAIL] Sending Temp Password to: {} (PW: {})", toEmail, maskPassword(tempPw));
        
        if (mailEnabled && mailSender != null) {
            try {
                org.springframework.mail.SimpleMailMessage message = new org.springframework.mail.SimpleMailMessage();
                message.setFrom(fromEmail);
                message.setTo(toEmail);
                message.setSubject("[TND \uAD00\uB9AC\uC790 \uC2DC\uC2A4\uD15C] \uC784\uC2DC \uBE44\uBC00\uBC88\uD638 \uC548\uB0B4\uC785\uB2C8\uB2E4.");
                message.setText("\uC548\uD558\uC138\uC694, " + name + "\uB2D8.\n\n" +
                                "\uC694\uCCAD\uD558\uC2E0 \uC784\uC2DC \uBE44\uBC00\uBC88\uD638\uB294 \uB2E4\uC74C\uACAC \uAC19\uC2B5\uB2C8\uB2E4.\n\n" +
                                "\uC784\uC2DC \uBE44\uBC00\uBC88\uD638: " + tempPw + "\n\n" +
                                "\uB85C\uADF8\uC778 \uD6C4 \uBC18\uB4DC\uC2DC \uBE44\uBC00\uBC88\uD638\uB97C \uBC00\uACBD\uD574 \uC8FC\uC138\uC694.\n\n" +
                                "\uAC10\uC0AC\uD569\uB2C8\uB2E4.");
                mailSender.send(message);
            } catch (Exception e) {
                log.error("[MAIL] Failed to send temp password email: {}", e.getMessage());
            }
        }
    }

    /**
     * 본인인증 6자리 인증번호를 이메일로 발송합니다.
     *
     * @param toEmail 수신자 이메일
     * @param name    수신자 이름 (null 시 "회원")
     * @param code    6자리 인증번호
     */
    public void sendVerificationCode(String toEmail, String name, String code) {
        log.info("[MAIL] Sending Verification Code to: {} (Code: [{}])", toEmail, code);
        
        // 메일 발송 활성화 및 JavaMailSender 빈 존재 시에만 본인확인 6자리 인증번호 SMTP 발송
        if (mailEnabled && mailSender != null) {
            try {
                org.springframework.mail.SimpleMailMessage message = new org.springframework.mail.SimpleMailMessage();
                message.setFrom(fromEmail);
                message.setTo(toEmail);
                message.setSubject("[TND 관리자 시스템] 본인확인 인증번호 안내");
                message.setText("안녕하세요, " + (name != null ? name : "회원") + "님.\n\n" +
                                "요청하신 본인확인 인증번호는 다음과 같습니다.\n\n" +
                                "인증번호: " + code + "\n\n" +
                                "본 인증번호는 3분간 유효합니다. 화면에 입력해 주세요.\n\n" +
                                "감사합니다.");
                mailSender.send(message);
            } catch (Exception e) {
                log.error("[MAIL] Failed to send verification code email: {}", e.getMessage());
            }
        }
    }
}