package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] CSV(컴퓨터화 시스템) 운영 이관(Go-Live) 승인 헌장 등록/서명 요청 DTO
 * [사용 위치] CsvValidationController 및 CSV Go-Live 승인 화면
 * [주의사항] 시스템 관리자, 품질관리 책임자, 최고경영자(승인권자) 3자 서명 정보 포함
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvGoLiveRequest {
    /** 소속 CSV 프로젝트 ID (필수) */
    @NotNull(message = "소속 CSV 프로젝트 ID는 필수입니다.")
    private Long projectId;

    /** 운영 릴리즈 버전 (필수) */
    @NotBlank(message = "릴리즈 버전은 필수입니다.")
    private String releaseVersion;

    /** 승인 헌장 명칭 (필수) */
    @NotBlank(message = "승인 헌장 명칭은 필수입니다.")
    private String approvalTitle;

    /** 시스템 관리자(System Owner) 성명 (필수) */
    @NotBlank(message = "시스템 관리자 성명은 필수입니다.")
    private String systemOwnerName;
    /** 시스템 관리자 서명 일시 */
    private LocalDateTime systemOwnerSignedAt;
    /** 시스템 관리자 전자서명 번호 */
    private String systemOwnerSignatureNumber;

    /** 품질관리 책임자(QA Lead) 성명 (필수) */
    @NotBlank(message = "품질관리 책임자 성명은 필수입니다.")
    private String qaLeadName;
    /** 품질관리 책임자 서명 일시 */
    private LocalDateTime qaLeadSignedAt;
    /** 품질관리 책임자 전자서명 번호 */
    private String qaLeadSignatureNumber;

    /** 최고경영자/승인권자(Executive) 성명 (필수) */
    @NotBlank(message = "최고경영자/승인권자 성명은 필수입니다.")
    private String executiveName;
    /** 최고경영자 서명 일시 */
    private LocalDateTime executiveSignedAt;
    /** 최고경영자 전자서명 번호 */
    private String executiveSignatureNumber;

    /** 최종 승인 상태 */
    private String finalApprovalStatus;
    /** 운영 이관(Go-Live) 일자 (YYYY-MM-DD) */
    private LocalDate goLiveDate;
    /** 장애 시 비상 복구(롤백) 계획 */
    private String contingencyPlan;
    /** 승인권자 특이사항 및 조건부 메모 */
    private String authorizedNotes;
}
