package com.example.ims.dto;

import com.example.ims.entity.OfficialOriginalType;
import com.example.ims.entity.RecordCategory;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 공식 품질기록물 보존·관리 정책 조회 응답 DTO
 * [사용 위치] OfficialRecordController (/api/eqms/official-records) 및 공식기록물 정책 그리드
 * [주의사항] recordCategoryDescription 및 officialOriginalTypeDescription은 Enum 한글 설명
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OfficialRecordPolicyResponse {

    /** 정책 레코드 ID */
    private Long id;
    /** 정책 코드 */
    private String policyCode;
    /** 정책 명칭 */
    private String policyTitle;
    /** 기록 카테고리 열거형 */
    private RecordCategory recordCategory;
    /** 기록 카테고리 한글 설명 */
    private String recordCategoryDescription;
    /** 공식 원본 유형 열거형 */
    private OfficialOriginalType officialOriginalType;
    /** 공식 원본 유형 한글 설명 */
    private String officialOriginalTypeDescription;
    /** 저장 파일 형식 */
    private String storageFormat;
    /** 보존 연한 (년) */
    private Integer retentionPeriodYears;
    /** 보존 기산일 기준 */
    private String retentionPeriodCriteria;
    /** 법적/규제 근거 */
    private String legalBasis;
    /** 폐기 절차 */
    private String disposalProcedure;
    /** 하이브리드 서명 종이본 필수 여부 */
    private Boolean isHybridSignedPaperRequired;
    /** 활성 여부 */
    private Boolean isActive;
    /** 시행 일자 (YYYY-MM-DD) */
    private LocalDate effectiveDate;
    /** 승인자 성명 */
    private String approvedBy;
    private String lastEditedBy;
    private Long version;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
