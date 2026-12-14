package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 사용자 수동 또는 전역 예외 인터셉터 자동 버그/개선제안 접수 요청 DTO
 * [사용 위치] BugReportController (POST /api/bug-reports) 및 프론트엔드 버그 제보 모달/자동 리포터
 * [주의사항] screenName, url 최대 1000자, description 최대 5000자 제한
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BugReportSubmitRequest {

    /** 신고자 로그인 아이디 */
    private String reporterUsername;
    /** 신고자 성명 */
    private String reporterName;

    /** 오류 발생 화면명 (최대 1000자) */
    @Size(max = 1000, message = "화면명은 최대 1000자까지 입력 가능합니다.")
    private String screenName;

    /** 오류 발생 URL (최대 1000자) */
    @Size(max = 1000, message = "URL은 최대 1000자까지 입력 가능합니다.")
    private String url;

    /** 재현 절차 */
    private String steps;

    /** 상세 오류 설명 또는 개선 제안 내용 (최대 5000자) */
    @Size(max = 5000, message = "설명은 최대 5000자까지 입력 가능합니다.")
    private String description;

    /** 백엔드 서버 오류 메시지 또는 스택 요약 */
    private String serverError;
    /** 심각도 (LOW, MEDIUM, HIGH, CRITICAL) */
    private String severity;
    /** 오류 분류 (NETWORK, RUNTIME, PROMISE, API_500, RENDER, UNKNOWN) */
    private String errorCategory; // NETWORK, RUNTIME, PROMISE, API_500, RENDER, UNKNOWN
    /** 접수 유형 (BUG, FEEDBACK) */
    private String reportType; // BUG, FEEDBACK
    /** 실행 환경 (LOCAL, PROD) */
    private String environment; // LOCAL, PROD
    /** 첨부 스크린샷 저장 경로 */
    private String screenshotPath;
}
