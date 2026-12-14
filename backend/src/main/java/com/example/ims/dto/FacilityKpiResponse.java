package com.example.ims.dto;

import lombok.*;

import java.math.BigDecimal;

/**
 * [기능 정의] 설비·계측기·환경모니터링 관리 화면 상단 KPI 요약 응답 DTO
 * [사용 위치] FacilityController 및 설비·환경모니터링 대시보드 카드
 * [주의사항] operationalRate는 가동률(%) 수치, totalCalibrationAttention은 교정 지연+임박 합계
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FacilityKpiResponse {

    /** 전체 등록 설비/계측기 수 */
    private Long totalEquipment;
    /** 정상 가동 중인 설비 수 */
    private Long operationalEquipment;
    /** 설비 가동률 (%) */
    private BigDecimal operationalRate;
    /** 검교정 기한 초과 건수 */
    private Long overdueCalibrations;
    /** 검교정 30일 이내 도래 건수 */
    private Long dueSoonCalibrations;
    /** 교정 주의 필요 총 건수 (기한 초과 + 임박) */
    private Long totalCalibrationAttention; // overdue + dueSoon
    /** PM 30일 이내 도래 건수 */
    private Long dueSoonPm;
    /** 검교정 부적합(FAIL) 건수 */
    private Long failedCalibrations;
    /** 최근 환경모니터링 기준 이탈(OOS) 건수 */
    private Long recentEnvironmentalOos;
}
