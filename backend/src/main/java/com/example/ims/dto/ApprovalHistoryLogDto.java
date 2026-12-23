package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 문서 처리 이력 로그 응답 DTO
 * [사용 위치] ApprovalDocumentDetailDto 하위 이력 타임라인 표시
 * [주의사항] detailJson은 행위별 부가 정보 JSON 문자열
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalHistoryLogDto {
    /** 이력 로그 ID */
    private Long id;
    /** 결재 문서 ID */
    private Long documentId;
    /** 처리자 사용자 ID */
    private Long actorUserId;
    /** 처리자 로그인 아이디 */
    private String actorUsername;
    /** 처리자 성명 */
    private String actorUserName;
    /** 수행 행위 (SUBMIT, APPROVE, REJECT, RECALL 등) */
    private String action;
    /** 상세 변경 내역 JSON 문자열 */
    private String detailJson;
    /** 이력 기록 일시 */
    private LocalDateTime createdAt;

    // Lombok 은 대소문자만 다른 이름의 접근자를 하나만 만들어 actorUserName 가 응답에서 빠졌다. 둘 다 직접 선언한다.
    public String getActorUsername() {
        return actorUsername;
    }

    public String getActorUserName() {
        return actorUserName;
    }
}
