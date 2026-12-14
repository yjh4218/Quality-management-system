package com.example.ims.dto;

import com.example.ims.entity.NcrOccurrenceStage;
import com.example.ims.entity.NcrSeverity;
import com.example.ims.entity.QuarantineStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * [기능 정의] NCR(부적합품 보고서) 신규 등록 요청 DTO
 * [사용 위치] NonConformanceController (/api/eqms/ncr) 및 NCR 등록 모달
 * [주의사항] ncrNumber 생략 시 NCR-yyyyMM-001 형식으로 자동 채번
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrCreateRequest {

    /** NCR 관리번호 (생략 시 서버 자동 채번) */
    private String ncrNumber; // 생략 시 자동 채번 (NCR-yyyyMM-001)

    /** 부적합 보고서 제목 (필수) */
    @NotBlank(message = "부적합 보고서 제목은 필수입니다.")
    private String title;

    /** 부적합 발생 단계 (입고/공정/출하/시장 등, 필수) */
    @NotNull(message = "발생 단계는 필수입니다.")
    private NcrOccurrenceStage stage;

    /** 부적합 심각도 등급 (필수) */
    @NotNull(message = "심각도 등급은 필수입니다.")
    private NcrSeverity severity;

    /** 연계 원본 모듈 유형 (WMS_INBOUND, PRODUCTION_BATCH 등) */
    private String sourceType; // WMS_INBOUND, PRODUCTION_BATCH, etc.
    /** 연계 원본 레코드 ID */
    private Long sourceRecordId;

    /** 품목 코드 (필수) */
    @NotBlank(message = "품목코드는 필수입니다.")
    private String itemCode;

    /** 품목명 (필수) */
    @NotBlank(message = "품목명은 필수입니다.")
    private String productName;

    /** 제조번호(LOT 번호) */
    private String lotNumber;

    /** 부적합 발생 수량 */
    private BigDecimal affectedQuantity;

    /** 수량 단위 (EA, kg, g 등) */
    private String unit;

    /** 공급업체/제조사명 */
    private String supplierName;

    /** 발생 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "발생일자는 필수입니다.")
    private LocalDate occurredDate;

    /** 발견자 성명 */
    private String discoveredBy;

    /** 불량 유형 */
    private String defectType;

    /** 부적합 상세 설명 (필수) */
    @NotBlank(message = "부적합 상세 설명은 필수입니다.")
    private String defectDescription;

    /** 즉각적 임시 조치 내용 */
    private String immediateAction;

    /** 초기 격리 상태 */
    private QuarantineStatus quarantineStatus;

    /** 격리 보관 위치 */
    private String quarantineLocation;

    /** CAPA 연계 필요 여부 */
    private Boolean capaRequired;
    /** CAPA 연계/미연계 근거 */
    private String capaRationale;
}
