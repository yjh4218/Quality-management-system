package com.example.ims.dto;

import com.example.ims.entity.CapaCategory;
import com.example.ims.entity.CapaRiskLevel;
import com.example.ims.entity.CapaSourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] CAPA(시정 및 예방조치) 신규 발의 요청 DTO
 * [사용 위치] CapaController (POST /api/eqms/capa) 및 CAPA 신규 등록 모달
 * [주의사항] NCR/클레임/내부심사 등 연계 시 sourceType과 sourceId/sourceNumber를 함께 전달
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaCreateRequest {

    /** CAPA 제목 (필수) */
    @NotBlank(message = "CAPA 제목은 필수입니다.")
    private String title;

    /** 발의 출처 유형 (NCR, COMPLAINT, AUDIT 등, 필수) */
    @NotNull(message = "발의 소스 유형은 필수입니다.")
    private CapaSourceType sourceType;

    /** 연계 원본 레코드 ID */
    private Long sourceId;
    /** 연계 원본 관리번호 */
    private String sourceNumber;
    /** 연계 원본 요약 설명 */
    private String sourceDescription;

    /** CAPA 분류 범주 (필수) */
    @NotNull(message = "CAPA 분류 범주는 필수입니다.")
    private CapaCategory category;

    /** 위험도 등급 (필수) */
    @NotNull(message = "위험도 등급은 필수입니다.")
    private CapaRiskLevel riskLevel;

    /** 문제 현상 상세 설명 (필수) */
    @NotBlank(message = "문제 현상 설명은 필수입니다.")
    private String problemDescription;

    // 임시 봉쇄조치 (Containment)
    /** 임시 봉쇄조치 내용 */
    private String containmentAction;
    /** 임시 봉쇄조치 실행일 (YYYY-MM-DD) */
    private LocalDate containmentDate;
    /** 임시 봉쇄조치 담당자 */
    private String containmentResponsible;

    // 품목 및 LOT (선택)
    /** 대상 품목 코드 */
    private String itemCode;
    /** 대상 품목명 */
    private String productName;
    /** 대상 LOT 번호 */
    private String lotNumber;
    /** LOT 미상 여부 */
    private Boolean isLotUnknown;

    // 담당자 및 목표일자
    /** CAPA 주 담당자 성명 (필수) */
    @NotBlank(message = "CAPA 담당자는 필수입니다.")
    private String assignedTo;

    /** 완료 목표일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "완료 목표일자는 필수입니다.")
    private LocalDate targetCompletionDate;

    // 효과성 검증 계획
    /** 효과성 검증 기준 */
    private String effectivenessCriteria;
    /** 효과성 검증 목표일 (YYYY-MM-DD) */
    private LocalDate effectivenessTargetDate;
}
