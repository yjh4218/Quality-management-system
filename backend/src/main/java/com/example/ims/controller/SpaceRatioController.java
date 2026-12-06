package com.example.ims.controller;

import com.example.ims.entity.PackagingSpaceRule;
import com.example.ims.entity.SpaceRatioCheckLog;
import com.example.ims.service.packaging.spaceratio.SpaceRatioRequest;
import com.example.ims.service.packaging.spaceratio.SpaceRatioResult;
import com.example.ims.service.packaging.spaceratio.SpaceRatioRuleService;
import com.example.ims.service.packaging.spaceratio.SpaceRatioService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

/**
 * 국가별 포장공간비율 자동검증 및 독립 계산용 API 컨트롤러
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SpaceRatioController {

    private final SpaceRatioService spaceRatioService;
    private final SpaceRatioRuleService spaceRatioRuleService;

    /**
     * 특정 상품 기준 6개국 포장공간비율 자동 검증 실행 API
     */
    @PostMapping("/products/{productId}/space-ratio-check")
    @PreAuthorize("hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')")
    public ResponseEntity<List<SpaceRatioResult>> checkProductSpaceRatio(
            @PathVariable Long productId,
            Principal principal) {
        String username = principal != null ? principal.getName() : "Anonymous";
        List<SpaceRatioResult> results = spaceRatioService.checkProductSpaceRatio(productId, username);
        return ResponseEntity.ok(results);
    }

    /**
     * 독립 계산기 전용 6개국 공간비율 산출 API
     */
    @PostMapping("/space-ratio/calculator")
    @PreAuthorize("hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')")
    public ResponseEntity<List<SpaceRatioResult>> calculateSpaceRatio(
            @RequestBody SpaceRatioRequest request,
            Principal principal) {
        String username = principal != null ? principal.getName() : "Anonymous";
        List<SpaceRatioResult> results = spaceRatioService.calculateSpaceRatio(request, username);
        return ResponseEntity.ok(results);
    }

    /**
     * 포장공간비율 검증 이력 최신순 조회 API (페이징 필수 정책 준수)
     */
    @GetMapping("/space-ratio/logs")
    @PreAuthorize("hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'quality') or hasAuthority('MENU_PACKAGING_VIEW')")
    public ResponseEntity<Page<SpaceRatioCheckLog>> getLogs(
            @PageableDefault(size = 20, sort = "checkedAt") Pageable pageable) {
        Page<SpaceRatioCheckLog> logs = spaceRatioService.getCheckLogs(com.example.ims.util.PageableUtils.clamp(pageable));
        return ResponseEntity.ok(logs);
    }

    /**
     * 국가별 포장공간비율 법규 기준 목록 조회 API (DB 동적 관리)
     */
    @GetMapping("/space-ratio/rules")
    @PreAuthorize("hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')")
    public ResponseEntity<List<PackagingSpaceRule>> getSpaceRatioRules() {
        return ResponseEntity.ok(spaceRatioRuleService.getAllRules());
    }

    /**
     * 국가별 포장공간비율 법규 기준 개정/수정 API (AuditLog 자동 기록)
     */
    @PutMapping("/space-ratio/rules/{id}")
    @PreAuthorize("hasRole('ADMIN') or @perm.canAny('EDIT', 'spaceRatioCalculator', 'quality') or hasAuthority('MENU_PACKAGING_EDIT') or hasAuthority('MENU_QUALITY_EDIT')")
    public ResponseEntity<PackagingSpaceRule> updateSpaceRatioRule(
            @PathVariable Long id,
            @RequestBody PackagingSpaceRule request,
            Principal principal) {
        String username = principal != null ? principal.getName() : "Anonymous";
        return ResponseEntity.ok(spaceRatioRuleService.updateRule(id, request, username));
    }
}
