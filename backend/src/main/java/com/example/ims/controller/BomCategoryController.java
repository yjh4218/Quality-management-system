package com.example.ims.controller;

import com.example.ims.entity.BomCategory;
import com.example.ims.service.BomCategoryService;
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
 * [기능 정의] 포장재 BOM 품목 분류(단상자, 용기, 캡 등) 카테고리를 관리하는 컨트롤러입니다.
 * [주요 역할] BOM 카테고리 목록 조회, 신규 등록, 수정 및 정렬 관리
 * [접근 권한/격리 정책] @perm.can('bomCategories', ...) 기반 조회·편집 통제
 * [연관 서비스/화면] BomCategoryService / BomCategoryManagementPage.jsx
 */
@Tag(name = "02-BOM 유형 관리", description = "포장재 BOM 분류 카테고리 기준정보 관리 API")
@RestController
@RequestMapping("/api/admin/bom-categories")
@RequiredArgsConstructor
public class BomCategoryController {

    private final BomCategoryService service;

    /**
     * BOM 유형 관리 목록/상세 조회 (getActiveCategories)
     * - 주요 처리 흐름: BOM 유형 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "BOM 유형 관리 목록/상세 조회 (getActiveCategories)", description = "BOM 유형 관리 GET 엔드포인트(/active) - 권한: isAuthenticated()")
    @GetMapping("/active")
    @PreAuthorize("isAuthenticated() and !hasRole('MANUFACTURER')")
    public ResponseEntity<List<BomCategory>> getActiveCategories() {
        return ResponseEntity.ok(service.getAllActiveCategories());
    }

    /**
     * BOM 유형 관리 목록/상세 조회 (getAllCategories)
     * - 주요 처리 흐름: BOM 유형 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "BOM 유형 관리 목록/상세 조회 (getAllCategories)", description = "BOM 유형 관리 GET 엔드포인트(/all) - 권한: hasRole('ADMIN')")
    @GetMapping("/all")
    @PreAuthorize("@perm.can('bomCategories', 'VIEW') and !@perm.isManufacturer()")
    public ResponseEntity<List<BomCategory>> getAllCategories() {
        return ResponseEntity.ok(service.getAllCategories());
    }

    /**
     * BOM 유형 관리 신규 등록/제출 (saveCategory)
     * - 주요 처리 흐름: BOM 유형 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "BOM 유형 관리 신규 등록/제출 (saveCategory)", description = "BOM 유형 관리 POST 엔드포인트(/) - 권한: hasRole('ADMIN')")
    @PostMapping
    @PreAuthorize("@perm.can('bomCategories', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<BomCategory> saveCategory(
            @jakarta.validation.Valid @RequestBody BomCategory category,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.saveCategory(category, userDetails.getUsername()));
    }

    /**
     * BOM 유형 관리 삭제/복구 (softDelete)
     * - 주요 처리 흐름: BOM 유형 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "BOM 유형 관리 삭제/복구 (softDelete)", description = "BOM 유형 관리 DELETE 엔드포인트(/{id}/soft) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/{id}/soft")
    @PreAuthorize("@perm.can('bomCategories', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> softDelete(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        service.softDelete(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }

    /**
     * BOM 유형 관리 삭제/복구 (hardDelete)
     * - 주요 처리 흐름: BOM 유형 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasRole('ADMIN')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "BOM 유형 관리 삭제/복구 (hardDelete)", description = "BOM 유형 관리 DELETE 엔드포인트(/{id}/hard) - 권한: hasRole('ADMIN')")
    @DeleteMapping("/{id}/hard")
    @PreAuthorize("@perm.can('bomCategories', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> hardDelete(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        service.hardDelete(id, userDetails.getUsername());
        return ResponseEntity.ok().build();
    }
}
