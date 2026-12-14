package com.example.ims.dto;

import com.example.ims.entity.QuarantineStatus;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * [기능 정의] NCR 부적합품 격리 상태 및 보관 위치 변경 요청 DTO
 * [사용 위치] NonConformanceController 및 NCR 격리 통제 모달
 * [주의사항] quarantineStatus(격리 상태)는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrQuarantineUpdateRequest {

    /** 변경할 격리 상태 (필수) */
    @NotNull(message = "격리 상태는 필수입니다.")
    private QuarantineStatus quarantineStatus;

    /** 변경할 격리 보관 위치 */
    private String quarantineLocation;

    /** 격리 상태 변경 비고 */
    private String notes;
}
