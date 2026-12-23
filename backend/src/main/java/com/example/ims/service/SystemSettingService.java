package com.example.ims.service;

import com.example.ims.entity.SystemSetting;
import com.example.ims.repository.SystemSettingRepository;
import com.example.ims.util.EncryptionUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 시스템 환경 설정(Key-Value) 및 민감 정보 암호화 관리 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * SMTP 호스트/포트/계정/비밀번호 등 시스템 전역 설정({@link SystemSetting})의 조회, 저장, 일괄 갱신 및 삭제를 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>단건 설정값 조회({@link #getSettingValue}) 및 전체 설정 맵 조회({@link #getAllSettings})</li>
 *   <li>{@code SMTP_PASSWORD} 저장 시 {@link EncryptionUtil}을 이용한 암호화 및 마스킹({@code "********"}) 입력 시 기존 값 유지</li>
 *   <li>복호화된 SMTP 비밀번호 조회({@link #getSmtpPassword})</li>
 *   <li>설정 변경/삭제 시 {@link AuditLogService} 감사 로그 기록</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>변경 메서드({@code saveSetting}, {@code saveSettings}, {@code deleteSetting})는 {@code @Transactional}을 적용합니다.</li>
 *   <li>{@link #getAllSettings}는 보안상 {@code SMTP_PASSWORD} 평문을 반환하지 않고 설정 여부만 {@code "********"}로 마스킹 반환합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link SystemSettingRepository}, {@link EncryptionUtil}, {@link AuditLogService}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SystemSettingService {

    private final SystemSettingRepository systemSettingRepository;
    private final EncryptionUtil encryptionUtil;
    private final AuditLogService auditLogService;

    // Keys
    public static final String SMTP_HOST = "SMTP_HOST";
    public static final String SMTP_PORT = "SMTP_PORT";
    public static final String SMTP_USERNAME = "SMTP_USERNAME";
    public static final String SMTP_PASSWORD = "SMTP_PASSWORD"; // Sensitive
    public static final String SMTP_FROM_ADDRESS = "SMTP_FROM_ADDRESS";

    /**
     * 지정된 설정 키의 저장값을 조회합니다.
     *
     * @param key 시스템 설정 키
     * @return 설정값 (미존재 시 빈 문자열)
     */
    public String getSettingValue(String key) {
        return systemSettingRepository.findById(key)
                .map(SystemSetting::getSettingValue)
                .orElse("");
    }

    /**
     * 암호화 저장된 SMTP 비밀번호를 복호화하여 반환합니다.
     *
     * @return 복호화된 비밀번호 (미설정 또는 복호화 실패 시 빈 문자열)
     */
    public String getSmtpPassword() {
        String encrypted = getSettingValue(SMTP_PASSWORD);
        if (encrypted == null || encrypted.isEmpty()) {
            return "";
        }
        try {
            return encryptionUtil.decrypt(encrypted);
        } catch (Exception e) {
            log.error("[SETTINGS] 저장된 SMTP 비밀번호를 읽을 수 없습니다. 관리자 화면에서 다시 저장 필요. ({})", e.getMessage());
            return "";
        }
    }

    /**
     * 기동 시 저장된 SMTP 비밀번호의 저장 방식을 확인해 로그로 알립니다. 값은 기록하지 않으며 기동을 막지 않습니다.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void checkStoredSmtpPassword() {
        try {
            String encrypted = getSettingValue(SMTP_PASSWORD);
            if (encrypted == null || encrypted.isEmpty()) {
                log.info("[SETTINGS] SMTP 비밀번호: 저장된 값 없음");
                return;
            }
            try {
                encryptionUtil.decrypt(encrypted);
                log.info("[SETTINGS] SMTP 비밀번호: AES-GCM 저장 확인");
            } catch (IllegalStateException e) {
                log.warn("[SETTINGS] SMTP 비밀번호를 AES-GCM으로 읽을 수 없습니다(옛 방식이거나 암호화 키 불일치). "
                        + "관리자 화면에서 다시 저장 필요. 그 전까지 이 값을 쓰는 메일 발송은 실패합니다.");
            }
        } catch (Exception e) {
            log.warn("[SETTINGS] SMTP 비밀번호 저장 방식을 확인하지 못했습니다. ({})", e.getClass().getSimpleName());
        }
    }

    /**
     * 단일 시스템 설정을 저장 또는 갱신합니다. {@code SMTP_PASSWORD}는 암호화 저장되며 마스킹 값 입력 시 기존 값을 유지합니다.
     *
     * @param key         설정 키
     * @param value       설정값
     * @param description 설정 설명
     * @throws RuntimeException 저장 중 오류 발생 시
     */
    @Transactional
    public void saveSetting(String key, String value, String description) {
        try {
            SystemSetting setting = systemSettingRepository.findById(key)
                    .orElse(SystemSetting.builder()
                            .settingKey(key)
                            .settingValue("") // Initialize with empty string
                            .build());
            
            if (SMTP_PASSWORD.equals(key)) {
                // If value is null/empty, clear it
                if (value == null || value.trim().isEmpty()) {
                    setting.setSettingValue("");
                } 
                // If value is masked, DO NOT update (keep existing)
                else if (!"********".equals(value)) {
                    setting.setSettingValue(encryptionUtil.encrypt(value));
                }
            } else {
                // For other settings, just save the value
                setting.setSettingValue(value != null ? value : "");
            }
            
            // Final safety check to ensure NOT NULL constraint is met
            if (setting.getSettingValue() == null) {
                setting.setSettingValue("");
            }
            
            setting.setDescription(description);
            systemSettingRepository.save(setting);

            try {
                auditLogService.logAction(
                        "SYSTEM",
                        "SYSTEM_SETTING_UPDATE",
                        "시스템 설정 변경",
                        String.format("시스템 설정 변경 [Key: %s, Description: %s]", key, description)
                );
            } catch (Exception ex) {
                log.warn("감사 로그 적재 실패 (시스템 설정): {}", ex.getMessage());
            }

            log.info("[SETTINGS] Saved setting key: {}", key);
        } catch (Exception e) {
            log.error("Error saving setting key [{}]: {}", key, e.getMessage(), e);
            throw new RuntimeException("설정 저장 중 오류가 발생했습니다: " + key, e);
        }
    }

    /**
     * 다수의 시스템 설정 키-값 쌍을 일괄 저장합니다.
     *
     * @param settings 저장할 설정 키-값 맵
     */
    @Transactional
    public void saveSettings(Map<String, String> settings) {
        settings.forEach((k, v) -> {
            saveSetting(k, v, "Updated via API");
        });
    }

    /**
     * 전체 시스템 설정을 맵 형태로 조회합니다. {@code SMTP_PASSWORD}는 보안상 {@code "********"}로 마스킹됩니다.
     *
     * @return 전체 설정 키-값 맵
     */
    public Map<String, String> getAllSettings() {
        List<SystemSetting> all = systemSettingRepository.findAll();
        Map<String, String> map = new HashMap<>();
        for (SystemSetting s : all) {
            if (SMTP_PASSWORD.equals(s.getSettingKey())) {
                // Return a dummy value or the decrypted value?
                // Usually we just return asterisks if it exists, but for the UI to know it's set:
                String val = s.getSettingValue();
                map.put(s.getSettingKey(), (val != null && !val.isEmpty()) ? "********" : "");
            } else {
                map.put(s.getSettingKey(), s.getSettingValue());
            }
        }
        return map;
    }

    /**
     * 지정된 키의 시스템 설정을 삭제하고 감사 로그를 기록합니다.
     *
     * @param key 삭제할 설정 키
     */
    @Transactional
    public void deleteSetting(String key) {
        if (systemSettingRepository.existsById(key)) {
            systemSettingRepository.deleteById(key);
            try {
                auditLogService.logAction(
                        "SYSTEM",
                        "SYSTEM_SETTING_DELETE",
                        "시스템 설정 삭제/초기화",
                        String.format("시스템 설정 삭제/초기화 [Key: %s]", key)
                );
            } catch (Exception ex) {
                log.warn("감사 로그 적재 실패 (시스템 설정 삭제): {}", ex.getMessage());
            }
            log.info("[SETTINGS] Deleted setting key: {}", key);
        }
    }
}
