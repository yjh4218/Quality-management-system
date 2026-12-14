package com.example.ims.dto;

import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * [기능 정의] 신제품 생산감리(초도생산 현장 점검·사진·체크항목) 등록/수정/조회 DTO
 * [사용 위치] ProductionAuditController (/api/production-audits) 및 생산감리 관리 화면
 * [주의사항] isDisclosed는 Jackson @JsonProperty("isDisclosed")로 직렬화, 중량(kg)/높이(mm) 단위 사용
 */
@Data
public class ProductionAuditDTO {
    /** 생산감리 ID */
    private Long id;

    /** 품목 코드 (필수) */
    @jakarta.validation.constraints.NotBlank(message = "품목 코드는 필수입니다.")
    private String itemCode;

    /** 제품명 (필수) */
    @jakarta.validation.constraints.NotBlank(message = "제품명은 필수입니다.")
    private String productName;
    /** 제조사명 */
    private String manufacturerName;
    /** 생산 일자 (YYYY-MM-DD) */
    private LocalDate productionDate;
    /** 감리 등록/업로드 일시 */
    private LocalDateTime uploadDate;
    /** 용기 사진 URL 목록 (JSON/콤마 구분) */
    private String containerImages;
    /** 단상자 사진 URL 목록 */
    private String boxImages;
    /** 적재 사진 URL 목록 */
    private String loadImages;
    /** 인박스 사진 URL 목록 */
    private String inboxImages;
    /** 아웃박스 사진 URL 목록 */
    private String outboxImages;
    /** 팔레트 사진 URL 목록 */
    private String palletImages;
    /** 내용물 실중량 (g/kg) */
    private Double containerNetWeight;
    /** 팔레트 총 적재 높이 (mm) */
    private Double palletTotalHeightMm;
    /** 인박스 또는 지퍼백 적용 여부 */
    private boolean hasInboxOrZipperBag;
    /** 채널 스티커 부착 여부 */
    private boolean hasChannelSticker;
    /** 모서리 보호대(각대) 적용 여부 */
    private boolean hasCornerPost;
    /** 유통 채널 코드 */
    private String channelCode;
    /** 유통 채널명 */
    private String channelName;
    /** 채널별 포장·라벨 가이드 및 스티커 이미지 정보 맵 */
    private java.util.Map<String, Object> channelGuidance;
    /** 감리 진행 상태 */
    private String status;
    /** 반려/보완 사유 */
    private String rejectionReason;
    
    /** 외부(제조사 등) 공개 여부 */
    @com.fasterxml.jackson.annotation.JsonProperty("isDisclosed")
    private boolean isDisclosed;
}
