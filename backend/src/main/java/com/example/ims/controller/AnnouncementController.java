package com.example.ims.controller;

import com.example.ims.dto.AnnouncementEmailSendRequestDto;
import com.example.ims.dto.UserRecipientDto;
import com.example.ims.entity.Announcement;
import com.example.ims.entity.AnnouncementCategory;
import com.example.ims.service.AnnouncementService;
import com.example.ims.service.AnnouncementCategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 전체공지사항(Announcement) REST 컨트롤러.
 * [보안 & RBAC] @PreAuthorize와 @perm.can을 통해 메뉴별 인가 처리를 제어합니다.
 */
/**
 * [기능 정의] 전사 및 협력사 대상 전체공지사항 관리와 통합 수신자 주소록 검색 API를 제공합니다.
 * [주요 역할] 공지 등록/수정/발송, 초안 수신자 미리보기, 사용자+제조사 마스터 통합 수신자 검색
 * [접근 권한/격리 정책] @perm.can('announcements', ...), search-recipients는 ROLE_MANUFACTURER 접속 시 자사 연락처로만 수평 격리
 * [연관 서비스/화면] AnnouncementService, AnnouncementCategoryService / AnnouncementManagementPage.jsx, ClaimDrawer.jsx, CoaRequestPreviewModal.jsx
 */
@Tag(name = "05-전체공지·수신자 검색", description = "전체공지 CRUD, 발송 대상자 미리보기 및 제조사 한정 수신자 검색 API")
@RestController
@RequestMapping("/api/announcements")
@RequiredArgsConstructor
public class AnnouncementController {

    private final AnnouncementService announcementService;
    private final AnnouncementCategoryService categoryService;
    private final com.example.ims.service.MakerEmailAccess makerEmailAccess;
    private final com.example.ims.service.PermissionService permissionService;

    /**
     * 모든 전체공지 조회 (관리자/운영모니터링 전체 목록용)
     */
    @Operation(summary = "전체공지·수신자 검색 목록/상세 조회 (getAllAnnouncements)", description = "전체공지·수신자 검색 GET 엔드포인트(/) - 권한: @perm.can('announcements', 'VIEW')")
    @GetMapping
    @PreAuthorize("@perm.can('announcements', 'VIEW')")
    public ResponseEntity<List<Announcement>> getAllAnnouncements(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(announcementService.getAnnouncementsFor(userDetails.getUsername()));
    }

    /**
     * 현재 로그인 사용자 대상의 대시보드용 활성 공지사항 조회
     */
    @Operation(summary = "전체공지·수신자 검색 목록/상세 조회 (getActiveAnnouncements)", description = "전체공지·수신자 검색 GET 엔드포인트(/active) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/active")
    @PreAuthorize("@perm.can('announcements', 'VIEW')")
    public ResponseEntity<List<Announcement>> getActiveAnnouncements(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(announcementService.getActiveAnnouncementsForUser(userDetails.getUsername()));
    }

