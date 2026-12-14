package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] 고객 불만·안전성 평가 화면 상단 KPI 요약 응답 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 대시보드
 * [주의사항] 데이터가 없을 경우 empty() 정적 팩토리 메서드로 0 초기화된 객체 반환
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintSafetyKpiResponse {

    /** 전체 불만/이상사례 접수 건수 */
    private Long totalEvaluations;       // 전체 불만/이상사례 접수 건수
    /** 중대한 유해사례(Serious AE) 건수 */
    private Long seriousCases;          // 중대한 유해사례 (Serious AE)
    /** 규제기관 보고 대상/완료 건수 */
    private Long reportableCases;       // 규제기관 보고 대상/완료 건수
    /** 인과관계 및 조사 진행 중 건수 */
    private Long underReviewCases;      // 인과관계 및 조사 진행 중 건수
    /** LOT 미상 접수 건수 */
    private Long unknownLotCases;       // LOT 미상 접수 건수 (D-9 실증)
    /** CAPA 연계 필요/개시 건수 */
    private Long capaRequiredCases;     // CAPA 연계 필요/개시 건수

    /**
     * 모든 KPI 수치가 0으로 초기화된 빈 응답 객체를 생성합니다.
     * @return 0 초기화된 ComplaintSafetyKpiResponse
     */
    public static ComplaintSafetyKpiResponse empty() {
        // 모든 KPI 카운트를 0L로 초기화하여 반환
        return ComplaintSafetyKpiResponse.builder()
                .totalEvaluations(0L)
                .seriousCases(0L)
                .reportableCases(0L)
                .underReviewCases(0L)
                .unknownLotCases(0L)
                .capaRequiredCases(0L)
                .build();
    }
}
