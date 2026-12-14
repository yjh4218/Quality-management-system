package com.example.ims.dto;

import com.example.ims.entity.AdverseEventCategory;
import com.example.ims.entity.ProductRegulatoryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 고객 불만 안전성·이상사례 평가서 신규 등록 요청 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 등록 모달
 * [주의사항] lotNumber가 없는 고객 불만은 null/빈값을 허용하며 isLotUnknown=true로 구분
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintSafetyCreateRequest {

    /** 연계 클레임 ID (선택) */
    private Long claimId;
    /** 연계 클레임 번호 (선택) */
    private String claimNumber;

    /** 평가 보고서 제목 (필수) */
    @NotBlank(message = "평가 보고서 제목은 필수입니다.")
    private String title;

    /** 제품 규제 유형 (화장품/의료기기/일반, 필수) */
    @NotNull(message = "제품 규제 유형은 필수입니다.")
    private ProductRegulatoryType productType;

    /** 품목 코드 (필수) */
    @NotBlank(message = "품목코드는 필수입니다.")
    private String itemCode;

    /** 제품명 (필수) */
    @NotBlank(message = "제품명은 필수입니다.")
    private String productName;

    /** 제조번호(LOT 번호) - 미상 시 null 허용, isLotUnknown과 함께 사용 */
    // D-9 해소: lotNumber는 null 또는 빈값 허용, isLotUnknown 플래그 지원
    private String lotNumber;
    /** LOT 번호 미상 여부 */
    private Boolean isLotUnknown;

    /** 제조사명 */
    private String manufacturer;

    /** 불만 접수 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "접수일자는 필수입니다.")
    private LocalDate receiptDate;

    /** 안전성 평가자 성명 (필수) */
    @NotBlank(message = "평가자 성명은 필수입니다.")
    private String evaluatorName;

    /** 안전성 평가 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "평가일자는 필수입니다.")
    private LocalDate evaluationDate;

    // 고객/환자 정보
    /** 고객/환자명 (개인정보 마스킹/관리 주의) */
    private String customerName;
    /** 고객/환자 연락처 */
    private String customerContact;
    /** 환자 연령 */
    private Integer patientAge;
    /** 환자 성별 */
    private String patientGender;

    // 이상사례 정보
    /** 이상사례 범주 (필수) */
    @NotNull(message = "이상사례 범주는 필수입니다.")
    private AdverseEventCategory adverseEventCategory;

    /** 증상 상세 설명 (필수) */
    @NotBlank(message = "증상 설명은 필수입니다.")
    private String symptomDescription;

    /** 제품 사용 후 증상 발현까지 소요 일수 */
    private Integer onsetDays;
    /** 의료적 처치 시행 여부 */
    private Boolean medicalTreatmentGiven;
    /** 처치 상세 내역 */
    private String treatmentDetails;

    /** 중대한 유해사례 여부 */
    private Boolean isSerious;
    /** 중대성 판정 사유 */
    private String seriousReason;

    /** 원인조사 필요 여부 */
    private Boolean investigationRequired;
    /** 원인조사 미실시 사유 */
    private String noInvestigationReason;
}
