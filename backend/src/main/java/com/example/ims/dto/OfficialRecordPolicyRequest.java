package com.example.ims.dto;

import com.example.ims.entity.OfficialOriginalType;
import com.example.ims.entity.RecordCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 공식 품질기록물(DHR/DMR/QMS 기록) 보존연한 및 원본 관리 정책 등록·수정 요청 DTO
 * [사용 위치] OfficialRecordController (/api/eqms/official-records) 및 공식기록물 정책 모달
 * [주의사항] retentionPeriodYears는 연(Year) 단위 정수 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OfficialRecordPolicyRequest {

    /** 정책 고유 코드 (필수) */
    @NotBlank(message = "정책 코드는 필수입니다.")
    private String policyCode;

    /** 정책 명칭 (필수) */
    @NotBlank(message = "정책 명칭은 필수입니다.")
    private String policyTitle;

    /** 품질기록물 분류 카테고리 (필수) */
    @NotNull(message = "기록 카테고리는 필수입니다.")
    private RecordCategory recordCategory;

    /** 공식 원본 형태 (전자문서/종이원본/하이브리드 등, 필수) */
    @NotNull(message = "공식 원본 유형은 필수입니다.")
    private OfficialOriginalType officialOriginalType;

    /** 저장 파일 형식 (PDF/A, DB_RECORD 등) */
    private String storageFormat;

    /** 법정/사내 보존 연한 (년 단위, 필수) */
    @NotNull(message = "보존 연한은 필수입니다.")
    private Integer retentionPeriodYears;

    /** 보존 기산일 기준 설명 */
    private String retentionPeriodCriteria;
    /** 법적/규제 근거 조항 */
    private String legalBasis;
    /** 보존 만료 후 폐기 절차 */
    private String disposalProcedure;
    /** 하이브리드(출력 서명 종이본) 보관 필수 여부 */
    private Boolean isHybridSignedPaperRequired;
    /** 정책 사용 활성 여부 */
    private Boolean isActive;
    /** 정책 시행 일자 (YYYY-MM-DD) */
    private LocalDate effectiveDate;
    /** 정책 승인자 성명 */
    private String approvedBy;
}
