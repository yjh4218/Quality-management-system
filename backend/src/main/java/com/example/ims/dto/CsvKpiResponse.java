package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] CSV(컴퓨터화 시스템 밸리데이션) 대시보드 KPI 요약 응답 DTO
 * [사용 위치] CsvValidationController 및 CSV 밸리데이션 상단 KPI 카드
 * [주의사항] passRate 및 goLiveReadinessRate는 백분율(%) 수치
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvKpiResponse {
    /** 전체 CSV 프로젝트 수 */
    private long totalProjects;
    /** 전체 테스트 프로토콜(IQ/OQ/PQ) 수 */
    private long totalProtocols;
    /** 합격(PASS) 처리된 프로토콜 수 */
    private long passedProtocols;
    /** 테스트 합격률 (%) */
    private double passRate;
    /** 미해결 결함 건수 */
    private long openDefects;
    /** 위험 수용된 결함 건수 */
    private long acceptedRisks;
    /** Go-Live 승인 진행 상태 요약 */
    private String goLiveStatus;
    /** Go-Live 준비도 (%) */
    private double goLiveReadinessRate;
}
