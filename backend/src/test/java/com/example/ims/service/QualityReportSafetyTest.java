package com.example.ims.service;

import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class QualityReportSafetyTest {

    @Mock
    private WmsService wmsService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ExcelExportService excelExportService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private QualityReportService qualityReportService;

    @Test
    @DisplayName("시작/종료일자 미지정 시 6개월 안전 바운드 자동 적용 및 5,000건 초과 시 절삭 검증")
    void exportInbound_memorySafetyBounds() throws IOException {
        // Given: 6,000건의 대용량 데이터 시뮬레이션
        List<WmsInbound> hugeData = new ArrayList<>();
        for (int i = 0; i < 6000; i++) {
            hugeData.add(WmsInbound.builder().id((long) i).itemCode("PRD-" + i).build());
        }

        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(User.builder().id(1L).username("admin").name("관리자").build()));
        when(wmsService.searchInbound(any(), notNull(), notNull(), any(), any(), any(), any(), any(), any()))
                .thenReturn(hugeData);
        when(excelExportService.exportToExcel(eq("입고품질검사"), any(), anyList(), any()))
                .thenAnswer(inv -> {
                    List<?> rows = inv.getArgument(2);
                    assertEquals(5000, rows.size(), "OOM 방어를 위해 최대 5,000건으로 절삭되어야 합니다.");
                    return new byte[100];
                });

        // When: 날짜 없이 export 호출
        byte[] result = qualityReportService.exportInbound("admin", null, null, null, null, null, null, null, null);

        // Then
        assertNotNull(result);
        verify(excelExportService).exportToExcel(eq("입고품질검사"), any(), argThat(list -> list.size() == 5000), any());
    }
}
