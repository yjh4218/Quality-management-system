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
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * 국가별 포장공간비율 자동검증 및 독립 계산용 API 컨트롤러
 */
/**
 * [기능 정의] 단상자·제품 체적 대비 포장공간비율(%) 적합성을 계산하고 품목별 검증 이력을 관리합니다.
 * [주요 역할] 품목 연계 공간비율 판정, 독립 계산기 시뮬레이션, 검증 로그 조회 및 법적 허용비율 규칙 설정
 * [접근 권한/격리 정책] ROLE_RESPONSIBLE_SALES 동적 권한 및 인증 사용자 접근 통제
 * [연관 서비스/화면] SpaceRatioService, SpaceRatioRuleService / PackagingSpaceRatioCalculatorPage.jsx, ProductSpaceRatioCheckModal.jsx
 */
@Tag(name = "02-포장공간비율 계산기", description = "환경부 과대포장 기준 포장공간비율 계산, 검증 로그 저장 및 기준 규칙 관리 API")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SpaceRatioController {

    private final SpaceRatioService spaceRatioService;
    private final SpaceRatioRuleService spaceRatioRuleService;

    /**
     * 특정 상품 기준 6개국 포장공간비율 자동 검증 실행 API
     */
    @Operation(summary = "포장공간비율 계산기 등록/처리 (checkProductSpaceRatio)", description = "포장공간비율 계산기 POST 엔드포인트(/products/{productId}/space-ratio-check) - 권한: (hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
    @PostMapping("/products/{productId}/space-ratio-check")
    @PreAuthorize("(hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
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
    @Operation(summary = "포장공간비율 계산기 등록/처리 (calculateSpaceRatio)", description = "포장공간비율 계산기 POST 엔드포인트(/space-ratio/calculator) - 권한: (hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
    @PostMapping("/space-ratio/calculator")
    @PreAuthorize("(hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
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
    @Operation(summary = "포장공간비율 계산기 목록/상세 조회 (getLogs)", description = "포장공간비율 계산기 GET 엔드포인트(/space-ratio/logs) - 권한: hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'quality') or hasAuthority('MENU_PACKAGING_VIEW'), 제조사 제외")
    @GetMapping("/space-ratio/logs")
    @PreAuthorize("!@perm.isManufacturer() and (hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'quality') or hasAuthority('MENU_PACKAGING_VIEW'))")
    public ResponseEntity<Page<SpaceRatioCheckLog>> getLogs(
            @PageableDefault(size = 20, sort = "checkedAt") Pageable pageable) {
        Page<SpaceRatioCheckLog> logs = spaceRatioService.getCheckLogs(com.example.ims.util.PageableUtils.clamp(pageable));
        return ResponseEntity.ok(logs);
    }

    /**
     * 국가별 포장공간비율 법규 기준 목록 조회 API (DB 동적 관리)
     */
    @Operation(summary = "포장공간비율 계산기 목록/상세 조회 (getSpaceRatioRules)", description = "포장공간비율 계산기 GET 엔드포인트(/space-ratio/rules) - 권한: (hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
    @GetMapping("/space-ratio/rules")
    @PreAuthorize("(hasRole('ADMIN') or @perm.canAny('VIEW', 'spaceRatioCalculator', 'outboxCalculator', 'packagingTemplates') or hasAuthority('MENU_PACKAGING_VIEW')) and !@perm.isManufacturer()")
    public ResponseEntity<List<PackagingSpaceRule>> getSpaceRatioRules() {
        return ResponseEntity.ok(spaceRatioRuleService.getAllRules());
    }

    /**
     * 국가별 포장공간비율 법규 기준 개정/수정 API (AuditLog 자동 기록)
     */
    @Operation(summary = "포장공간비율 계산기 수정/상태 전이 (updateSpaceRatioRule)", description = "포장공간비율 계산기 PUT 엔드포인트(/space-ratio/rules/{id}) - 권한: hasRole('ADMIN') or @perm.canAny('EDIT', 'spaceRatioCalculator', 'quality') or hasAuthority('MENU_PACKAGING_EDIT') or hasAuthority('MENU_QUALITY_EDIT'), 제조사 제외")
    @PutMapping("/space-ratio/rules/{id}")
    @PreAuthorize("!@perm.isManufacturer() and (hasRole('ADMIN') or @perm.canAny('EDIT', 'spaceRatioCalculator', 'quality') or hasAuthority('MENU_PACKAGING_EDIT') or hasAuthority('MENU_QUALITY_EDIT'))")
    public ResponseEntity<PackagingSpaceRule> updateSpaceRatioRule(
            @PathVariable Long id,
            @RequestBody PackagingSpaceRule request,
            Principal principal) {
        String username = principal != null ? principal.getName() : "Anonymous";
        return ResponseEntity.ok(spaceRatioRuleService.updateRule(id, request, username));
    }
}
