package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.dynamic.DynamicMenuBatchReorderDto;
import com.example.ims.dto.dynamic.DynamicMenuRequest;
import com.example.ims.dto.dynamic.DynamicMenuResponse;
import com.example.ims.dto.dynamic.ScreenMenuMappingResponse;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.DynamicMenuService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 프론트엔드 좌측 사이드바 메뉴 트리 구성, 순서 변경 및 역할별 메뉴 권한을 관리합니다.
 * [주요 역할] 사용자 로그인 권한 기반 노출 메뉴 트리 조회, 메뉴 추가/수정/정렬/보호 설정
 * [접근 권한/격리 정책] 로그인 사용자 메뉴 트리 조회 허용, 트리/권한 변경은 ROLE_ADMIN 전용
 * [연관 서비스/화면] DynamicMenuService, UserRepository / ScreenMenuManagementPage.jsx, App.jsx
 */
@Tag(name = "05-동적 메뉴·권한 트리", description = "사이드바 동적 메뉴 계층 구조 및 역할별 메뉴 권한(VIEW/EDIT) API")
@RestController
@RequestMapping("/api/dynamic/menus")
@RequiredArgsConstructor
@Slf4j
public class DynamicMenuController {

    private final DynamicMenuService menuService;
    private final UserRepository userRepository;

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            return userRepository.findByUsername(auth.getName()).orElse(null);
        }
        return null;
    }

    /**
     * 동적 메뉴·권한 트리 목록/상세 조회 (getMyMenus)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: SecurityConfig 전역 인증/인가 정책 적용
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 목록/상세 조회 (getMyMenus)", description = "동적 메뉴·권한 트리 GET 엔드포인트(/my-menus) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/my-menus")
    public ResponseEntity<List<DynamicMenuResponse>> getMyMenus() {
        User user = getCurrentUser();
        if (user == null) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        return ResponseEntity.ok(menuService.getMyMenus(user));
    }

    /**
     * 동적 메뉴·권한 트리 목록/상세 조회 (getAllMenusTree)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 목록/상세 조회 (getAllMenusTree)", description = "동적 메뉴·권한 트리 GET 엔드포인트(/tree) - 관리자 전체 트리, 일반/제조사 계정은 권한 허용 노드만 필터링 반환")
    @GetMapping("/tree")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<DynamicMenuResponse>> getAllMenusTree() {
        User user = getCurrentUser();
        if (user == null) {
            return ResponseEntity.ok(Collections.emptyList());
        }
        if (RoleConstants.ADMIN.equalsIgnoreCase(user.getRole())
                || RoleConstants.ADMIN_NAME.equalsIgnoreCase(user.getRole())) {
            return ResponseEntity.ok(menuService.getAllMenusTree());
        }
        return ResponseEntity.ok(menuService.getMyMenus(user));
    }

    /**
     * 동적 메뉴·권한 트리 신규 등록/제출 (createMenu)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 신규 등록/제출 (createMenu)", description = "동적 메뉴·권한 트리 POST 엔드포인트(/) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping
    @PreAuthorize("hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DynamicMenuResponse> createMenu(@RequestBody DynamicMenuRequest req) {
        log.info("[DYNAMIC MENU] Creating menu: {}", req.getMenuName());
        return ResponseEntity.ok(menuService.createMenu(req));
    }

    /**
     * 동적 메뉴·권한 트리 수정/상태 전이 (updateMenu)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 수정/상태 전이 (updateMenu)", description = "동적 메뉴·권한 트리 PUT 엔드포인트(/{id}) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<DynamicMenuResponse> updateMenu(@PathVariable Long id, @RequestBody DynamicMenuRequest req) {
        log.info("[DYNAMIC MENU] Updating menu ID: {}, name: {}", id, req.getMenuName());
        return ResponseEntity.ok(menuService.updateMenu(id, req));
    }

    /**
     * 동적 메뉴·권한 트리 삭제/복구 (deleteMenu)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 삭제/복구 (deleteMenu)", description = "동적 메뉴·권한 트리 DELETE 엔드포인트(/{id}) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> deleteMenu(@PathVariable Long id) {
        log.info("[DYNAMIC MENU] Deleting menu ID: {}", id);
        menuService.deleteMenu(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * 동적 메뉴·권한 트리 목록/상세 조회 (getScreenMenuMappings)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 목록/상세 조회 (getScreenMenuMappings)", description = "동적 메뉴·권한 트리 GET 엔드포인트(/screens) - 권한: ROLE_ADMIN")
    @GetMapping("/screens")
    @PreAuthorize("hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<List<ScreenMenuMappingResponse>> getScreenMenuMappings() {
        return ResponseEntity.ok(menuService.getScreenMenuMappings());
    }

    /**
     * 동적 메뉴·권한 트리 전체 수정 (linkScreenToMenu)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 전체 수정 (linkScreenToMenu)", description = "동적 메뉴·권한 트리 PUT 엔드포인트(/screens/{screenId}/link) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/screens/{screenId}/link")
    @PreAuthorize("hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<ScreenMenuMappingResponse> linkScreenToMenu(
            @PathVariable Long screenId,
            @RequestBody DynamicMenuRequest req) {
        log.info("[DYNAMIC MENU] Linking screen ID: {} to parent menu ID: {}", screenId, req.getParentId());
        return ResponseEntity.ok(menuService.linkScreenToMenu(screenId, req));
    }

    /**
     * 동적 메뉴·권한 트리 전체 수정 (batchReorderMenus)
     * - 주요 처리 흐름: 동적 메뉴·권한 트리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "동적 메뉴·권한 트리 전체 수정 (batchReorderMenus)", description = "동적 메뉴·권한 트리 PUT 엔드포인트(/batch-reorder) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/batch-reorder")
    @PreAuthorize("hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    public ResponseEntity<Void> batchReorderMenus(@RequestBody List<DynamicMenuBatchReorderDto> items) {
        log.info("[DYNAMIC MENU] Batch reordering {} items", items != null ? items.size() : 0);
        menuService.batchReorderMenus(items);
        return ResponseEntity.ok().build();
    }
}

