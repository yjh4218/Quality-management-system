package com.example.ims.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

/**
 * [기능 정의] 품목별 전성분 배합비 및 알레르겐·규제 등급 정보 DTO
 * [사용 위치] ProductController 및 품목 상세 전성분 탭
 * [주의사항] contentPercent(%), contentPpm(ppm), contentPpb(ppb) 단위 문자열로 정밀도 유지
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductIngredientDto {
    /** 국문 성분명 */
    private String korName;
    /** 영문 성분명 */
    private String engName;
    /** 배합 함량 (%) */
    private String contentPercent;
    /** 배합 함량 (ppm) */
    private String contentPpm;
    /** 배합 함량 (ppb) */
    private String contentPpb;
    /** 국제화장품성분명 (INCI) */
    private String inciName;
    /** 알레르겐 유발 성분 표기 여부 */
    private String allergenMark;
    /** 규제 한도 등급 분류 */
    private String limitClass;
}
