package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * [기능 정의] 품목별 시험성적서(국문/영문 COA 등) 파일 메타데이터 등록 요청 DTO
 * [사용 위치] ProductController (/api/products/{id}/test-reports) 및 품목 상세 성적서 탭
 * [주의사항] reportName과 filePath는 필수 입력이며 미지의 JSON 필드는 무시됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductTestReportCreateDto(
    /** 시험성적서 명칭 (필수) */
    @NotBlank(message = "성적서 이름은 필수 입력 항목입니다.")
    String reportName,

    /** 원본 파일명 */
    String fileName,

    /** 업로드된 파일 저장 경로 (필수) */
    @NotBlank(message = "파일 경로는 필수 입력 항목입니다.")
    String filePath,

    /** 파일 유형/성적서 구분 */
    String fileType
) {}
