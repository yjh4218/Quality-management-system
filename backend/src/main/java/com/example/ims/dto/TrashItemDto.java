package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * [기능 정의] 소프트 삭제된 항목(품목/클레임/생산감리 등) 휴지통 목록 조회 응답 DTO
 * [사용 위치] TrashBinController (/api/trash) 및 휴지통 관리 화면
 * [주의사항] entityType과 id 조합으로 복원 또는 영구 삭제 대상 식별
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TrashItemDto {
    /** 원본 레코드 ID */
    private Long id;
    /** 엔티티 유형 (PRODUCT, CLAIM, AUDIT 등) */
    private String entityType; // PRODUCT, CLAIM, AUDIT
    /** 화면 표시 제목 (품목명/클레임번호 등) */
    private String displayTitle; // 품목명/클레임번호 등
    /** 고유 식별자 (품목코드/클레임번호 등) */
    private String identifier; // 품목코드/클레임번호
    /** 삭제 수행자 */
    private String deletedBy; // (추후 고도화 시 활용)
    /** 삭제 일시 */
    private LocalDateTime deletedAt;
}
