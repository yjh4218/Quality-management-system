package com.example.ims.controller;

import com.example.ims.entity.MailDispatchHistory;
import com.example.ims.repository.MailDispatchHistoryRepository;
import com.example.ims.service.MailDispatchHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 클레임·생산감리 관련 발송 메일 이력 조회, 회신 완료 체크 및 리마인드 재발송을 담당합니다.
 * [주요 역할] 도메인별 메일 발송 이력 조회, 회신 여부 업데이트 및 독촉 메일 재전송
 * [접근 권한/격리 정책] 사내 담당자 조회·독촉 가능 (RateLimitFilter 적용)
 * [연관 서비스/화면] MailDispatchHistoryService / ClaimDrawer.jsx, ProductionAuditDrawer.jsx
 */
@Tag(name = "05-메일 발송·회신 이력", description = "발송 메일 추적, 회신 완료 마킹 및 독촉 재발송 API")
@RestController
@RequestMapping("/api/mail-histories")
@RequiredArgsConstructor
public class MailDispatchHistoryController {

    private final MailDispatchHistoryService mailDispatchHistoryService;

    /**
     * 메일 발송·회신 이력 목록/상세 조회 (getHistoriesByDomain)
     * - 주요 처리 흐름: 메일 발송·회신 이력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 발송·회신 이력 목록/상세 조회 (getHistoriesByDomain)", description = "메일 발송·회신 이력 GET 엔드포인트(/domain/{domain}/{sourceId}) - 권한: @perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/domain/{domain}/{sourceId}")
    @PreAuthorize("@perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<MailDispatchHistory>> getHistoriesByDomain(
            @PathVariable String domain,
            @PathVariable Long sourceId) {
        return ResponseEntity.ok(mailDispatchHistoryService.getHistoriesByDomainAndSource(domain, sourceId));
    }

    /**
     * 메일 발송·회신 이력 목록/상세 조회 (getAllHistories)
     * - 주요 처리 흐름: 메일 발송·회신 이력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 발송·회신 이력 목록/상세 조회 (getAllHistories)", description = "메일 발송·회신 이력 GET 엔드포인트(/all) - 권한: @perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/all")
    @PreAuthorize("@perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<?> getAllHistories(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false, defaultValue = "false") boolean all,
            @org.springframework.data.web.PageableDefault(size = 50, sort = "sentAt", direction = org.springframework.data.domain.Sort.Direction.DESC) org.springframework.data.domain.Pageable pageable) {
        if (page != null || size != null) {
            return ResponseEntity.ok(mailDispatchHistoryService.getHistoriesPaged(pageable));
        }
        return ResponseEntity.ok(mailDispatchHistoryService.getAllHistories(startDate, endDate, all));
    }

    /**
     * 메일 발송·회신 이력 통계/KPI 조회 (getManufacturerLeadTimeStats)
     * - 주요 처리 흐름: 메일 발송·회신 이력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 발송·회신 이력 통계/KPI 조회 (getManufacturerLeadTimeStats)", description = "메일 발송·회신 이력 GET 엔드포인트(/analytics/manufacturer-lead-time) - 권한: @perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/analytics/manufacturer-lead-time")
    @PreAuthorize("@perm.can('mailTemplates', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<MailDispatchHistoryRepository.ManufacturerLeadTimeStatsProjection>> getManufacturerLeadTimeStats() {
        return ResponseEntity.ok(mailDispatchHistoryService.getManufacturerLeadTimeStats());
    }

    /**
     * 메일 발송·회신 이력 등록/처리 (markReplied)
     * - 주요 처리 흐름: 메일 발송·회신 이력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 발송·회신 이력 등록/처리 (markReplied)", description = "메일 발송·회신 이력 POST 엔드포인트(/{id}/mark-replied) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @PostMapping("/{id}/mark-replied")
    @PreAuthorize("@perm.can('mailTemplates', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<MailDispatchHistory> markReplied(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> request) {
        String remarks = request != null ? request.get("remarks") : null;
        return ResponseEntity.ok(mailDispatchHistoryService.markRepliedById(id, remarks));
    }

    /**
     * 메일 발송·회신 이력 메일/독촉 발송 (sendReminder)
     * - 주요 처리 흐름: 메일 발송·회신 이력 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "메일 발송·회신 이력 메일/독촉 발송 (sendReminder)", description = "메일 발송·회신 이력 POST 엔드포인트(/{id}/send-reminder) - 권한: hasAnyRole('ADMIN','QUALITY','QUALITY_TEAM')")
    @PostMapping("/{id}/send-reminder")
    @PreAuthorize("@perm.can('mailTemplates', 'SEND_MAIL') and !@perm.isManufacturer()")
    public ResponseEntity<MailDispatchHistory> sendReminder(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        String requesterName = userDetails != null ? userDetails.getUsername() : "USER";
        return ResponseEntity.ok(mailDispatchHistoryService.sendManualReminder(id, requesterName));
    }
}
