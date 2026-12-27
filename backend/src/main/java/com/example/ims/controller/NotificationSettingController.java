package com.example.ims.controller;

import com.example.ims.dto.ApiResponse;
import com.example.ims.entity.NotificationSetting;
import com.example.ims.repository.NotificationSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 사용자 또는 관리자 단위의 이벤트별 알림 수신 채널 설정을 조회·변경합니다.
 * [주요 역할] 알림 수신 옵션 조회 및 업데이트
 * [접근 권한/격리 정책] 본인 설정 수정 또는 관리자 전역 설정 권한 통제
 * [연관 서비스/화면] NotificationSettingRepository / NotificationSettingsPage.jsx
 */
@Tag(name = "05-알림 수신 설정", description = "사용자별/시스템 알림 채널(인앱·이메일·SMS) 활성화 설정 API")
@RestController
@RequestMapping("/api/notifications/settings")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ROLE_ADMIN', 'ROLE_RESPONSIBLE_SALES')")
public class NotificationSettingController {

    private final NotificationSettingRepository notificationSettingRepository;

    /**
     * 알림 수신 설정 목록/상세 조회 (getAllSettings)
     * - 주요 처리 흐름: 알림 수신 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "알림 수신 설정 목록/상세 조회 (getAllSettings)", description = "알림 수신 설정 GET 엔드포인트(/) - 권한: @perm.can('notificationSettings', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('notificationSettings', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<ApiResponse<List<NotificationSetting>>> getAllSettings() {
        List<NotificationSetting> settings = notificationSettingRepository.findAll();
        return ResponseEntity.ok(ApiResponse.success(settings));
    }

    /**
     * 알림 수신 설정 신규 등록/제출 (createSetting)
     * - 주요 처리 흐름: 알림 수신 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "알림 수신 설정 신규 등록/제출 (createSetting)", description = "알림 수신 설정 POST 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping
    @PreAuthorize("@perm.can('notificationSettings', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<ApiResponse<NotificationSetting>> createSetting(@RequestBody NotificationSetting setting) {
        if (notificationSettingRepository.existsByEventType(setting.getEventType())) {
            throw new RuntimeException("이미 존재하는 이벤트 코드입니다.");
        }
        if (setting.getSourceAction() == null || setting.getSourceAction().trim().isEmpty()) {
            setting.setSourceAction("CREATE");
        }
        setting.setId(null);
        NotificationSetting saved = notificationSettingRepository.save(setting);
        return ResponseEntity.ok(ApiResponse.success(saved));
    }

    /**
     * 알림 수신 설정 수정/상태 전이 (updateSetting)
     * - 주요 처리 흐름: 알림 수신 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "알림 수신 설정 수정/상태 전이 (updateSetting)", description = "알림 수신 설정 PUT 엔드포인트(/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('notificationSettings', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<ApiResponse<NotificationSetting>> updateSetting(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody com.example.ims.dto.NotificationSettingUpdateDto payload) {
        
        NotificationSetting setting = notificationSettingRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("알림 설정을 찾을 수 없습니다."));

        if (payload.displayName() != null) {
            setting.setDisplayName(payload.displayName());
        }
        if (payload.description() != null) {
            setting.setDescription(payload.description());
        }
        if (payload.targetRoles() != null) {
            setting.setTargetRoles(payload.targetRoles());
        }
        if (payload.sourceDomain() != null) {
            setting.setSourceDomain(payload.sourceDomain());
        }
        if (payload.sourceAction() != null && !payload.sourceAction().trim().isEmpty()) {
            setting.setSourceAction(payload.sourceAction());
        }
        
        NotificationSetting saved = notificationSettingRepository.save(setting);
        return ResponseEntity.ok(ApiResponse.success(saved));
    }
}
