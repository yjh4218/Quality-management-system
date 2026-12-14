package com.example.ims.service;

import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Properties;

/**
 * 비운영 환경({@code !prod})용 SMTP 프로토콜 이메일 발송 구현체
 *
 * <p><b>[기능 정의]</b><br>
 * {@link EmailSender} 인터페이스를 구현하여 {@link JavaMailSenderImpl} 기반의 SMTP 서버 연동으로 HTML 이메일을 발송합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>DB 시스템 설정({@link SystemSettingService})에서 SMTP 호스트, 포트, 계정, 암호를 동적으로 로드</li>
 *   <li>포트(465 SSL vs 587 STARTTLS)에 따른 보안 소켓 프로퍼티 자동 구성</li>
 *   <li>UTF-8 HTML MimeMessage 생성 및 발송({@link #send})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>연결(5초), 읽기(8초), 쓰기(5초) 타임아웃을 설정하여 SMTP 서버 장애 시 스레드 블로킹을 방지합니다.</li>
 *   <li>{@code !prod} 프로파일에서만 활성화되며, 운영 환경({@code prod})에서는 {@link ResendEmailSender}가 사용됩니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link EmailSender}, {@link SystemSettingService}, {@link JavaMailSenderImpl}
 */
@Service
@Profile("!prod")
@RequiredArgsConstructor
@Slf4j
public class SmtpEmailSender implements EmailSender {

    private final SystemSettingService systemSettingService;

    /**
     * 애플리케이션 구동 시 SMTP 메일 발송기 활성화를 로깅합니다.
     */
    @PostConstruct
    public void init() {
        log.info("[MAIL INIT] Active mail sender: SmtpEmailSender (SMTP Mode)");
    }

    /**
     * 시스템 설정에 SMTP 호스트 주소가 구성되어 있는지 확인합니다.
     *
     * @return SMTP 호스트 설정 여부
     */
    @Override
    public boolean isConfigured() {
        String host = systemSettingService.getSettingValue(SystemSettingService.SMTP_HOST);
        return host != null && !host.trim().isEmpty();
    }

    /**
     * SMTP 프로토콜을 사용하여 단일 수신자에게 UTF-8 HTML 이메일을 발송합니다.
     *
     * @param to      수신자 이메일 주소
     * @param subject 이메일 제목
     * @param body    HTML 본문
     * @throws Exception SMTP 설정 누락 또는 메일 전송 실패 시
     */
    @Override
    public void send(String to, String subject, String body) throws Exception {
        // 1. DB 시스템 설정 기반 JavaMailSender 및 발신 주소 결정
        JavaMailSenderImpl mailSender = getMailSender();
        String fromEmail = systemSettingService.getSettingValue(SystemSettingService.SMTP_FROM_ADDRESS);
        if (fromEmail == null || fromEmail.trim().isEmpty()) {
            fromEmail = systemSettingService.getSettingValue(SystemSettingService.SMTP_USERNAME);
        }

        // 2. UTF-8 HTML MimeMessage 구성 및 발송
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setFrom(fromEmail, "QMS 품질관리팀");
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(body, true);

        mailSender.send(message);
    }

    /**
     * 시스템 설정({@link SystemSettingService})을 기반으로 {@link JavaMailSenderImpl} 인스턴스를 동적 생성합니다.
     *
     * @return 구성된 JavaMailSenderImpl 객체
     * @throws RuntimeException SMTP 호스트가 미설정된 경우
     */
    private JavaMailSenderImpl getMailSender() {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();

        // 1. DB 시스템 설정에서 SMTP 접속 정보 및 복호화된 비밀번호 조회
        String host = systemSettingService.getSettingValue(SystemSettingService.SMTP_HOST);
        String portStr = systemSettingService.getSettingValue(SystemSettingService.SMTP_PORT);
        String username = systemSettingService.getSettingValue(SystemSettingService.SMTP_USERNAME);
        String password = systemSettingService.getSmtpPassword();

        if (host == null || host.trim().isEmpty()) {
            throw new RuntimeException("이메일 발송 서버(SMTP Host)가 구성되어 있지 않습니다. [사용자 관리 및 승인] 화면 하단 시스템 설정에서 SMTP 서버 주소 및 포트를 정확히 등록해 주세요.");
        }

        // 2. 호스트·포트(파싱 실패 시 587 기본값)·인증 정보 바인딩
        mailSender.setHost(host);
        
        try {
            mailSender.setPort(Integer.parseInt(portStr));
        } catch (NumberFormatException e) {
            mailSender.setPort(587); // Default to 587
        }

        mailSender.setUsername(username);
        mailSender.setPassword(password);

        // 3. 타임아웃(연결 5초/읽기 8초/쓰기 5초) 및 포트별 보안 소켓(465 SSL / 그 외 STARTTLS) 구성
        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.debug", "false");
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "8000");
        props.put("mail.smtp.writetimeout", "5000");

        if (mailSender.getPort() == 465) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.socketFactory.port", "465");
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
            props.put("mail.smtp.socketFactory.fallback", "false");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }

        return mailSender;
    }
}
