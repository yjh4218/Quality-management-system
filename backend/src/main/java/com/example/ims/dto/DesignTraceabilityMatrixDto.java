package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 의료기기 요구사항 추적성 매트릭스(RTM) 5단 연계 조회 응답 DTO
 * [사용 위치] DesignControlController (/api/eqms/design-controls/{id}/rtm) 및 RTM 매트릭스 탭
 * [주의사항] 입력(DI)-출력(DO)-검증(DV)-유효성확인(VAL)-위험요인(Hazard) 전체 연결 시 fullyTraced=true
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignTraceabilityMatrixDto {

    /** 설계입력(DI) 항목 코드 */
    private String inputItemCode;
    /** 설계입력 제목 */
    private String inputTitle;
    /** 설계입력 상세 사양 */
    private String inputSpecification;

    /** 연계 설계출력(DO) 항목 코드 */
    private String outputItemCode;
    /** 설계출력 제목 */
    private String outputTitle;

    /** 연계 설계검증(DV) 항목 코드 */
    private String verificationItemCode;
    /** 검증 방법 */
    private String verificationMethod;
    /** 검증 결과 판정 */
    private String verificationResult;

    /** 연계 유효성확인(VAL) 항목 코드 */
    private String validationItemCode;
    /** 유효성확인 결과 판정 */
    private String validationResult;

    /** 연계 위험요인(Hazard) 코드 */
    private String riskHazardCode;

    /** 전주기 추적성 완전 연결 여부 */
    private boolean fullyTraced;
}
