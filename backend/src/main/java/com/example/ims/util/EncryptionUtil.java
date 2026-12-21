package com.example.ims.util;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * [기능 정의] 민감 데이터 보호를 위한 AES-GCM 인증 암호화/복호화 유틸리티 컴포넌트.
 * [주요 역할]
 * - 매 암호화마다 {@link SecureRandom}으로 12바이트 IV를 생성하여 `AES/GCM/NoPadding`(128비트 인증 태그) 방식으로 암호화합니다.
 * - 복호화 시 `[IV(12B) + 암호문]` 포맷을 우선 처리하며, 기존 AES-ECB 레거시 암호문에 대한 폴백 복호화를 지원합니다.
 * [트랜잭션/보안/성능 정책]
 * - `@PostConstruct`에서 비밀키(`app.encryption.secret-key`)가 16자 미만이면 `IllegalStateException`을 발생시켜 기동을 차단합니다.
 * - 키는 앞 16바이트(AES-128)로 절단하여 사용합니다.
 * [연관 컴포넌트] Spring `@Value("${app.encryption.secret-key}")`
 */
@Component
@Slf4j
public class EncryptionUtil {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int TAG_LENGTH_BIT = 128;
    private static final int IV_LENGTH_BYTE = 12;

    @Value("${app.encryption.secret-key:}")
    private String secretKeyString;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.core.env.Environment env;

    /**
     * 빈 초기화 시 암호화 비밀키의 존재 여부 및 최소 길이(16자)를 검증합니다.
     * 운영(`prod`) 프로파일에서는 누락 또는 16자 미만 시 기동을 즉시 중단(Fail-Fast)합니다.
     *
     * @throws IllegalStateException `prod`에서 비밀키가 없거나 16자 미만인 경우
     */
    @PostConstruct
    public void validateKey() {
        boolean isProd = env != null && java.util.Arrays.asList(env.getActiveProfiles()).contains("prod");
        String trimmed = secretKeyString == null ? "" : secretKeyString.trim();
        if (isProd && trimmed.length() < 16) {
            log.error("[CRITICAL] Encryption secret key is missing or too short in prod profile! Minimum 16 characters required.");
            throw new IllegalStateException("prod 환경에서는 안전한 APP_ENCRYPTION_SECRET_KEY(16자 이상) 환경변수 설정이 필수입니다.");
        }
        if (trimmed.isEmpty()) {
            log.warn("[SECURITY] APP_ENCRYPTION_SECRET_KEY is not set in non-prod profile.");
            return;
        }
        if (trimmed.length() < 16) {
            log.error("[CRITICAL] Encryption secret key is too short! Minimum 16 characters required.");
            throw new IllegalStateException("암호화 키가 설정되지 않았거나 너무 짧습니다. (최소 16자)");
        }
    }

    /**
     * 평문 문자열을 AES-GCM 방식으로 암호화하여 Base64 문자열(`[IV + CipherText]`)로 반환합니다.
     *
     * @param plainText 암호화할 평문 문자열
     * @return Base64 인코딩된 암호문 (null 또는 빈 문자열인 경우 입력값 그대로 반환)
     * @throws RuntimeException 암호화 처리 중 오류 발생 시
     */
    public String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty()) return plainText;
        try {
            byte[] iv = new byte[IV_LENGTH_BYTE];
            new SecureRandom().nextBytes(iv); // 안전한 랜덤 IV 생성

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(TAG_LENGTH_BIT, iv);
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(), spec);

            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            
            // [IV (12bytes)] + [CipherText] 결합 후 Base64 인코딩
            byte[] combined = ByteBuffer.allocate(iv.length + cipherText.length)
                    .put(iv)
                    .put(cipherText)
                    .array();
            
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            log.error("Encryption failed", e);
            throw new RuntimeException("Encryption error");
        }
    }

    /**
     * Base64 인코딩된 AES-GCM 암호문을 복호화하며, 실패 시 레거시 AES-ECB 복호화를 시도합니다.
     *
     * @param combinedText 복호화할 암호문 문자열
     * @return 복호화된 평문 문자열 (null 또는 빈 문자열인 경우 입력값 그대로 반환)
     */
    public String decrypt(String combinedText) {
        if (combinedText == null || combinedText.isEmpty()) return combinedText;
        try {
            byte[] combined = Base64.getDecoder().decode(combinedText);
            
            // 데이터 길이 확인 (최소 IV 길이)
            if (combined.length < IV_LENGTH_BYTE) {
                log.warn("Encrypted data too short. Checking legacy format...");
                return decryptLegacy(combinedText);
            }

            ByteBuffer buffer = ByteBuffer.wrap(combined);
            byte[] iv = new byte[IV_LENGTH_BYTE];
            buffer.get(iv); // IV 추출

            byte[] cipherText = new byte[buffer.remaining()];
            buffer.get(cipherText); // 암호문 추출

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(TAG_LENGTH_BIT, iv);
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec);

            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("Decryption failed. Attempting legacy recovery...", e);
            return decryptLegacy(combinedText);
        }
    }

    /**
     * 이전 AES-ECB 방식의 레거시 암호화 데이터를 복호화하기 위한 폴백 메서드입니다.
     *
     * @param encryptedText 레거시 암호문
     * @return 복호화된 평문 (복호화 완전 실패 시 원본 문자열 반환)
     */
    private String decryptLegacy(String encryptedText) {
        try {
            Cipher cipher = Cipher.getInstance("AES");
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey());
            byte[] decryptedBytes = cipher.doFinal(Base64.getDecoder().decode(encryptedText));
            return new String(decryptedBytes, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            // 복호화가 완전히 불가능한 경우 원본 반환
            return encryptedText; 
        }
    }

    /**
     * 설정된 비밀키 문자열로부터 16바이트 AES {@link SecretKeySpec}을 생성합니다.
     *
     * @return 128비트 AES 비밀키 스펙
     */
    private SecretKeySpec getSecretKey() {
        byte[] keyBytes = secretKeyString.getBytes(StandardCharsets.UTF_8);
        byte[] finalKey = new byte[16];
        System.arraycopy(keyBytes, 0, finalKey, 0, Math.min(keyBytes.length, 16));
        return new SecretKeySpec(finalKey, "AES");
    }
}
