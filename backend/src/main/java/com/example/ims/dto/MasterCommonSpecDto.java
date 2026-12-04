package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

public class MasterCommonSpecDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DerivedProductSpecDto {
        private Long id;
        private String itemCode;
        private String productName;
        private List<String> channels;
        private String ingredients;
        private Double boxWidth;
        private Double boxLength;
        private Double boxHeight;
        private String boxSpec;
        private boolean ingredientMismatch;
        private boolean boxSpecMismatch;
        private boolean hasDrift;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MasterCommonSpecGroupDto {
        private Long masterProductId;
        private String masterItemCode;
        private String masterProductName;
        private String brandName;
        private String manufacturerName;
        private String masterIngredients;
        private Double masterBoxWidth;
        private Double masterBoxLength;
        private Double masterBoxHeight;
        private String masterBoxSpec;
        private int derivedCount;
        private List<String> channelList;
        private int ingredientDriftCount;
        private int boxSpecDriftCount;
        private int totalDriftCount;
        private List<DerivedProductSpecDto> derivedItems;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MasterSpecSyncRequest {
        private Long masterProductId;
        private List<Long> targetProductIds;
        private boolean syncIngredients = true;
        private boolean syncBoxSpec = true;
    }
}
