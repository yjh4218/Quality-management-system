package com.example.ims.dto;

import com.example.ims.entity.TestResultStatus;
import com.example.ims.entity.ValidationTestPhase;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] CSV(컴퓨터화 시스템 밸리데이션) 테스트 프로토콜(IQ/OQ/PQ) 등록/수정 요청 DTO
 * [사용 위치] CsvValidationController 및 CSV 프로토콜 실행 모달
 * [주의사항] projectId, protocolNumber, testPhase, testTitle은 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvProtocolRequest {
    /** 소속 CSV 프로젝트 ID (필수) */
    @NotNull(message = "소속 CSV 프로젝트 ID는 필수입니다.")
    private Long projectId;

    /** 테스트 프로토콜 번호 (필수) */
    @NotBlank(message = "프로토콜 번호는 필수입니다.")
    private String protocolNumber;

    /** 적격성평가 단계 (IQ, OQ, PQ, 필수) */
    @NotNull(message = "적격성평가 단계(IQ/OQ/PQ)는 필수입니다.")
    private ValidationTestPhase testPhase;

    /** 시험 항목 제목 (필수) */
    @NotBlank(message = "시험 항목 제목은 필수입니다.")
    private String testTitle;

    /** 추적성 요구사항(URS/FS) 매핑 코드 */
    private String requirementMapping;
    /** 시험 사전 조건 */
    private String preconditions;
    /** 시험 실행 절차 */
    private String executionSteps;
    /** 기대 결과(합격 기준) */
    private String expectedResult;
    /** 실제 시험 결과 */
    private String actualResult;
    /** 판정 결과 상태 (PASS, FAIL 등) */
    private TestResultStatus resultStatus;
    /** 시험 실행자 성명 */
    private String executedBy;
    /** 시험 실행 일시 */
    private LocalDateTime executedAt;
    /** 시험 검증자 성명 */
    private String verifiedBy;
    /** 시험 검증 일시 */
    private LocalDateTime verifiedAt;
    /** 일탈 발생 시 상세 사유 */
    private String deviationNotes;
    /** 화면 표시 정렬 순서 */
    private Integer displayOrder;
}
