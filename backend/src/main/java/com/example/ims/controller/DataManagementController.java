package com.example.ims.controller;

import com.example.ims.dto.TrashItemDto;
import com.example.ims.service.DataManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 논리 삭제(is_deleted=true)된 제품·제조사·클레임 등의 데이터를 조회하고 복구합니다.
 * [주요 역할] 도메인별 삭제 항목 목록 조회, 단건/다건 복원 처리
 * [접근 권한/격리 정책] ROLE_ADMIN 전용 (/api/admin/trash/**)
 * [연관 서비스/화면] DataManagementService / TrashBinPage.jsx
 */
@Tag(name = "01-휴지통·데이터 복구", description = "Soft Delete 된 엔티티 통합 조회 및 원상 복구 API")
@RestController
@RequestMapping("/api/admin/trash")
@RequiredArgsConstructor
@Slf4j
public class DataManagementController {

    private final DataManagementService dataManagementService;

    /**
     * 휴지통·데이터 복구 목록/상세 조회 (getTrashItems)
     * - 주요 처리 흐름: 휴지통·데이터 복구 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trashBin', 'VIEW') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "휴지통·데이터 복구 목록/상세 조회 (getTrashItems)", description = "휴지통·데이터 복구 GET 엔드포인트(/) - 권한: @perm.can('trashBin', 'VIEW') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @GetMapping
    @PreAuthorize("@perm.can('trashBin', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<TrashItemDto>> getTrashItems() {
        return ResponseEntity.ok(dataManagementService.getTrashItems());
    }

    /**
     * 휴지통·데이터 복구 삭제/복구 (restoreItem)
     * - 주요 처리 흐름: 휴지통·데이터 복구 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trashBin', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "휴지통·데이터 복구 삭제/복구 (restoreItem)", description = "휴지통·데이터 복구 POST 엔드포인트(/{type}/{id}/restore) - 권한: @perm.can('trashBin', 'EDIT') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping("/{type}/{id}/restore")
    // 제품·제조사 복구는 시스템 관리자만. 나머지 유형은 휴지통 삭제 칸으로 한다.
    @PreAuthorize("@perm.can('trashBin', 'DELETE') and !@perm.isManufacturer() and (hasRole('ADMIN') "
            + "or {'CLAIM', 'AUDIT', 'INBOUND', 'MANUFACTURER_AUDIT'}.contains(#type.toUpperCase()))")
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public ResponseEntity<?> restoreItem(@PathVariable String type, @PathVariable Long id) {
        try {
            dataManagementService.restoreItem(type, id);
            return ResponseEntity.ok(Map.of("message", "항목이 성공적으로 복구되었습니다."));
        } catch (IllegalStateException e) {
            log.warn("[TRASH] Restoration conflict: {}", e.getMessage());
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("error", "Conflict", "message", e.getMessage()));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            log.warn("[TRASH] Restoration data integrity conflict: {}", e.getMessage());
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("error", "DataIntegrityViolation", "message", "유니크 제약조건 충돌로 인해 복구할 수 없습니다: " + e.getMessage()));
        } catch (Exception e) {
            log.error("[TRASH] Restoration failed: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage(), "message", e.getMessage()));
        }
    }

    /**
     * 휴지통·데이터 복구 삭제/복구 (hardDelete)
     * - 주요 처리 흐름: 휴지통·데이터 복구 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('trashBin', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "휴지통·데이터 복구 삭제/복구 (hardDelete)", description = "휴지통·데이터 복구 DELETE 엔드포인트(/{type}/{id}) - 권한: @perm.can('trashBin', 'DELETE') or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/{type}/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public ResponseEntity<?> hardDelete(@PathVariable String type, @PathVariable Long id, java.security.Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).body(Map.of("error", "인증이 필요합니다."));
        }
        try {
            dataManagementService.hardDelete(type, id, principal.getName());
            return ResponseEntity.ok(Map.of("message", "항목이 영구적으로 삭제되었습니다."));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            log.warn("[TRASH] Hard delete data integrity conflict: {}", e.getMessage());
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("error", "DataIntegrityViolation", "message", e.getMessage() != null ? e.getMessage() : "참조 무결성 제약조건에 위배되어 영구 삭제할 수 없습니다."));
        } catch (IllegalArgumentException e) {
            log.warn("[TRASH] Hard delete bad argument: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", "BadRequest", "message", e.getMessage()));
        } catch (Exception e) {
            log.error("[TRASH] Hard delete failed: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }
}
