package com.example.ims.dto;

import com.example.ims.entity.EffectivenessEvaluation;
import com.example.ims.entity.EvaluationMethod;
import com.example.ims.entity.TrainingCompletionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

/**
 * [기능 정의] 임직원 교육 이수 기록 등록 및 효과성 평가 갱신 요청 DTO
 * [사용 위치] TrainingController (/api/eqms/training/records) 및 교육이수 등록 모달
 * [주의사항] courseId, username, traineeName, trainingDate는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrainingRecordRequest {

    /** 교육이수 관리번호 (미입력 시 자동 채번) */
    private String recordNo;

    /** 교육과정 ID (필수) */
    @NotNull(message = "교육과정 ID는 필수입니다.")
    private Long courseId;

    /** 대상자 사용자 ID */
    private Long userId;

    /** 교육 대상자 로그인 아이디 (필수) */
    @NotBlank(message = "교육 대상자 아이디는 필수입니다.")
    private String username;

    /** 교육 대상자 성명 (필수) */
    @NotBlank(message = "교육 대상자 성명은 필수입니다.")
    private String traineeName;

    /** 소속 부서 */
    private String department;

    /** 직위/직책 */
    private String position;

    /** 교육 이수 일자 (YYYY-MM-DD, 필수) */
    @NotNull(message = "교육 이수 일자는 필수입니다.")
    private LocalDate trainingDate;

    /** 수료 유효 만료일 (YYYY-MM-DD) */
    private LocalDate expiryDate;

    /** 교육 이수 상태 */
    private TrainingCompletionStatus completionStatus;

    /** 평가 점수 */
    private Integer score;

    /** 합격(수료) 여부 */
    private Boolean isPassed;

    /** 평가 방법 */
    private EvaluationMethod evaluationMethod;

    /** 효과성 평가 판정 */
    private EffectivenessEvaluation effectivenessEvaluation;

    /** 효과성 평가자 성명 */
    private String effectivenessEvaluator;

    /** 효과성 평가 일자 (YYYY-MM-DD) */
    private LocalDate effectivenessDate;

    /** 효과성 평가 의견 */
    private String effectivenessNotes;

    /** 수료증 파일 URL */
    private String certificateUrl;

    /** 수료증 원본 파일명 */
    private String certificateFileName;

    /** 수료증 파일 크기 (bytes) */
    private Long certificateFileSize;

    /** 비고 */
    private String remarks;
}
