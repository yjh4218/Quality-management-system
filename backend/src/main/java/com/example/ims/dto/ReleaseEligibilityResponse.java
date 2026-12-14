package com.example.ims.dto;

import lombok.*;

import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] LOT 출하/출고 적격성(미종결 NCR 및 입고검사 합격 여부) 검증 결과 응답 DTO
 * [사용 위치] NonConformanceController 및 입고/출하 적격성 게이트 검증 API
 * [주의사항] eligible=false인 경우 blockingNcrs 목록에 출하 차단 사유 NCR이 포함됨
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReleaseEligibilityResponse {

    /** 출하 가능(적격) 여부 */
    private boolean eligible;
    /** 검증 대상 LOT 번호 */
    private String lotNumber;
    /** 품목 코드 */
    private String itemCode;
    /** 연계 입고(WMS) ID */
    private Long inboundId;
    /** 입고 품질검사 결과 */
    private String inspectionResult;
    /** 출하 판정 상태 (RELEASE_PERMITTED, RELEASE_BLOCKED_NCR, RELEASE_BLOCKED_INSPECTION, RELEASE_CONDITIONAL_CONCESSION) */
    private String releaseStatus; // RELEASE_PERMITTED, RELEASE_BLOCKED_NCR, RELEASE_BLOCKED_INSPECTION, RELEASE_CONDITIONAL_CONCESSION
    /** 출하를 차단 중인 미종결 NCR 건수 */
    private int blockingNcrCount;
    /** 출하 차단 원인 NCR 목록 */
    @Builder.Default
    private List<NonConformanceReportResponse> blockingNcrs = new ArrayList<>();
    /** 사용자 안내 메시지 */
    private String message;
}
