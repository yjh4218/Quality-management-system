package com.example.ims.dto;

import com.example.ims.entity.DesignPhase;
import com.example.ims.entity.DesignProjectStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 의료기기 설계개발 프로젝트 및 통제항목 통계 조회 응답 DTO
 * [사용 위치] DesignControlController 및 설계개발 목록/상세 화면
 * [주의사항] verificationPassRate, traceabilityRate는 백분율(%) 단위
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DesignProjectResponse {

    /** 프로젝트 ID */
    private Long id;
    /** 낙관적 락 버전 */
    private Long version;
    /** 프로젝트 코드 */
    private String projectCode;
    /** 프로젝트 명칭 */
    private String projectName;
    /** 연계 의료기기 ID */
    private Long medicalDeviceId;
    /** 대상 의료기기 명칭 */
    private String targetDeviceName;
    /** 의료기기 등급 분류 */
    private String deviceClassification;
    /** 프로젝트 책임자 */
    private String projectLeader;
    /** 주관 부서 */
    private String department;
    /** 시작일 (YYYY-MM-DD) */
    private LocalDate startDate;
    /** 목표 완료일 (YYYY-MM-DD) */
    private LocalDate targetCompletionDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate actualCompletionDate;
    /** 현재 설계 단계 열거형 */
    private DesignPhase currentPhase;
    /** 현재 설계 단계 한글 라벨 */
    private String currentPhaseLabel;
    /** 프로젝트 상태 열거형 */
    private DesignProjectStatus status;
    /** 프로젝트 상태 한글 라벨 */
    private String statusLabel;
    /** DHF 관리번호 */
    private String dhfNumber;
    /** DHF 상태 */
    private String dhfStatus;
    /** 연계 위험평가 ID */
    private Long riskAssessmentId;
    /** 프로젝트 설명 */
    private String description;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 최종 수정자 아이디 */
    private String updatedBy;

    // 통계 지표
    /** 전체 통제항목 수 */
    private long totalControlItemCount;
    /** 설계입력(DI) 항목 수 */
    private long inputCount;
    /** 설계출력(DO) 항목 수 */
    private long outputCount;
    /** 설계검증(DV) 항목 수 */
    private long verificationCount;
    /** 설계유효성확인(VAL) 항목 수 */
    private long validationCount;
    /** 설계이관(DT) 항목 수 */
    private long transferCount;
    /** 검증 적합(PASS) 항목 수 */
    private long passCount;
    /** 검증 부적합(FAIL) 항목 수 */
    private long failCount;
    /** 검증 대기 항목 수 */
    private long pendingCount;
    /** 설계 심의(Design Review) 건수 */
    private long reviewCount;
    /** 검증 합격률 (%) */
    private double verificationPassRate;
    /** 요구사항 추적성 달성률 (%) */
    private double traceabilityRate;
}
