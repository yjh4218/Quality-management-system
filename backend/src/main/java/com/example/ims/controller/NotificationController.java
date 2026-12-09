package com.example.ims.controller;

import com.example.ims.dto.ApiResponse;
import com.example.ims.entity.Notification;
import com.example.ims.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * QMS 통합 알림(Notification) REST 컨트롤러.
 * 모든 사용자가 본인의 알림에 대한 조회 및 읽음 처리를 수행할 수 있도록 설정합니다.
 */
/**
 * [기능 정의] 전자결재·클레임·감리·메일 실패 등 이벤트별 사용자 개인 인앱 알림을 제공합니다.
 * [주요 역할] 알림 목록 조회, 단건/전체 읽음 처리, 미읽음 카운트 반환
 * [접근 권한/격리 정책] 인증된 본인 소유의 알림만 조회·수정 가능(AuthenticationPrincipal 기반 격리)
 * [연관 서비스/화면] NotificationService / NotificationListPage.jsx, App.jsx
 */
@Tag(name = "05-실시간 알림 관리", description = "사용자 인앱 알림 목록, 미읽음 건수 및 일괄 읽음 처리 API")
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * 알림 실시간 수신용 SSE 스트림 구독 엔드포인트
     */
    @Operation(summary = "실시간 알림 관리 조회 (subscribeNotifications)", description = "실시간 알림 관리 GET 엔드포인트(/stream) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribeNotifications(@AuthenticationPrincipal UserDetails userDetails, jakarta.servlet.http.HttpServletResponse response) {
        if (userDetails == null) {
            return null;
        }
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("Connection", "keep-alive");
        return notificationService.subscribe(userDetails.getUsername());
    }

    /**
     * 현재 로그인 사용자의 최근 알림 목록 조회 (최대 30개)
     */
    @Operation(summary = "실시간 알림 관리 목록/상세 조회 (getMyNotifications)", description = "실시간 알림 관리 GET 엔드포인트(/) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping
    public ResponseEntity<ApiResponse<List<Notification>>> getMyNotifications(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false, defaultValue = "false") boolean all) {
        if (userDetails == null) {
            return ResponseEntity.ok(ApiResponse.success(List.of()));
        }
        int limit = (all || (startDate != null && !startDate.isBlank()) || (endDate != null && !endDate.isBlank())) ? 200 : 100;
        List<Notification> list = notificationService.getNotificationsForUser(userDetails.getUsername(), limit, startDate, endDate, all);
        return ResponseEntity.ok(ApiResponse.success(list));
    }

    /**
     * 현재 로그인 사용자의 미읽음 알림 개수 조회
     */
    @Operation(summary = "실시간 알림 관리 통계/KPI 조회 (getUnreadCount)", description = "실시간 알림 관리 GET 엔드포인트(/unread-count) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", 0L)));
        }
        long count = notificationService.getUnreadCountForUser(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", count)));
    }

    /**
     * 알림 단건 읽음 처리
     */
    @Operation(summary = "실시간 알림 관리 등록/처리 (readNotification)", description = "실시간 알림 관리 POST 엔드포인트(/{id}/read) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Void>> readNotification(@PathVariable Long id, 
                                                               @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.badRequest().build();
        }
        notificationService.markAsRead(id, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    /**
     * 사용자의 모든 알림 일괄 읽음 처리
     */
    @Operation(summary = "실시간 알림 관리 목록/상세 조회 (readAllNotifications)", description = "실시간 알림 관리 POST 엔드포인트(/read-all) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/read-all")
    public ResponseEntity<ApiResponse<Void>> readAllNotifications(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.badRequest().build();
        }
        notificationService.markAllAsRead(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    /**
     * 선택된 알림 다건 일괄 읽음 처리
     */
    @Operation(summary = "실시간 알림 관리 등록/처리 (readBatchNotifications)", description = "실시간 알림 관리 POST 엔드포인트(/read-batch) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/read-batch")
    public ResponseEntity<ApiResponse<Void>> readBatchNotifications(@RequestBody Map<String, List<Long>> payload,
                                                                   @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.badRequest().build();
        }
        List<Long> ids = payload != null ? payload.get("ids") : null;
        if (ids != null && !ids.isEmpty()) {
            notificationService.markAsReadBatch(ids, userDetails.getUsername());
        }
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    /**
     * 선택된 알림 다건 일괄 삭제 (Soft Delete)
     */
    @Operation(summary = "실시간 알림 관리 삭제/복구 (deleteBatchNotifications)", description = "실시간 알림 관리 POST 엔드포인트(/delete-batch) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @PostMapping("/delete-batch")
    public ResponseEntity<ApiResponse<Void>> deleteBatchNotifications(@RequestBody Map<String, List<Long>> payload,
                                                                     @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.badRequest().build();
        }
        List<Long> ids = payload != null ? payload.get("ids") : null;
        if (ids != null && !ids.isEmpty()) {
            notificationService.deleteNotificationsBatch(ids, userDetails.getUsername());
        }
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    /**
     * 알림 단건 삭제 (Soft Delete)
     */
    @Operation(summary = "실시간 알림 관리 삭제/복구 (deleteNotification)", description = "실시간 알림 관리 DELETE 엔드포인트(/{id}) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteNotification(@PathVariable Long id,
                                                                 @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.badRequest().build();
        }
        notificationService.deleteNotification(id, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
