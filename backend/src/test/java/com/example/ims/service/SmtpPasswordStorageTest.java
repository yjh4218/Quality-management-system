package com.example.ims.service;

import com.example.ims.entity.SystemSetting;
import com.example.ims.repository.SystemSettingRepository;
import com.example.ims.util.EncryptionUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 옛(AES-ECB) 저장값은 더 이상 읽지 않고, 다시 저장이 필요하다는 것만 값 노출 없이 알린다. */
@ExtendWith(OutputCaptureExtension.class)
class SmtpPasswordStorageTest {

    private static final String KEY = "TestOnlyKey12345";
    private static final String PLAIN = "plain-smtp-value";

    private final EncryptionUtil encryption = new EncryptionUtil();
    private final SystemSettingRepository repository = mock(SystemSettingRepository.class);
    private final SystemSettingService service =
            new SystemSettingService(repository, encryption, mock(AuditLogService.class));

    @BeforeEach
    void setKey() {
        ReflectionTestUtils.setField(encryption, "secretKeyString", KEY);
    }

    private void stored(String value) {
        when(repository.findById(SystemSettingService.SMTP_PASSWORD)).thenReturn(Optional.of(
                SystemSetting.builder().settingKey(SystemSettingService.SMTP_PASSWORD).settingValue(value).build()));
    }

    private static String ecb(String plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(KEY.getBytes(StandardCharsets.UTF_8), "AES"));
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void legacyAndPlainValuesAreNotRead() throws Exception {
        String legacy = ecb(PLAIN);
        for (String value : new String[]{legacy, PLAIN}) {
            assertThatThrownBy(() -> encryption.decrypt(value)).isInstanceOf(IllegalStateException.class);
            stored(value);
            assertThat(service.getSmtpPassword()).isEmpty();
        }
    }

    @Test
    void startupCheckAsksToSaveAgainWithoutLoggingValues(CapturedOutput output) throws Exception {
        String legacy = ecb(PLAIN);
        stored(legacy);

        service.checkStoredSmtpPassword();

        assertThat(output).contains("다시 저장").doesNotContain(PLAIN).doesNotContain(legacy);
    }

    @Test
    void startupCheckReportsCurrentFormat(CapturedOutput output) {
        String current = encryption.encrypt(PLAIN);
        stored(current);

        service.checkStoredSmtpPassword();

        assertThat(service.getSmtpPassword()).isEqualTo(PLAIN);
        assertThat(output).contains("AES-GCM").doesNotContain("다시 저장").doesNotContain(PLAIN).doesNotContain(current);
    }

    @Test
    void startupCheckNeverFails(CapturedOutput output) {
        when(repository.findById(SystemSettingService.SMTP_PASSWORD)).thenThrow(new IllegalStateException("db down"));

        service.checkStoredSmtpPassword();

        assertThat(output).contains("SMTP");
    }
}
