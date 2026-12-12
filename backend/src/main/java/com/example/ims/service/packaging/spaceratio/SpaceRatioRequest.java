package com.example.ims.service.packaging.spaceratio;

import com.example.ims.entity.ContentType;

/**
 * 포장공간비율 규칙 평가 요청 DTO.
 *
 * <p>[기능 정의]
 * 제품 내용물 체적, 제형, 포장 외곽 치수, 포장 횟수 및 국가별 특수 조건(클렌징/향수/택배/PVC 완충재 등)을 전달한다.</p>
 *
 * <p>[주요 역할]
 * - {@link SpaceRatioRuleService}의 규칙 기반 다국가 포장공간비율 시뮬레이션 입력 파라미터 캡슐화</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 단순 요청 DTO로 별도 트랜잭션이나 보안 로직 없음</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link SpaceRatioRuleService}, {@link ContentType}</p>
 */
public class SpaceRatioRequest {
    private Double contentVolumeMl;
    private ContentType contentType;
    private Boolean isPlanningSet;
    private Double packagingWidth;
    private Double packagingLength;
    private Double packagingHeight;
    private Integer numberOfLayers;
    private Boolean isCleansingProduct;
    private Boolean usesCompositePvcCushion;
    private Boolean isParcel;
    private Boolean isPerfume;
    private Boolean useVoidFill;

    public SpaceRatioRequest() {}

    public Double getContentVolumeMl() { return contentVolumeMl; }
    public void setContentVolumeMl(Double contentVolumeMl) { this.contentVolumeMl = contentVolumeMl; }

    public ContentType getContentType() { return contentType; }
    public void setContentType(ContentType contentType) { this.contentType = contentType; }

    public Boolean getIsPlanningSet() { return isPlanningSet; }
    public void setIsPlanningSet(Boolean isPlanningSet) { this.isPlanningSet = isPlanningSet; }

    public Double getPackagingWidth() { return packagingWidth; }
    public void setPackagingWidth(Double packagingWidth) { this.packagingWidth = packagingWidth; }

    public Double getPackagingLength() { return packagingLength; }
    public void setPackagingLength(Double packagingLength) { this.packagingLength = packagingLength; }

    public Double getPackagingHeight() { return packagingHeight; }
    public void setPackagingHeight(Double packagingHeight) { this.packagingHeight = packagingHeight; }

    public Integer getNumberOfLayers() { return numberOfLayers; }
    public void setNumberOfLayers(Integer numberOfLayers) { this.numberOfLayers = numberOfLayers; }

    public Boolean getIsCleansingProduct() { return isCleansingProduct; }
    public void setIsCleansingProduct(Boolean isCleansingProduct) { this.isCleansingProduct = isCleansingProduct; }

    public Boolean getUsesCompositePvcCushion() { return usesCompositePvcCushion; }
    public void setUsesCompositePvcCushion(Boolean usesCompositePvcCushion) { this.usesCompositePvcCushion = usesCompositePvcCushion; }

    public Boolean getIsParcel() { return isParcel; }
    public void setIsParcel(Boolean isParcel) { this.isParcel = isParcel; }

    public Boolean getIsPerfume() { return isPerfume; }
    public void setIsPerfume(Boolean isPerfume) { this.isPerfume = isPerfume; }

    public Boolean getUseVoidFill() { return useVoidFill; }
    public void setUseVoidFill(Boolean useVoidFill) { this.useVoidFill = useVoidFill; }
}
