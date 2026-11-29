package com.example.ims.service;

import com.example.ims.entity.AccessLog;
import com.example.ims.repository.AccessLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AccessLogPagingTest {

    @Mock
    private AccessLogRepository accessLogRepository;

    @InjectMocks
    private AccessLogService accessLogService;

    @Test
    @DisplayName("접속/페이지뷰 로그 페이징 및 키워드/기간 검색 위임 검증")
    void searchLogs_pagedDelegation() {
        // Given
        Pageable pageable = PageRequest.of(0, 50);
        AccessLog log = AccessLog.builder().id(1L).username("admin").action("PAGE_VIEW").build();
        Page<AccessLog> expectedPage = new PageImpl<>(Collections.singletonList(log), pageable, 1);

        LocalDateTime now = LocalDateTime.now();
        when(accessLogRepository.searchLogs(eq("admin"), eq(now.minusDays(1)), eq(now), eq(pageable)))
                .thenReturn(expectedPage);

        // When
        Page<AccessLog> result = accessLogService.searchLogs("admin", now.minusDays(1), now, pageable);

        // Then
        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        verify(accessLogRepository).searchLogs(eq("admin"), eq(now.minusDays(1)), eq(now), eq(pageable));
    }
}
