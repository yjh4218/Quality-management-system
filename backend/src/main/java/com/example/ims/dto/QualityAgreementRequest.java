package com.example.ims.dto;

import com.example.ims.entity.AgreementStatus;
import com.example.ims.entity.AgreementType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 협력 제조사 품질협약서(QAA) 등록 및 수정 요청 DTO
 * [사용 위치] SupplierManagementController (/api/eqms/suppliers/agreements) 및 QAA 등록 모달
 * [주의사항] agreementNumber 미입력 시 QAA-yyyyMM-xxx 자동 채번, renewalNoticeDays는 일(Day) 단위
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QualityAgreementRequest {

    /** 협약서 관리번호 (비어 있으면 서버 자동 채번 QAA-yyyyMM-xxx) */
    private String agreementNumber; // 비어있으면 자동채번 QAA-yyyyMM-xxx

    /** 대상 제조사 ID (필수) */
    @NotNull(message = "제조사 ID는 필수입니다.")
    private Long manufacturerId;

    /** 연계 공급업체 적격성 ID (선택) */
    private Long qualificationId;

    /** 협약서 제목 (필수) */
    @NotBlank(message = "협약서 제목은 필수입니다.")
    private String title;

    /** 협약 유형 (위탁제조/원부자재공급 등, 필수) */
    @NotNull(message = "협약 유형은 필수입니다.")
    private AgreementType agreementType;

    /** 협약 발효 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "발효 일자는 필수입니다.")
    private LocalDate effectiveDate;

    /** 협약 만료 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "만료 일자는 필수입니다.")
    private LocalDate expiryDate;

    /** 법정 보존 만료 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "법정 보존 만료일자는 필수입니다.")
    private LocalDate retentionExpiryDate;

    /** 자동 갱신 여부 (기본값: false) */
    @Builder.Default
    private Boolean autoRenewal = false;

    /** 만료 사전 통보 기준 일수 (기본값: 60일) */
    @Builder.Default
    private Integer renewalNoticeDays = 60;

    /** 협약 상태 (기본값: ACTIVE) */
    @Builder.Default
    private AgreementStatus agreementStatus = AgreementStatus.ACTIVE;

    /** 변경 사전 통보 의무 조항 */
    private String changeNotificationObligation;

    /** 현장 실사권 보장 여부 (기본값: true) */
    @Builder.Default
    private Boolean auditRightsConfirmed = true;

    /** 협약서 PDF 첨부 URL */
    private String agreementDocUrl;
    /** 협약서 첨부 파일명 */
    private String documentFileName;
    /** 비고 */
    private String notes;
}
