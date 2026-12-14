package com.example.ims.dto;

import com.example.ims.entity.ControlledDocType;
import com.example.ims.entity.ProductFamily;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 표준문서(DMS) 신규 등록 및 수정 요청 DTO
 * [사용 위치] ControlledDocumentController (/api/eqms/documents) 및 문서관리 등록 모달
 * [주의사항] docNo(최대 50자), title(최대 255자), docType은 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ControlledDocumentRequest {

    /** 문서 번호 (최대 50자, 필수) */
    @NotBlank(message = "문서 번호는 필수 입력값입니다.")
    @Size(max = 50, message = "문서 번호는 최대 50자까지 입력 가능합니다.")
    private String docNo;

    /** 문서 제목 (최대 255자, 필수) */
    @NotBlank(message = "문서 제목은 필수 입력값입니다.")
    @Size(max = 255, message = "문서 제목은 최대 255자까지 입력 가능합니다.")
    private String title;

    /** 문서 유형 (SOP, WI, FORM 등, 필수) */
    @NotNull(message = "문서 유형을 선택해 주세요.")
    private ControlledDocType docType;

    /** 적용 제품군 (기본값: COMMON) */
    @Builder.Default
    private ProductFamily targetFamily = ProductFamily.COMMON;

    /** 개정 번호 (기본값: "Rev. 0") */
    @Builder.Default
    private String revisionNo = "Rev. 0";

    /** 제정/개정 사유 */
    private String changeRationale;

    /** 시행 일자 (YYYY-MM-DD) */
    private LocalDate effectiveDate;

    /** 만료/차기검토 일자 (YYYY-MM-DD) */
    private LocalDate expirationDate;

    /** 주관 부서명 */
    private String department;

    /** 작성자 성명 */
    private String authorName;

    /** 검토자 성명 */
    private String reviewerName;

    /** 승인자 성명 */
    private String approverName;

    /** 문서 본문 내용 */
    private String content;

    /** 첨부 문서 파일 URL */
    private String attachmentUrl;

    /** 첨부 파일 원본명 */
    private String attachmentFileName;

    /** 첨부 파일 크기 (bytes) */
    private Long attachmentFileSize;
}
