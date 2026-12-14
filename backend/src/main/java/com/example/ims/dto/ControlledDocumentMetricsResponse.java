package com.example.ims.dto;

import lombok.*;

/**
 * [기능 정의] 표준문서(DMS) 상태별·제품군별 집계 메트릭스 응답 DTO
 * [사용 위치] ControlledDocumentController (/api/eqms/documents/metrics) 및 문서관리 대시보드
 * [주의사항] 각 상태별 카운트와 제품군별 카운트를 함께 제공
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ControlledDocumentMetricsResponse {
    /** 전체 문서 건수 */
    private long totalDocuments;
    /** 시행 중(EFFECTIVE) 문서 건수 */
    private long effectiveCount;
    /** 작성 중(DRAFT) 문서 건수 */
    private long draftCount;
    /** 검토 중(REVIEW) 문서 건수 */
    private long reviewCount;
    /** 승인 완료(APPROVED) 문서 건수 */
    private long approvedCount;
    /** 구버전 대체(SUPERSEDED) 문서 건수 */
    private long supersededCount;
    /** 폐기(OBSOLETE) 문서 건수 */
    private long obsoleteCount;
    /** 화장품 제품군 문서 건수 */
    private long cosmeticsCount;
    /** 의료기기 제품군 문서 건수 */
    private long medicalDeviceCount;
    /** 공통 품질경영 문서 건수 */
    private long commonCount;
}
