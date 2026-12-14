package com.example.ims.dto;

import lombok.*;

import java.util.Map;

/**
 * [기능 정의] 공급업체 및 위탁제조 관리 화면 6대 핵심 KPI 통계 응답 DTO
 * [사용 위치] SupplierManagementController (/api/eqms/suppliers/kpi) 및 공급업체 대시보드
 * [주의사항] qaaComplianceRate는 백분율(%), averageEvaluationScore는 100점 만점 기준
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupplierKpiResponse {

    // 1. 전체 등록 공급업체 수
    /** 전체 등록 공급업체 수 */
    private long totalSuppliers;

    // 2. 공식 승인 공급업체 수 (APPROVED)
    /** 공식 승인 공급업체 수 (APPROVED) */
    private long approvedSuppliers;

    // 3. 조건부 승인 공급업체 수 (CONDITIONALLY_APPROVED)
    /** 조건부 승인 공급업체 수 (CONDITIONALLY_APPROVED) */
    private long conditionalSuppliers;

    // 4. QAA 협약 준수/체결률 (%)
    /** QAA 품질협약 체결/준수율 (%) */
    private double qaaComplianceRate;

    // 5. 30일 내 만료 임박 QAA 건수
    /** 30일 이내 만료 임박 QAA 건수 */
    private long qaaExpiringSoonCount;

    // 6. 평균 공급업체 종합평가 점수 (0~100)
    /** 평균 공급업체 종합평가 점수 (0~100점) */
    private double averageEvaluationScore;

    // 분포 통계
    /** 승인 상태별 분포 맵 */
    private Map<String, Long> statusDistribution;
    /** 평가 등급별 분포 맵 */
    private Map<String, Long> gradeDistribution;
    /** 공급업체 유형별 분포 맵 */
    private Map<String, Long> typeDistribution;
    /** QAA 협약 상태별 분포 맵 */
    private Map<String, Long> agreementStatusDistribution;
}
