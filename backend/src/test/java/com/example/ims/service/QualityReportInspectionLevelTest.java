package com.example.ims.service;

import com.example.ims.entity.SystemSetting;
import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.SystemSettingRepository;
import com.example.ims.repository.WmsInboundRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QualityReportInspectionLevelTest {

    @Mock
    private WmsInboundRepository inboundRepository;

    @Mock
    private SystemSettingRepository systemSettingRepository;

    @InjectMocks
    private QualityReportService qualityReportService;

    private Object[] historyRow(String itemCode, LocalDateTime date, String status, String inboundRes, String finalRes, String reason, String lot) {
        return new Object[]{
                itemCode,
                date,
                status,
                inboundRes,
                finalRes,
                reason,
                null,
                null,
                null,
                lot
        };
    }

    @Test
    @DisplayName("최근 180일 이내 부적합 이력이 있는 품목은 TIGHTENED(집중 점검)로 판정된다")
    void evaluateItemInspection_tightenedWithinLookback() {
        LocalDateTime now = LocalDateTime.now();
        List<Object[]> rows = List.of(
                historyRow("ITEM-T", now.minusDays(5), "검사 완료", "적합", "적합", null, "LOT-2"),
                historyRow("ITEM-T", now.minusDays(20), "검사 완료", "부적합", "판정 중", "점도 규격 미달", "LOT-1")
        );

        when(inboundRepository.findInspectionHistoryByItemCodes(List.of("ITEM-T"), null))
                .thenReturn(rows);

        Map<String, Object> result = qualityReportService.getItemInspectionLevel("ITEM-T", null);

        assertEquals("TIGHTENED", result.get("inspectionLevel"));
        assertEquals(1L, result.get("nonConformingCount"));
        assertEquals(1, result.get("consecutivePassCount"));
        assertEquals("점도 규격 미달", result.get("recentDefectReason"));
        assertEquals("LOT-1", result.get("recentDefectLot"));
    }

    @Test
    @DisplayName("부적합 0건 & 연속 합격 5회 이상 품목은 REDUCED(간소화 점검)로 판정된다")
    void evaluateItemInspection_reducedAfter5ConsecutivePasses() {
        LocalDateTime now = LocalDateTime.now();
        List<Object[]> rows = List.of(
                historyRow("ITEM-R", now.minusDays(1), "검사 완료", "적합", "적합", null, "L5"),
                historyRow("ITEM-R", now.minusDays(5), "검사 완료", "적합", "적합", null, "L4"),
                historyRow("ITEM-R", now.minusDays(10), "검사 완료", "적합", "적합", null, "L3"),
                historyRow("ITEM-R", now.minusDays(15), "검사 완료", "적합", "적합", null, "L2"),
                historyRow("ITEM-R", now.minusDays(20), "검사 완료", "적합", "적합", null, "L1")
        );

        when(inboundRepository.findInspectionHistoryByItemCodes(List.of("ITEM-R"), null))
                .thenReturn(rows);

        Map<String, Object> result = qualityReportService.getItemInspectionLevel("ITEM-R", null);

        assertEquals("REDUCED", result.get("inspectionLevel"));
        assertEquals(0L, result.get("nonConformingCount"));
        assertEquals(5, result.get("consecutivePassCount"));
    }

    @Test
    @DisplayName("180일 초과 과거 부적합 이후 연속 합격 3회 이상이면 NORMAL(일반 점검)로 전환된다")
    void evaluateItemInspection_normalAfterOldDefectAnd3Passes() {
        LocalDateTime now = LocalDateTime.now();
        List<Object[]> rows = List.of(
                historyRow("ITEM-N", now.minusDays(10), "검사 완료", "적합", "적합", null, "L4"),
                historyRow("ITEM-N", now.minusDays(40), "검사 완료", "적합", "적합", null, "L3"),
                historyRow("ITEM-N", now.minusDays(70), "검사 완료", "적합", "적합", null, "L2"),
                historyRow("ITEM-N", now.minusDays(220), "반품", "부적합", "부적합", "포장 파손", "L1")
        );

        when(inboundRepository.findInspectionHistoryByItemCodes(List.of("ITEM-N"), null))
                .thenReturn(rows);

        Map<String, Object> result = qualityReportService.getItemInspectionLevel("ITEM-N", null);

        assertEquals("NORMAL", result.get("inspectionLevel"));
        assertEquals(1L, result.get("nonConformingCount"));
        assertEquals(3, result.get("consecutivePassCount"));
    }

    @Test
    @DisplayName("입고 목록 배치 주입(enrichInboundInspectionLevels)은 IN절 쿼리 1회만 실행한다")
    void enrichInboundInspectionLevels_singleBatchQuery() {
        LocalDateTime now = LocalDateTime.now();
        WmsInbound w1 = WmsInbound.builder().id(1L).itemCode("ITEM-A").build();
        WmsInbound w2 = WmsInbound.builder().id(2L).itemCode("ITEM-B").build();

        when(inboundRepository.findInspectionHistoryByItemCodes(anyCollection(), isNull()))
                .thenReturn(List.<Object[]>of(
                        historyRow("ITEM-A", now.minusDays(3), "검사 완료", "부적합", "판정 중", "용기 불량", "LA1")
                ));

        qualityReportService.enrichInboundInspectionLevels(List.of(w1, w2), null);

        verify(inboundRepository, times(1)).findInspectionHistoryByItemCodes(anyCollection(), isNull());
        assertEquals("TIGHTENED", w1.getInspectionLevel());
        assertEquals("용기 불량", w1.getRecentDefectReason());
        assertEquals("NORMAL", w2.getInspectionLevel());
    }

    @Test
    @DisplayName("부적합 통계 API(getNonConformingStats)는 제조사 격리 필터를 적용하여 KPI/품목/제조사 통계를 집계한다")
    void getNonConformingStats_aggregatesKpiItemsAndManufacturers() {
        LocalDateTime now = LocalDateTime.now();
        List<Object[]> aggRows = List.of(
                new Object[]{"ITEM-1", "제품1", "한국콜마", 4L, 1L, now.minusDays(5)},
                new Object[]{"ITEM-2", "제품2", "한국콜마", 5L, 0L, null}
        );
        List<Object[]> historyRows = List.of(
                historyRow("ITEM-1", now.minusDays(5), "검사 완료", "부적합", "판정 중", "이물 혼입", "L-D1"),
                historyRow("ITEM-2", now.minusDays(1), "검사 완료", "적합", "적합", null, "L-P5"),
                historyRow("ITEM-2", now.minusDays(2), "검사 완료", "적합", "적합", null, "L-P4"),
                historyRow("ITEM-2", now.minusDays(3), "검사 완료", "적합", "적합", null, "L-P3"),
                historyRow("ITEM-2", now.minusDays(4), "검사 완료", "적합", "적합", null, "L-P2"),
                historyRow("ITEM-2", now.minusDays(5), "검사 완료", "적합", "적합", null, "L-P1")
        );

        when(inboundRepository.findAggregatedItemInspectionStats("한국콜마")).thenReturn(aggRows);
        when(inboundRepository.findAllInspectionHistoryForStats("한국콜마")).thenReturn(historyRows);

        Map<String, Object> stats = qualityReportService.getNonConformingStats("한국콜마");
        @SuppressWarnings("unchecked")
        Map<String, Object> summary = (Map<String, Object>) stats.get("summary");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) stats.get("items");

        assertEquals(1L, summary.get("totalNonConformingCount"));
        assertEquals(1L, summary.get("tightenedItemCount"));
        assertEquals(1L, summary.get("reducedItemCount"));
        assertEquals(1, items.size());
        assertEquals("이물 혼입", items.get(0).get("recentDefectReason"));
    }

    @Test
    @DisplayName("DB 동적 기준 변경 시(간소화 기준 5회 -> 4회) 품목의 검수 등급이 즉시 NORMAL에서 REDUCED로 재계산된다")
    void evaluateItemInspection_dynamicCriteriaChange() {
        LocalDateTime now = LocalDateTime.now();
        List<Object[]> rows = List.of(
                historyRow("ITEM-DYN", now.minusDays(1), "검사 완료", "적합", "적합", null, "L4"),
                historyRow("ITEM-DYN", now.minusDays(5), "검사 완료", "적합", "적합", null, "L3"),
                historyRow("ITEM-DYN", now.minusDays(10), "검사 완료", "적합", "적합", null, "L2"),
                historyRow("ITEM-DYN", now.minusDays(15), "검사 완료", "적합", "적합", null, "L1")
        );

        when(inboundRepository.findInspectionHistoryByItemCodes(List.of("ITEM-DYN"), null)).thenReturn(rows);

        // 기본값(5회)에서는 NORMAL
        when(systemSettingRepository.findAllById(anyCollection())).thenReturn(List.of());
        Map<String, Object> before = qualityReportService.getItemInspectionLevel("ITEM-DYN", null);
        assertEquals("NORMAL", before.get("inspectionLevel"));

        // 동적 기준을 4회로 변경하면 REDUCED로 전환
        when(systemSettingRepository.findAllById(anyCollection())).thenReturn(List.of(
                SystemSetting.builder()
                        .settingKey(QualityReportService.KEY_REDUCED_CONSECUTIVE_PASS)
                        .settingValue("4")
                        .build()
        ));
        Map<String, Object> after = qualityReportService.getItemInspectionLevel("ITEM-DYN", null);
        assertEquals("REDUCED", after.get("inspectionLevel"));
    }
}
