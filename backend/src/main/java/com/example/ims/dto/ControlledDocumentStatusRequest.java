package com.example.ims.dto;

import com.example.ims.entity.ControlledDocStatus;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] 표준문서(DMS) 라이프사이클 상태 전이 요청 DTO
 * [사용 위치] ControlledDocumentController (/api/eqms/documents/{id}/status) 및 문서 상태 변경 모달
 * [주의사항] status는 필수이며 폐기/회수 시 reason(사유) 기록 권장
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ControlledDocumentStatusRequest {

    /** 변경할 문서 상태 (DRAFT, REVIEW, APPROVED, EFFECTIVE, OBSOLETE 등, 필수) */
    @NotNull(message = "변경할 상태를 지정해야 합니다.")
    private ControlledDocStatus status;

    /** 상태 변경 사유 */
    private String reason;
}
