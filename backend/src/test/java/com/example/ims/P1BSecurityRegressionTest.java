package com.example.ims;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.AuthService;
import com.example.ims.util.EncryptionUtil;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 작업 묶음 P1-B 보안·무결성 회귀 테스트 (P1-8, P1-9, P1-10).
 */
class P1BSecurityRegressionTest {

    // P1-8: 아이디·이름·이메일만으로 비밀번호 변경 불가 + 일회용 SHA-256 해시 토큰으로만 변경 성공 + 만료/재사용 거부.
    @Test
    void p1_8_findPassword_usesOneTimeHashedToken_andRejectsExpiredOrReused() {
        UserRepository userRepo = mock(UserRepository.class);
        com.example.ims.repository.PasswordResetTokenRepository tokenRepo =
                mock(com.example.ims.repository.PasswordResetTokenRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String originalHash = encoder.encode("Orig!Pass123");
        User user = User.builder()
                .username("testuser")
                .name("테스터")
                .email("tester@example.com")
                .password(originalHash)
                .enabled(true)
                .build();
        when(userRepo.findByUsername("testuser")).thenReturn(Optional.of(user));

        java.util.concurrent.atomic.AtomicReference<String> capturedRawToken = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<com.example.ims.entity.PasswordResetToken> savedEntity = new java.util.concurrent.atomic.AtomicReference<>();
        when(tokenRepo.save(any())).thenAnswer(inv -> {
            com.example.ims.entity.PasswordResetToken t = inv.getArgument(0);
            savedEntity.set(t);
            return t;
        });
        when(tokenRepo.findByTokenHash(any())).thenAnswer(inv -> {
            String h = inv.getArgument(0);
            if (savedEntity.get() != null && savedEntity.get().getTokenHash().equals(h)) {
                return Optional.of(savedEntity.get());
            }
            return Optional.empty();
        });

        com.example.ims.service.PasswordResetTokenNotifier testNotifier =
                (email, name, rawToken) -> capturedRawToken.set(rawToken);

        AuthService authService = mock(AuthService.class, withSettings()
                .useConstructor(userRepo, encoder, null, null, null, null, null, null, null, null, tokenRepo, testNotifier)
                .defaultAnswer(CALLS_REAL_METHODS));

        // 1. 아이디·이름·이메일만으로는 기존 비밀번호가 절대 변경되지 않음
        authService.processFindPassword("testuser", "테스터", "tester@example.com");
        assertEquals(originalHash, user.getPassword(),
                "아이디·이름·이메일만으로 기존 비밀번호가 변경되면 안 됩니다.");
        assertNotNull(capturedRawToken.get(), "일회용 토큰이 알림 인터페이스로 전달되어야 합니다.");
        assertNotNull(savedEntity.get(), "DB 에는 토큰 엔티티가 저장되어야 합니다.");
        assertNotEquals(capturedRawToken.get(), savedEntity.get().getTokenHash(),
                "DB 에는 원문이 아닌 SHA-256 해시만 저장되어야 합니다.");
        assertEquals(64, savedEntity.get().getTokenHash().length());

        // 2. 유효 토큰으로 재설정 성공
        authService.resetPasswordWithToken(capturedRawToken.get(), "New!ValidPass99");
        assertTrue(encoder.matches("New!ValidPass99", user.getPassword()));
        assertTrue(savedEntity.get().isUsed(), "사용 완료된 토큰은 used=true 로 마킹되어야 합니다.");

        // 3. 재사용 토큰 거부
        assertThrows(IllegalArgumentException.class,
                () -> authService.resetPasswordWithToken(capturedRawToken.get(), "Another!Pass99"));

        // 4. 만료 토큰 거부
        savedEntity.get().setUsed(false);
        savedEntity.get().setExpiresAt(java.time.LocalDateTime.now().minusMinutes(1));
        assertThrows(IllegalArgumentException.class,
                () -> authService.resetPasswordWithToken(capturedRawToken.get(), "Expired!Pass99"));
    }

    // P1-9: application.properties 에 기본 암호화 키 fallback 이 없어야 하며, prod 에서 키 누락 시 Fail-Fast, AES-GCM 동작 확인.
    @Test
    void p1_9_noDefaultEncryptionKeyInProperties_andAesGcmRoundtrip() throws Exception {
        Properties props = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        String keyProp = props.getProperty("app.encryption.secret-key", "");
        assertFalse(keyProp.contains("qms_local_dev_key_16"),
                "application.properties 에 하드코딩된 기본 암호화 키 fallback 이 남아 있으면 안 됩니다.");

        EncryptionUtil prodUtil = new EncryptionUtil();
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        ReflectionTestUtils.setField(prodUtil, "env", prodEnv);
        ReflectionTestUtils.setField(prodUtil, "secretKeyString", "");
        assertThrows(IllegalStateException.class, prodUtil::validateKey,
                "prod 프로파일에서 암호화 키가 없으면 IllegalStateException(Fail-Fast)이 발생해야 합니다.");

        EncryptionUtil gcmUtil = new EncryptionUtil();
        ReflectionTestUtils.setField(gcmUtil, "secretKeyString", "TestOnlyKey12345");
        String ct1 = gcmUtil.encrypt("sensitive-sample");
        String ct2 = gcmUtil.encrypt("sensitive-sample");
        assertNotEquals(ct1, ct2, "AES-GCM 은 랜덤 IV 로 매번 다른 암호문을 생성해야 합니다.");
        assertEquals("sensitive-sample", gcmUtil.decrypt(ct1));
        assertEquals("sensitive-sample", gcmUtil.decrypt(ct2));
    }

    // P1-10: 프론트 DOMPurify 적용 및 백엔드 로그 내 DB URL / 메일 본문 / 업로드 토큰 출력 제거 확인.
    @Test
    void p1_10_xssSanitizedAndSensitiveLogsRemoved() throws Exception {
        String mailTemplateJsx = Files.readString(Path.of("../frontend/src/MailTemplatePage.jsx"));
        assertTrue(mailTemplateJsx.contains("DOMPurify.sanitize(selectedHistory.body"),
                "MailTemplatePage.jsx 메일 이력 본문은 DOMPurify.sanitize 로 정화해야 합니다.");

        String startupRunner = Files.readString(Path.of("src/main/java/com/example/ims/util/SystemStartupRunner.java"));
        assertFalse(startupRunner.contains("Using DB URL: {}"),
                "SystemStartupRunner 는 DB URL 을 로그에 출력하면 안 됩니다.");

        String emailService = Files.readString(Path.of("src/main/java/com/example/ims/service/EmailService.java"));
        assertFalse(emailService.contains("log.info(\"Body: {}\", htmlBody)"),
                "EmailService 는 메일 본문을 로그에 출력하면 안 됩니다.");

        String vendorUpload = Files.readString(Path.of("src/main/java/com/example/ims/controller/VendorUploadController.java"));
        assertFalse(vendorUpload.contains("Expired upload token used: {}"),
                "VendorUploadController 는 만료 토큰 원문을 로그에 출력하면 안 됩니다.");
        assertFalse(vendorUpload.contains("for token '{}'"),
                "VendorUploadController 는 업로드 토큰 원문을 로그에 출력하면 안 됩니다.");
        assertFalse(vendorUpload.contains("during file submit: {}"),
                "VendorUploadController 는 제출 토큰 원문을 로그에 출력하면 안 됩니다.");
    }
}
