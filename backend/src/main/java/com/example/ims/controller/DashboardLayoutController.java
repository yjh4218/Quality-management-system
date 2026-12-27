package com.example.ims.controller;

import com.example.ims.entity.DashboardLayout;
import com.example.ims.repository.DashboardLayoutRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 사용자별 대시보드 위젯 배치 순서 및 표시 여부를 저장·조회합니다.
 * [주요 역할] 레이아웃 조회, 저장, 초기화 기능 제공
 * [접근 권한/격리 정책] 인증 사용자 개인 설정 및 관리자 기본 레이아웃 관리
 * [연관 서비스/화면] DashboardLayoutRepository / DashboardManagementPage.jsx, DashboardPage.jsx
 */
@Tag(name = "05-대시보드 레이아웃 설정", description = "대시보드 카드·차트 개인화 및 공통 레이아웃 저장 API")
@RestController
@RequestMapping("/api/dashboard-layouts")
@RequiredArgsConstructor
public class DashboardLayoutController {

    private final DashboardLayoutRepository dashboardLayoutRepository;

    /**
     * 대시보드 레이아웃 설정 목록/상세 조회 (getAllLayouts)
     * - 주요 처리 흐름: 대시보드 레이아웃 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: isAuthenticated()
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "대시보드 레이아웃 설정 목록/상세 조회 (getAllLayouts)", description = "대시보드 레이아웃 설정 GET 엔드포인트(/) - 권한: isAuthenticated()")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<DashboardLayout> getAllLayouts() {
        return dashboardLayoutRepository.findAll();
    }

    /**
     * 대시보드 레이아웃 설정 신규 등록/제출 (createLayout)
     * - 주요 처리 흐름: 대시보드 레이아웃 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('dashboardMgmt', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "대시보드 레이아웃 설정 신규 등록/제출 (createLayout)", description = "대시보드 레이아웃 설정 POST 엔드포인트(/) - 권한: @perm.can('dashboardMgmt', 'EDIT')")
    @PostMapping
    @PreAuthorize("@perm.can('dashboardMgmt', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<DashboardLayout> createLayout(@RequestBody DashboardLayout layout) {
        layout.setId(null);
        return ResponseEntity.ok(dashboardLayoutRepository.save(layout));
    }

    /**
     * 대시보드 레이아웃 설정 수정/상태 전이 (updateLayout)
     * - 주요 처리 흐름: 대시보드 레이아웃 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('dashboardMgmt', 'EDIT')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "대시보드 레이아웃 설정 수정/상태 전이 (updateLayout)", description = "대시보드 레이아웃 설정 PUT 엔드포인트(/{id}) - 권한: @perm.can('dashboardMgmt', 'EDIT')")
    @PutMapping("/{id}")
    @PreAuthorize("@perm.can('dashboardMgmt', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<DashboardLayout> updateLayout(@PathVariable Long id, @RequestBody DashboardLayout details) {
        DashboardLayout layout = dashboardLayoutRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Layout not found"));
        
        layout.setName(details.getName());
        layout.setWidgetConfig(details.getWidgetConfig());
        return ResponseEntity.ok(dashboardLayoutRepository.save(layout));
    }

    /**
     * 대시보드 레이아웃 설정 삭제/복구 (deleteLayout)
     * - 주요 처리 흐름: 대시보드 레이아웃 설정 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: @perm.can('dashboardMgmt', 'DELETE')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "대시보드 레이아웃 설정 삭제/복구 (deleteLayout)", description = "대시보드 레이아웃 설정 DELETE 엔드포인트(/{id}) - 권한: @perm.can('dashboardMgmt', 'DELETE')")
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.can('dashboardMgmt', 'DELETE') and !@perm.isManufacturer()")
    public ResponseEntity<Void> deleteLayout(@PathVariable Long id) {
        dashboardLayoutRepository.deleteById(id);
        return ResponseEntity.ok().build();
    }
}
