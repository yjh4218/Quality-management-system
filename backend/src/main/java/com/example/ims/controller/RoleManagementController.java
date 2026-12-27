package com.example.ims.controller;

import com.example.ims.entity.Role;
import com.example.ims.service.RoleService;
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
 * [기능 정의] 역할별 허용 메뉴 JSON(allowedMenus)을 조회·수정하고 서버 권한 캐시를 즉시 갱신합니다.
 * [주요 역할] 역할 목록 조회, 권한 매트릭스 업데이트, PermissionService.invalidateCache() 호출
 * [접근 권한/격리 정책] ROLE_ADMIN 전용 (/api/admin/roles/**)
 * [연관 서비스/화면] RoleService / RoleManagementPage.jsx
 */
@Tag(name = "01-역할·권한 매트릭스 관리", description = "8개 역할별 메뉴·액션(VIEW/CREATE/EDIT/DELETE) 동적 권한 설정 및 캐시 무효화 API")
@RestController
@RequestMapping("/api/admin/roles")
@RequiredArgsConstructor
public class RoleManagementController {

    private final RoleService roleService;

    /**
     * 역할·권한 매트릭스 관리 목록/상세 조회 (getAllRoles)
     * - 주요 처리 흐름: 역할·권한 매트릭스 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('roles', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "역할·권한 매트릭스 관리 목록/상세 조회 (getAllRoles)", description = "역할·권한 매트릭스 관리 GET 엔드포인트(/) - 권한: @perm.can('roles', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('roles', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<Role>> getAllRoles() {
        return ResponseEntity.ok(roleService.getAllRoles());
    }

    /**
     * 역할·권한 매트릭스 관리 신규 등록/제출 (createRole)
     * - 주요 처리 흐름: 역할·권한 매트릭스 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "역할·권한 매트릭스 관리 신규 등록/제출 (createRole)", description = "역할·권한 매트릭스 관리 POST 엔드포인트(/) - 권한: hasRole('ADMIN')")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Role> createRole(@jakarta.validation.Valid @RequestBody Role role, @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(roleService.createRole(role, userDetails.getUsername()));
    }

    /**
     * 역할·권한 매트릭스 관리 수정/상태 전이 (updateRole)
     * - 주요 처리 흐름: 역할·권한 매트릭스 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "역할·권한 매트릭스 관리 수정/상태 전이 (updateRole)", description = "역할·권한 매트릭스 관리 PUT 엔드포인트(/{id}) - 권한: hasRole('ADMIN')")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Role> updateRole(@PathVariable Long id, @jakarta.validation.Valid @RequestBody Role role, @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(roleService.updateRole(id, role, userDetails.getUsername()));
    }

    /**
     * 역할·권한 매트릭스 관리 삭제/복구 (deleteRole)
     * - 주요 처리 흐름: 역할·권한 매트릭스 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "역할·권한 매트릭스 관리 삭제/복구 (deleteRole)", description = "역할·권한 매트릭스 관리 DELETE 엔드포인트(/{id}) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteRole(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        roleService.deleteRole(id, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    /**
     * 역할·권한 매트릭스 관리 목록/상세 조회 (getRoleLogs)
     * - 주요 처리 흐름: 역할·권한 매트릭스 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('roles', 'VIEW')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "역할·권한 매트릭스 관리 목록/상세 조회 (getRoleLogs)", description = "역할·권한 매트릭스 관리 GET 엔드포인트(/{id}/logs) - 권한: @perm.can('roles', 'VIEW') and !@perm.isManufacturer()")
    @GetMapping("/{id}/logs")
    @PreAuthorize("@perm.can('roles', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<com.example.ims.entity.AuditLog>> getRoleLogs(@PathVariable Long id) {
        return ResponseEntity.ok(roleService.getRoleLogs(id));
    }
}
