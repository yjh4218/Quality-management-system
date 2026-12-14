package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 메인 대시보드 업무 위젯별 요약 목록 통합 응답 DTO
 * [사용 위치] DashboardController (/api/dashboard) 및 메인 대시보드 화면
 * [주의사항] 각 위젯은 경량화된 DashboardItemDTO 리스트로 구성되며 widgetConfig로 배치 순서 제어
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DashboardDTO {
    /** 신규 등록 품목 목록 */
    private List<DashboardItemDTO> newProducts; // 신규 등록 품목
    /** 승인 대기 사용자 목록 */
    private List<DashboardItemDTO> pendingUsers; // 사용자 승인 요청
    /** 최근 시스템 변경 이력 목록 */
    private List<DashboardItemDTO> auditLogs; // 시스템 변경 이력
    /** 입고 품질 관리 목록 */
    private List<DashboardItemDTO> qualityInbounds; // 입고 품질 관리 리스트
    /** 체적 확정 필요 목록 (가안) */
    private List<DashboardItemDTO> pendingDimensions; // 체적 확정 필요 리스트 (가안)
    /** 체적 확정 완료 목록 */
    private List<DashboardItemDTO> confirmedDimensions; // 체적 확정 리스트 (확정)
    /** 최근 클레임 내역 목록 */
    private List<DashboardItemDTO> recentClaims; // 최근 클레임 내역
    /** 제조사 답변 완료 클레임 목록 */
    private List<DashboardItemDTO> completedMfrClaims; // 제조사 답변 완료 내역
    /** 생산감리 검토 필요 목록 */
    private List<DashboardItemDTO> needsAuditReview; // 생산감리 검토 필요
    /** 생산감리 진행 필요 목록 */
    private List<DashboardItemDTO> needsAuditProgress; // 생산감리 진행 필요
    /** 사용자 대시보드 위젯 배치 설정 목록 */
    private List<String> widgetConfig; // 대시보드 위젯 구성 (JSON Array)
}
