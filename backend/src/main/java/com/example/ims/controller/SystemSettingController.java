package com.example.ims.controller;

import org.springframework.security.core.Authentication;
import com.example.ims.config.RoleConstants;
import com.example.ims.entity.SystemSetting;
import com.example.ims.service.EmailSender;
import com.example.ims.service.SystemSettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 운영 중 재배포 없이 Resend 메일 설정 등 시스템 환경 값을 관리하고 테스트 메일을 발송합니다.
 * [주요 역할] 설정 값 조회/저장, 민감 키 마스킹 반환, Resend 연결 테스트 발송
 * [접근 권한/격리 정책] ROLE_ADMIN 전용 (/api/system-settings/**)
 * [연관 서비스/화면] SystemSettingService, EmailSender / UserManagementPage.jsx(시스템 설정 탭)
 */
@Tag(name = "01-시스템 환경 설정", description = "메일(Resend API Key/발신자) 및 시스템 전역 설정 키-값 조회/저장·테스트 발송 API")
@RestController
@RequestMapping("/api/system-settings")
@RequiredArgsConstructor
public class SystemSettingController {

    private final SystemSettingService service;
    private final EmailSender emailSender;

    /**
     * 시스템 환경 설정 목록/상세 조회 (getAllSettings)
     * - 주요 처리 흐름: 시스템 환경 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 환경 설정 목록/상세 조회 (getAllSettings)", description = "시스템 환경 설정 GET 엔드포인트(/) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, String>> getAllSettings() {
        return ResponseEntity.ok(service.getAllSettings());
    }

    /**
     * 시스템 환경 설정 메일/독촉 발송 (testEmail)
     * - 주요 처리 흐름: 시스템 환경 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 환경 설정 메일/독촉 발송 (testEmail)", description = "시스템 환경 설정 POST 엔드포인트(/test-email) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/test-email")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Map<String, Object>> testEmail(@RequestBody Map<String, String> body) {
        String targetEmail = body != null ? body.get("targetEmail") : null;
        if (targetEmail == null || targetEmail.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "수신자 이메일 주소를 입력해 주세요."));
        }
        try {
            if (!emailSender.isConfigured()) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "SMTP 또는 메일 발송 서버가 설정되어 있지 않습니다."));
            }
            String testSubject = "[QMS] 메일 발송 연동 테스트 안내";
            String testBody = "<h3>QMS 메일 발송 연동 성공 안내</h3>"
                    + "<p>안녕하세요. 본 메일은 QMS 시스템 설정에서 메일 발송(SMTP/Resend) 연동이 정상적으로 작동하는지 확인하기 위한 테스트 메일입니다.</p>"
                    + "<ul>"
                    + "<li><strong>발송 시각:</strong> " + java.time.LocalDateTime.now() + "</li>"
                    + "<li><strong>수신 대상:</strong> " + targetEmail + "</li>"
                    + "<li><strong>발송 엔진:</strong> " + emailSender.getClass().getSimpleName() + "</li>"
                    + "</ul>"
                    + "<p>정상적으로 수신되셨다면 시스템에서 실제 클레임 및 알림 메일이 안전하게 전송됩니다.</p>";

            emailSender.send(targetEmail.trim(), testSubject, testBody);
            return ResponseEntity.ok(Map.of("success", true, "message", "테스트 메일이 성공적으로 발송되었습니다: " + targetEmail));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("success", false, "message", "메일 발송 실패: " + e.getMessage()));
        }
    }

    /**
     * 시스템 환경 설정 신규 등록/제출 (saveSettings)
     * - 주요 처리 흐름: 시스템 환경 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 환경 설정 신규 등록/제출 (saveSettings)", description = "시스템 환경 설정 POST 엔드포인트(/) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> saveSettings(@RequestBody Map<String, String> settings) {
        service.saveSettings(settings);
        return ResponseEntity.ok().build();
    }

    /**
     * 시스템 환경 설정 목록/상세 조회 (getSetting)
     * - 주요 처리 흐름: 시스템 환경 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 환경 설정 목록/상세 조회 (getSetting)", description = "시스템 환경 설정 GET 엔드포인트(/{key}) - 권한: hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping("/{key}")
    @PreAuthorize("hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<SystemSetting> getSetting(@PathVariable String key) {
        String rawValue = service.getSettingValue(key);
        String responseValue = (isSensitiveKey(key) && rawValue != null && !rawValue.isEmpty())
                ? "********"
                : rawValue;
        SystemSetting setting = SystemSetting.builder()
                .settingKey(key)
                .settingValue(responseValue)
                .build();
        return ResponseEntity.ok(setting);
    }

    /** 표 서식 범례 권한만 있는 계정은 범례 설정만 저장·삭제할 수 있다. */
    private void requireAdminForNonLegendKey(String key, Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(a -> RoleConstants.ADMIN.equals(a.getAuthority()) || RoleConstants.ADMIN_NAME.equals(a.getAuthority()));
        if (!admin && !key.startsWith(LEGEND_KEY_PREFIX)) {
            throw new org.springframework.security.access.AccessDeniedException("이 설정은 시스템 관리자만 변경할 수 있습니다.");
        }
    }

    private static final String LEGEND_KEY_PREFIX = "GRID_SYSTEM_LEGENDS_";

    private boolean isSensitiveKey(String key) {
        if (key == null) return false;
        String upper = key.toUpperCase();
        return upper.contains("KEY") || upper.contains("SECRET") || upper.contains("PASSWORD") || upper.contains("TOKEN");
    }

    /**
     * 시스템 환경 설정 신규 등록/제출 (saveSettingByKey)
     * - 주요 처리 흐름: 시스템 환경 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasAuthority('GRID_SYSTEM_LEGEND_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 환경 설정 신규 등록/제출 (saveSettingByKey)", description = "시스템 환경 설정 POST 엔드포인트(/{key}) - 권한: (hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasAuthority('GRID_SYSTEM_LEGEND_MANAGE')) and !@perm.isManufacturer()")
    @PostMapping("/{key}")
    @PreAuthorize("(hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasAuthority('GRID_SYSTEM_LEGEND_MANAGE')) and !@perm.isManufacturer()")
    public ResponseEntity<Void> saveSettingByKey(@PathVariable String key, @RequestBody Map<String, String> body,
            Authentication authentication) {
        requireAdminForNonLegendKey(key, authentication);
        String value = body != null ? body.get("value") : "";
        service.saveSetting(key, value != null ? value : "", "Updated via Grid Legend/Settings API");
        return ResponseEntity.ok().build();
    }

    /**
     * 시스템 환경 설정 삭제/복구 (deleteSettingByKey)
     * - 주요 처리 흐름: 시스템 환경 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasAuthority('GRID_SYSTEM_LEGEND_MANAGE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "시스템 환경 설정 삭제/복구 (deleteSettingByKey)", description = "시스템 환경 설정 DELETE 엔드포인트(/{key}) - 권한: (hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasAuthority('GRID_SYSTEM_LEGEND_MANAGE')) and !@perm.isManufacturer()")
    @DeleteMapping("/{key}")
    @PreAuthorize("(hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME) or hasAuthority('GRID_SYSTEM_LEGEND_MANAGE')) and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteSettingByKey(@PathVariable String key, Authentication authentication) {
        requireAdminForNonLegendKey(key, authentication);
        service.deleteSetting(key);
        return ResponseEntity.ok().build();
    }
}
