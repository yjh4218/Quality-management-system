package com.example.ims.controller;

import com.example.ims.dto.InspectionGradeCriteriaDto;
import com.example.ims.service.QualityReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 입고 품질검사 등급 자동 전환 알고리즘의 기준 파라미터를 동적으로 조회·변경합니다.
 * [주요 역할] 검사등급 전환 기준 조회/수정 및 재계산 트리거
 * [접근 권한/격리 정책] 조회 및 수정 권한(@PreAuthorize)에 따라 품질 관리자/시스템 관리자만 변경 허용
 * [연관 서비스/화면] QualityReportService / InspectionGradeCriteriaModal.jsx, QualityManagementPage.jsx
 */
@Tag(name = "03-입고검사 난이도 기준 설정", description = "보통/엄격/완화 검사 자동 전환 임계치(룩백 일수·부적합/연속합격 횟수) 설정 API")
@RestController
@RequestMapping("/api/quality-reports")
@RequiredArgsConstructor
public class InspectionGradeCriteriaController {

    private final QualityReportService qualityReportService;

    /**
     * 입고검사 난이도 기준 설정 목록/상세 조회 (getCriteria)
     * - 주요 처리 흐름: 입고검사 난이도 기준 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고검사 난이도 기준 설정 목록/상세 조회 (getCriteria)", description = "입고검사 난이도 기준 설정 GET 엔드포인트(/inspection-grade-criteria) - 권한: isAuthenticated()")
    @GetMapping("/inspection-grade-criteria")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<InspectionGradeCriteriaDto> getCriteria() {
        return ResponseEntity.ok(qualityReportService.getInspectionGradeCriteria());
    }

    /**
     * 입고검사 난이도 기준 설정 수정/상태 전이 (updateCriteria)
     * - 주요 처리 흐름: 입고검사 난이도 기준 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES') or hasAuthority('MENU_QUALITY_EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "입고검사 난이도 기준 설정 수정/상태 전이 (updateCriteria)", description = "입고검사 난이도 기준 설정 PUT 엔드포인트(/inspection-grade-criteria) - 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES') or hasAuthority('MENU_QUALITY_EDIT'), 제조사 제외")
    @PutMapping("/inspection-grade-criteria")
    @PreAuthorize("!@perm.isManufacturer() and (hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'QA', 'QC', 'RESPONSIBLE_SALES') or hasAuthority('MENU_QUALITY_EDIT'))")
    public ResponseEntity<?> updateCriteria(
            @Valid @RequestBody InspectionGradeCriteriaDto dto,
            @AuthenticationPrincipal UserDetails userDetails) {
        try {
            String username = userDetails != null ? userDetails.getUsername() : "SYSTEM";
            return ResponseEntity.ok(qualityReportService.updateInspectionGradeCriteria(dto, username));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
