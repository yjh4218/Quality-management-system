package com.example.ims.dto;

import com.example.ims.entity.NcrOccurrenceStage;
import com.example.ims.entity.NcrSeverity;
import com.example.ims.entity.NcrStatus;
import com.example.ims.entity.QuarantineStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * [기능 정의] NCR(부적합품 보고서) 기본 정보 부분 수정 요청 DTO
 * [사용 위치] NonConformanceController (PUT /api/eqms/ncr/{id}) 및 NCR 수정 모달
 * [주의사항] 전달된 non-null 필드 위주로 부분/전체 업데이트에 활용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrUpdateRequest {

    /** 부적합 보고서 제목 */
    private String title;
    /** 발생 단계 */
    private NcrOccurrenceStage stage;
    /** 심각도 등급 */
    private NcrSeverity severity;
    /** 진행 상태 */
    private NcrStatus status;
    /** 품목 코드 */
    private String itemCode;
    /** 품목명 */
    private String productName;
    /** LOT 번호 */
    private String lotNumber;
    /** 부적합 발생 수량 */
    private BigDecimal affectedQuantity;
    /** 수량 단위 */
    private String unit;
    /** 공급업체명 */
    private String supplierName;
    /** 발생 일자 (YYYY-MM-DD) */
    private LocalDate occurredDate;
    /** 발견자 성명 */
    private String discoveredBy;
    /** 불량 유형 */
    private String defectType;
    /** 부적합 상세 설명 */
    private String defectDescription;
    /** 즉각 임시 조치 */
    private String immediateAction;
    /** 격리 상태 */
    private QuarantineStatus quarantineStatus;
    /** 격리 보관 위치 */
    private String quarantineLocation;
    /** 근본 원인 분석 */
    private String rootCauseAnalysis;
    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** CAPA 연계 판단 근거 */
    private String capaRationale;
}
