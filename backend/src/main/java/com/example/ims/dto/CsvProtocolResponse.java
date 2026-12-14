package com.example.ims.dto;

import com.example.ims.entity.TestResultStatus;
import com.example.ims.entity.ValidationTestPhase;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] CSV 테스트 프로토콜(IQ/OQ/PQ) 조회 응답 DTO
 * [사용 위치] CsvValidationController 및 CSV 프로토콜 목록/상세 화면
 * [주의사항] testPhaseDescription 및 resultStatusDescription은 Enum 한글 설명
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvProtocolResponse {
    /** 프로토콜 레코드 ID */
    private Long id;
    /** 소속 CSV 프로젝트 ID */
    private Long projectId;
    /** 소속 CSV 프로젝트 코드 */
    private String projectCode;
    /** 프로토콜 번호 */
    private String protocolNumber;
    /** 적격성평가 단계 열거형 */
    private ValidationTestPhase testPhase;
    /** 적격성평가 단계 한글 설명 */
    private String testPhaseDescription;
    /** 시험 항목 제목 */
    private String testTitle;
    /** 요구사항 매핑 코드 */
    private String requirementMapping;
    /** 사전 조건 */
    private String preconditions;
    /** 실행 절차 */
    private String executionSteps;
    /** 기대 결과 */
    private String expectedResult;
    /** 실제 결과 */
    private String actualResult;
    /** 판정 결과 열거형 */
    private TestResultStatus resultStatus;
    /** 판정 결과 한글 설명 */
    private String resultStatusDescription;
    /** 실행자 */
    private String executedBy;
    /** 실행 일시 */
    private LocalDateTime executedAt;
    /** 검증자 */
    private String verifiedBy;
    /** 검증 일시 */
    private LocalDateTime verifiedAt;
    /** 일탈 메모 */
    private String deviationNotes;
    /** 표시 순서 */
    private Integer displayOrder;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