    /**
     * 신규 전체공지 등록
     */
    @Operation(summary = "전체공지·수신자 검색 신규 등록/제출 (createAnnouncement)", description = "전체공지·수신자 검색 POST 엔드포인트(/) - 권한: @perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping
    @PreAuthorize("@perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<Announcement> createAnnouncement(@jakarta.validation.Valid @RequestBody Announcement announcement,
                                                           @AuthenticationPrincipal UserDetails userDetails) {
        announcement.setId(null);
        return ResponseEntity.ok(announcementService.createAnnouncement(announcement, userDetails.getUsername()));
    }

    /**
     * 전체공지 정보 수정
     */
    @Operation(summary = "전체공지·수신자 검색 수정/상태 전이 (updateAnnouncement)", description = "전체공지·수신자 검색 PUT 엔드포인트(/{id}) - 권한: @perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<Announcement> updateAnnouncement(@PathVariable Long id,
                                                           @jakarta.validation.Valid @RequestBody Announcement announcement,
                                                           @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(announcementService.updateAnnouncement(id, announcement, userDetails.getUsername()));
    }

    /**
     * 전체공지 삭제 (Soft Delete)
     */
    @Operation(summary = "전체공지·수신자 검색 삭제/복구 (deleteAnnouncement)", description = "전체공지·수신자 검색 DELETE 엔드포인트(/{id}) - 권한: @perm.can('announcements', 'DELETE') and !@perm.isManufacturer()")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('announcements', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteAnnouncement(@PathVariable Long id,
                                                    @AuthenticationPrincipal UserDetails userDetails) {
        announcementService.deleteAnnouncement(id, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    /**
     * 전체공지 대상 사용자들에게 이메일 발송 (지정된 커스텀 수신 목록이 있으면 해당 목록으로 발송)
     */
    @Operation(summary = "전체공지·수신자 검색 메일/독촉 발송 (sendAnnouncementEmail)", description = "전체공지·수신자 검색 POST 엔드포인트(/{id}/send-email) - 권한: @perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    @PostMapping("/{id}/send-email")
    @PreAuthorize("@perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<Void> sendAnnouncementEmail(
            @PathVariable Long id,
            @RequestBody(required = false) AnnouncementEmailSendRequestDto request) {
        if (request != null && request.getRecipientEmails() != null) {
            announcementService.sendAnnouncementEmail(id, request.getRecipientEmails());
        } else {
            announcementService.sendAnnouncementEmail(id);
        }
        return ResponseEntity.ok().build();
    }

    /**
     * 특정 공지의 실제 수신 대상자 리스트 조회
     */
    @Operation(summary = "전체공지·수신자 검색 목록/상세 조회 (getAnnouncementRecipients)", description = "전체공지·수신자 검색 GET 엔드포인트(/{id}/recipients) - 권한: @perm.can('announcements', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/{id}/recipients")
    @PreAuthorize("@perm.can('announcements', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<UserRecipientDto>> getAnnouncementRecipients(@PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (announcementService.isManufacturerUser(userDetails.getUsername())) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(hideMakerEmails(announcementService.getRecipientsForAnnouncement(id)));
    }

    /**
     * 작성/수정 중인 공지 초안 기준 수신 대상자 리스트 실시간 미리보기
     */
    @Operation(summary = "전체공지·수신자 검색 미리보기 데이터 조회 (previewRecipients)", description = "전체공지·수신자 검색 POST 엔드포인트(/preview-recipients) - 권한: @perm.can('announcements', 'VIEW') and !@perm.isManufacturer()")
    @PostMapping("/preview-recipients")
    @PreAuthorize("@perm.can('announcements', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<UserRecipientDto>> previewRecipients(@RequestBody Announcement announcement,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (announcementService.isManufacturerUser(userDetails.getUsername())) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(hideMakerEmails(announcementService.getPreviewRecipients(announcement)));
    }

    /**
     * 공지/품질/감리/클레임 수신자 추가를 위한 사용자 및 제조사 담당자 통합 검색
     */
    @Operation(summary = "전체공지·수신자 검색 목록/상세 조회 (searchRecipients)", description = "전체공지·수신자 검색 GET 엔드포인트(/search-recipients) - 권한: @perm.can('announcements', 'VIEW') or @perm.can('claims', 'VIEW') or hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'SALES', 'RESPONSIBLE_SALES', 'MANUFACTURER')")
    @GetMapping("/search-recipients")
    @PreAuthorize("@perm.can('announcements', 'VIEW') or @perm.can('claims', 'VIEW')")
    public ResponseEntity<List<UserRecipientDto>> searchRecipients(
            @RequestParam(required = false, defaultValue = "") String keyword,
            @RequestParam(required = false) String manufacturerName,
            @RequestParam(required = false, defaultValue = "false") boolean includeAll,
            @AuthenticationPrincipal UserDetails userDetails) {
        String username = userDetails != null ? userDetails.getUsername() : null;
        return ResponseEntity.ok(hideMakerEmails(
                announcementService.searchRecipients(keyword, manufacturerName, includeAll, username)));
    }

    /** 당사가 아닌 회사의 주소만 가린다. 공지 메일은 공지 편집 칸으로 보내므로 그 칸은 그대로 받는다. */
    private List<UserRecipientDto> hideMakerEmails(List<UserRecipientDto> recipients) {
        if (makerEmailAccess.visible() || permissionService.can("announcements", "EDIT")) {
            return recipients;
        }
        recipients.stream()
                .filter(r -> r.getCompanyName() != null && !r.getCompanyName().isBlank()
                        && !com.example.ims.service.ManufacturerScope.isHeadquarters(r.getCompanyName()))
                .forEach(r -> r.setEmail(com.example.ims.util.EmailMask.partial(r.getEmail())));
        return recipients;
    }

    // --- Announcement Category APIs ---

    /**
     * 전체공지·수신자 검색 목록/상세 조회 (getAllCategories)
     * - 주요 처리 흐름: 전체공지·수신자 검색 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('announcements', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전체공지·수신자 검색 목록/상세 조회 (getAllCategories)", description = "전체공지·수신자 검색 GET 엔드포인트(/categories) - 권한: @perm.can('announcementCategories', 'VIEW') or @perm.can('announcements', 'VIEW')")
    @GetMapping("/categories")
    @PreAuthorize("@perm.can('announcementCategories', 'VIEW') or @perm.can('announcements', 'VIEW')")
    public ResponseEntity<List<AnnouncementCategory>> getAllCategories() {
        return ResponseEntity.ok(categoryService.getAllCategories());
    }

    /**
     * 전체공지·수신자 검색 신규 등록/제출 (createCategory)
     * - 주요 처리 흐름: 전체공지·수신자 검색 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('announcementCategories', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전체공지·수신자 검색 신규 등록/제출 (createCategory)", description = "전체공지·수신자 검색 POST 엔드포인트(/categories) - 권한: @perm.can('announcementCategories', 'EDIT')")
    @PostMapping("/categories")
    @PreAuthorize("@perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<AnnouncementCategory> createCategory(@RequestBody AnnouncementCategory category) {
        category.setId(null);
        category.setDeleted(false);
        return ResponseEntity.ok(categoryService.createCategory(category));
    }

    /**
     * 전체공지·수신자 검색 수정/상태 전이 (updateCategory)
     * - 주요 처리 흐름: 전체공지·수신자 검색 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('announcementCategories', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전체공지·수신자 검색 수정/상태 전이 (updateCategory)", description = "전체공지·수신자 검색 PUT 엔드포인트(/categories/{id}) - 권한: @perm.can('announcementCategories', 'EDIT')")
    @PutMapping("/categories/{id}")
    @PreAuthorize("@perm.can('announcements', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<AnnouncementCategory> updateCategory(@PathVariable Long id,
                                                                   @RequestBody AnnouncementCategory category) {
        return ResponseEntity.ok(categoryService.updateCategory(id, category));
    }

    /**
     * 전체공지·수신자 검색 삭제/복구 (deleteCategory)
     * - 주요 처리 흐름: 전체공지·수신자 검색 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('announcementCategories', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "전체공지·수신자 검색 삭제/복구 (deleteCategory)", description = "전체공지·수신자 검색 DELETE 엔드포인트(/categories/{id}) - 권한: @perm.can('announcementCategories', 'DELETE')")
    @DeleteMapping("/categories/{id}")
    @PreAuthorize("@perm.can('announcements', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteCategory(@PathVariable Long id) {
        categoryService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }
}
