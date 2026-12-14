package com.example.ims.dto;

import lombok.Builder;
import lombok.Data;
import java.util.List;
import java.util.Map;
import com.example.ims.entity.Claim;

/**
 * [기능 정의] 클레임 대시보드 통계 및 미종결/반복 클레임 요약 응답 DTO
 * [사용 위치] ClaimController (/api/claims/dashboard) 및 클레임 대시보드 화면
 * [주의사항] unclosedClaims 및 allClaims에 Claim 엔티티 목록이 포함됨
 */
@Data
@Builder
public class ClaimDashboardDto {
    /** 브랜드별 상위 클레임 발생 품목 맵 */
    private Map<String, List<Map<String, Object>>> topProductsByBrand;
    /** 상위 클레임 유형 목록 */
    private List<Map<String, Object>> topCategories;

    /** 품목별/유형별 반복 발생 경고 목록 */
    private List<Map<String, Object>> repeatedClaimsAlert; // 품목별/유형별 반복 발생 우려

    /** 이번 달 클레임 건수 */
    private long thisMonthCount;    // 이번달
    /** 전월 클레임 건수 */
    private long lastMonthCount;    // 전월
    /** 전분기 클레임 건수 */
    private long lastQuarterCount;  // 전분기
    /** 최근 1년 클레임 건수 */
    private long oneYearCount;      // 최근 1년
    
    /** 미종결 클레임 목록 */
    private List<Claim> unclosedClaims; // 미종결 클레임 리스트
    /** 차트 및 통계용 전체 필터링 클레임 목록 */
    private List<Claim> allClaims;      // 차트/통계용 전체 필터링된 리스트
}
