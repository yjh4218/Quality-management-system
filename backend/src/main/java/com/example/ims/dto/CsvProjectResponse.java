package com.example.ims.dto;

import com.example.ims.entity.CsvProjectStatus;
import com.example.ims.entity.GampCategory;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] CSV(컴퓨터화 시스템 밸리데이션) 프로젝트 조회 응답 DTO
 * [사용 위치] CsvValidationController 및 CSV 프로젝트 목록/상세 화면
 * [주의사항] 프로토콜 전체/합격 건수 및 미해결 결함 집계 수치 포함
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CsvProjectResponse {
    /** 프로젝트 ID */
    private Long id;
    /** 프로젝트 코드 */
    private String projectCode;
    /** 프로젝트 명칭 */
    private String projectName;
    /** 대상 시스템 버전 */
    private String systemVersion;
    /** GAMP 5 카테고리 열거형 */
    private GampCategory gampCategory;
    /** GAMP 5 카테고리 한글 설명 */
    private String gampCategoryDescription;
    /** 시스템 설명 */
    private String systemDescription;
    /** 밸리데이션 책임자 */
    private String validationLead;
    /** 품질관리 책임자 */
    private String qaManager;
    /** 경영진 스폰서 */
    private String executiveSponsor;
    /** 계획 시작일 (YYYY-MM-DD) */
    private LocalDate plannedStartDate;
    /** 계획 종료일 (YYYY-MM-DD) */
    private LocalDate plannedEndDate;
    /** 실제 완료일 (YYYY-MM-DD) */
    private LocalDate actualCompletionDate;
    /** 프로젝트 진행 상태 열거형 */
    private CsvProjectStatus projectStatus;
    /** 프로젝트 상태 한글 설명 */
    private String projectStatusDescription;
    /** 종합 결론 */
    private String overallConclusion;
    /** 전체 프로토콜 수 */
    private long totalProtocols;
    /** 합격(PASS) 프로토콜 수 */
    private long passedProtocols;
    /** 미해결 결함 수 */
    private long openDefects;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
