package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 표준문서(DMS) 신규 개정(Revision) 상신 요청 DTO
 * [사용 위치] ControlledDocumentController (/api/eqms/documents/{id}/revise) 및 문서 개정 모달
 * [주의사항] 규제 추적성 요건에 따라 revisionNo와 changeRationale(개정 사유) 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ControlledDocumentRevisionRequest {

    /** 신규 개정 번호 (예: Rev. 1.0, 필수) */
    @NotBlank(message = "신규 개정 번호는 필수입니다 (예: Rev. 1.0).")
    private String revisionNo;

    /** 개정 사유 및 변경점 요약 (필수) */
    @NotBlank(message = "개정 사유 및 변경점 요약은 필수 입력값입니다 (규제 추적성 요건).")
    private String changeRationale;

    /** 개정 문서 제목 */
    private String title;

    /** 작성자 성명 */
    private String authorName;

    /** 검토자 성명 */
    private String reviewerName;

    /** 승인자 성명 */
    private String approverName;

    /** 주관 부서명 */
    private String department;

    /** 개정 문서 본문 내용 */
    private String content;

    /** 첨부 문서 파일 URL */
    private String attachmentUrl;

    /** 첨부 파일 원본명 */
    private String attachmentFileName;

    /** 첨부 파일 크기 (bytes) */
    private Long attachmentFileSize;

    /** 신규 시행 일자 (YYYY-MM-DD) */
    private LocalDate effectiveDate;

    /** 신규 만료 일자 (YYYY-MM-DD) */
    private LocalDate expirationDate;
}
