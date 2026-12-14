package com.example.ims.dto;

import com.example.ims.entity.EnvironmentalArea;
import com.example.ims.entity.EnvironmentalStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * [기능 정의] 클린룸·작업장 환경모니터링(온습도/차압/부유입자/미생물) 측정 실적 등록 요청 DTO
 * [사용 위치] FacilityController 및 설비·환경모니터링 입력 모달
 * [주의사항] temperature(℃), humidity(%RH), differentialPressure(Pa) 단위 사용
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EnvironmentalMonitoringRequest {

    /** 모니터링 대상 청정구역 (필수) */
    @NotNull(message = "모니터링 구역은 필수입니다.")
    private EnvironmentalArea area;

    /** 측정 일시 (필수) */
    @NotNull(message = "측정 일시는 필수입니다.")
    private LocalDateTime monitoringDate;

    /** 측정 온도 (℃) */
    private BigDecimal temperature;
    /** 측정 상대습도 (%RH) */
    private BigDecimal humidity;
    /** 측정 실간 차압 (Pa) */
    private BigDecimal differentialPressure;
    /** 0.5㎛ 부유입자 수 (counts/m³) */
    private Integer airborneParticles05;
    /** 5.0㎛ 부유입자 수 (counts/m³) */
    private Integer airborneParticles50;
    /** 부유/낙하 미생물 수 (CFU) */
    private Integer microbialCount;

    /** 기준 적합 판정 상태 (NORMAL, ALERT, ACTION, OOS, 필수) */
    @NotNull(message = "판정 상태는 필수입니다.")
    private EnvironmentalStatus status;

    /** 측정 담당자 성명 (필수) */
    @NotBlank(message = "측정 담당자는 필수입니다.")
    private String inspector;

    /** 기준 이탈 시 시정조치 내역 */
    private String correctiveAction;
    /** 비고 */
    private String remarks;
}
