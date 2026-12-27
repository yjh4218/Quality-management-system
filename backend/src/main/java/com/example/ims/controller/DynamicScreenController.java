package com.example.ims.controller;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.dynamic.DynamicScreenMetaResponse;
import com.example.ims.dto.dynamic.ScreenCreateRequest;
import com.example.ims.dto.dynamic.ScreenUpdateRequest;
import com.example.ims.dto.dynamic.UserViewUpdateRequest;
import com.example.ims.entity.DynamicScreen;
import com.example.ims.entity.MasterDataSource;
import com.example.ims.entity.SearchFieldCatalog;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.DynamicScreenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 코드 배포 없이 제품 메타 그리드, 클레임 다이나믹 분석 등 동적 화면 스키마와 데이터를 제공합니다.
 * [주요 역할] 화면 정의(컬럼/검색/폼) 조회/저장, 동적 데이터 쿼리 및 사용자 커스텀 뷰 저장
 * [접근 권한/격리 정책] 화면 정의 편집은 ROLE_ADMIN 전용, 조회는 메뉴 권한 보유자 허용(제조사 데이터 격리 포함)
 * [연관 서비스/화면] DynamicScreenService, UserRepository / DynamicScreenRenderer.jsx, ScreenBuilderModal.jsx
 */
@Tag(name = "05-노코드 동적 화면 빌더", description = "Notion형 메타 그리드·검색 필드·폼 필드 동적 정의 및 개인 뷰 저장 API")
@RestController
@RequestMapping("/api/dynamic/screens")
@RequiredArgsConstructor
@Slf4j
public class DynamicScreenController {

    private final DynamicScreenService screenService;
    private final UserRepository userRepository;
    private final com.example.ims.service.ScreenAccess screenAccess;

    private Long getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            return userRepository.findByUsername(auth.getName())
                    .map(User::getId)
                    .orElse(null);
        }
        return null;
    }

    /**
     * 노코드 동적 화면 빌더 목록/상세 조회 (getAllActiveScreens)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 목록/상세 조회 (getAllActiveScreens)", description = "노코드 동적 화면 빌더 GET 엔드포인트(/) - 권한: isAuthenticated()")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<DynamicScreen>> getAllActiveScreens() {
        User user = screenAccess.currentUser();
        return ResponseEntity.ok(screenService.getAllActiveScreens().stream()
                .filter(screen -> screenAccess.canRead(user, screen))
                .toList());
    }

    /**
     * 노코드 동적 화면 빌더 목록/상세 조회 (getScreenMeta)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 목록/상세 조회 (getScreenMeta)", description = "노코드 동적 화면 빌더 GET 엔드포인트(/{id}/meta) - 권한: isAuthenticated()")
    @GetMapping("/{id}/meta")
    @PreAuthorize("@screenAccess.byId(#id)")
    public ResponseEntity<DynamicScreenMetaResponse> getScreenMeta(@PathVariable Long id) {
        Long userId = getCurrentUserId();
        return ResponseEntity.ok(screenService.getScreenMeta(id, userId));
    }

    /**
     * 노코드 동적 화면 빌더 목록/상세 조회 (getScreenMetaByCode)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 목록/상세 조회 (getScreenMetaByCode)", description = "노코드 동적 화면 빌더 GET 엔드포인트(/by-code/{code}/meta) - 권한: isAuthenticated()")
    @GetMapping("/by-code/{code}/meta")
    @PreAuthorize("@screenAccess.byCode(#code)")
    public ResponseEntity<DynamicScreenMetaResponse> getScreenMetaByCode(@PathVariable String code) {
        Long userId = getCurrentUserId();
        return ResponseEntity.ok(screenService.getScreenMetaByCode(code, userId));
    }

    /**
     * 노코드 동적 화면 빌더 신규 등록/제출 (saveUserViews)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 신규 등록/제출 (saveUserViews)", description = "노코드 동적 화면 빌더 PUT 엔드포인트(/{id}/user-views) - 권한: isAuthenticated()")
    @PutMapping("/{id}/user-views")
    @PreAuthorize("@screenAccess.byId(#id)")
    public ResponseEntity<Void> saveUserViews(@PathVariable Long id, @RequestBody UserViewUpdateRequest request) {
        Long userId = getCurrentUserId();
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }
        screenService.saveUserViews(id, userId, request);
        return ResponseEntity.ok().build();
    }

    /**
     * 노코드 동적 화면 빌더 신규 등록/제출 (createScreen)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 신규 등록/제출 (createScreen)", description = "노코드 동적 화면 빌더 POST 엔드포인트(/) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PostMapping
    @PreAuthorize("@perm.can('screenPositionManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<DynamicScreen> createScreen(@Valid @RequestBody ScreenCreateRequest request) {
        log.info("[DYNAMIC SCREEN] Request to create screen code={}, name={}", request.getScreenCode(), request.getScreenName());
        DynamicScreen created = screenService.createScreen(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * 노코드 동적 화면 빌더 수정/상태 전이 (updateScreen)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 수정/상태 전이 (updateScreen)", description = "노코드 동적 화면 빌더 PUT 엔드포인트(/{id}) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('screenPositionManagement', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<DynamicScreen> updateScreen(@PathVariable Long id, @Valid @RequestBody ScreenUpdateRequest request) {
        log.info("[DYNAMIC SCREEN] Request to update screen id={}, name={}", id, request.getScreenName());
        DynamicScreen updated = screenService.updateScreen(id, request);
        return ResponseEntity.ok(updated);
    }

    /**
     * 노코드 동적 화면 빌더 목록/상세 조회 (getSearchFieldCatalogs)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 목록/상세 조회 (getSearchFieldCatalogs)", description = "노코드 동적 화면 빌더 GET 엔드포인트(/catalogs) - 권한: isAuthenticated()")
    @GetMapping("/catalogs")
    @PreAuthorize("@perm.can('screenPositionManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<SearchFieldCatalog>> getSearchFieldCatalogs() {
        return ResponseEntity.ok(screenService.getAllSearchCatalogs());
    }

    /**
     * 노코드 동적 화면 빌더 목록/상세 조회 (getMasterDataSources)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 목록/상세 조회 (getMasterDataSources)", description = "노코드 동적 화면 빌더 GET 엔드포인트(/data-sources) - 권한: isAuthenticated()")
    @GetMapping("/data-sources")
    @PreAuthorize("@perm.can('screenPositionManagement', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<MasterDataSource>> getMasterDataSources() {
        return ResponseEntity.ok(screenService.getAllMasterDataSources());
    }

    /**
     * 노코드 동적 화면 빌더 삭제/복구 (deleteScreen)
     * - 주요 처리 흐름: 노코드 동적 화면 빌더 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "노코드 동적 화면 빌더 삭제/복구 (deleteScreen)", description = "노코드 동적 화면 빌더 DELETE 엔드포인트(/{id}) - 권한: hasAuthority(T(com.example.ims.config.RoleConstants).ADMIN) or hasRole(T(com.example.ims.config.RoleConstants).ADMIN_NAME)")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('screenPositionManagement', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteScreen(@PathVariable Long id) {
        log.info("[DYNAMIC SCREEN] Request to deactivate screen id={}", id);
        screenService.deactivateScreen(id);
        return ResponseEntity.noContent().build();
    }
}

