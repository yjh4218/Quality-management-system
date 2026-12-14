package com.example.ims.dto;

import com.example.ims.entity.EnvironmentalArea;
import com.example.ims.entity.EnvironmentalMonitoring;
import com.example.ims.entity.EnvironmentalStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * [기능 정의] 클린룸·작업장 환경모니터링 측정 이력 조회 응답 DTO
 * [사용 위치] FacilityController 및 환경모니터링 이력 그리드
 * [주의사항] fromEntity()에서 구역·상태 Enum 한글 설명을 null-safe 매핑
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EnvironmentalMonitoringResponse {

    /** 환경모니터링 레코드 ID */
    private Long id;
    /** 측정 관리번호 */
    private String monitoringNumber;
    /** 모니터링 구역 열거형 */
    private EnvironmentalArea area;
    /** 모니터링 구역 한글 설명 */
    private String areaDescription;
    /** 측정 일시 */
    private LocalDateTime monitoringDate;
    /** 온도 (℃) */
    private BigDecimal temperature;
    /** 상대습도 (%RH) */
    private BigDecimal humidity;
    /** 차압 (Pa) */
    private BigDecimal differentialPressure;
    /** 0.5㎛ 부유입자 수 */
    private Integer airborneParticles05;
    /** 5.0㎛ 부유입자 수 */
    private Integer airborneParticles50;
    /** 미생물 수 (CFU) */
    private Integer microbialCount;
    /** 판정 상태 열거형 */
    private EnvironmentalStatus status;
    /** 판정 상태 한글 설명 */
    private String statusDescription;
    /** 측정 담당자 */
    private String inspector;
    /** 시정조치 내용 */
    private String correctiveAction;
    /** 비고 */
    private String remarks;
    /** 소프트 삭제 여부 */
    private Boolean isDeleted;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
    /** 생성자 아이디 */
    private String createdBy;
    /** 최종 수정자 아이디 */
    private String lastModifiedBy;

    /**
     * EnvironmentalMonitoring 엔티티를 응답 DTO로 변환합니다.
     * @param env 환경모니터링 엔티티
     * @return 변환된 응답 DTO (입력이 null이면 null 반환)
     */
    public static EnvironmentalMonitoringResponse fromEntity(EnvironmentalMonitoring env) {
        if (env == null) return null;

        // 측정값, 구역/상태 Enum 설명 및 감사추적 필드 매핑
        return EnvironmentalMonitoringResponse.builder()
                .id(env.getId())
                .monitoringNumber(env.getMonitoringNumber())
                .area(env.getArea())
                .areaDescription(env.getArea() != null ? env.getArea().getDescription() : null)
                .monitoringDate(env.getMonitoringDate())
                .temperature(env.getTemperature())
                .humidity(env.getHumidity())
                .differentialPressure(env.getDifferentialPressure())
                .airborneParticles05(env.getAirborneParticles05())
                .airborneParticles50(env.getAirborneParticles50())
                .microbialCount(env.getMicrobialCount())
                .status(env.getStatus())
                .statusDescription(env.getStatus() != null ? env.getStatus().getDescription() : null)
                .inspector(env.getInspector())
                .correctiveAction(env.getCorrectiveAction())
                .remarks(env.getRemarks())
                .isDeleted(env.getIsDeleted())
                .createdAt(env.getCreatedAt())
                .updatedAt(env.getUpdatedAt())
                .createdBy(env.getCreatedBy())
                .lastModifiedBy(env.getLastModifiedBy())
                .build();
    }
}
