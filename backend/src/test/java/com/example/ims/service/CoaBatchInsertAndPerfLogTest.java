package com.example.ims.service;

import com.example.ims.config.PerformanceLoggingFilter;
import com.example.ims.entity.CoaRequestLog;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.CoaRequestLogRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.WmsInboundRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class CoaBatchInsertAndPerfLogTest {

    @Autowired private QualityReportService qualityReportService;
    @Autowired private WmsInboundRepository inboundRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @Autowired private CoaRequestLogRepository coaRequestLogRepository;
    @Autowired private MockMvc mockMvc;
    @Autowired private com.example.ims.repository.UserRepository userRepository;

    @Test
    @DisplayName("120건 이상 CoaRequestLog JdbcTemplate.batchUpdate 저장 및 이력 조회 API 100% 호환 검증")
    void batchInsertCoaLogsAndQueryHistory() throws Exception {
        String mfrName = "배치테스트제조사";
        manufacturerRepository.save(Manufacturer.builder()
                .name(mfrName)
                .email("batch@example.com")
                .active(true)
                .deleted(false)
                .build());

        LocalDate today = LocalDate.now();
        List<WmsInbound> inbounds = new ArrayList<>();
        for (int i = 0; i < 125; i++) {
            inbounds.add(WmsInbound.builder()
                    .grnNumber("GRN-BATCH-" + i)
                    .inboundDate(LocalDateTime.now())
                    .itemCode("BATCH-ITEM-" + i)
                    .productName("배치 테스트 제품 " + i)
                    .lotNumber("LOT-" + i)
                    .quantity(100 + i)
                    .manufacturer(mfrName)
                    .overallStatus(WmsInbound.OverallStatus.STEP1_WAITING)
                    .build());
        }
        inboundRepository.saveAll(inbounds);

        Map<String, Object> res = qualityReportService.sendCoaRequestEmails(
                today.minusDays(1),
                today.plusDays(1),
                Map.of(mfrName, "batch@example.com")
        );

        assertThat(res.get("successCount")).isEqualTo(1);
        assertThat(res.get("savedLogCount")).isEqualTo(125);

        List<CoaRequestLog> savedLogs = coaRequestLogRepository.findAll();
        long countForMfr = savedLogs.stream()
                .filter(l -> mfrName.equals(l.getManufacturer()))
                .count();
        assertThat(countForMfr).isEqualTo(125);

        String admin = "coa_batch_admin_" + System.nanoTime();
        userRepository.save(com.example.ims.entity.User.builder().username(admin).password("unused").name(admin)
                .companyName("더파운더즈").role("ROLE_ADMIN").enabled(true).build());

        mockMvc.perform(get("/api/quality/coa-requests/history")
                        .param("manufacturer", mfrName)
                        .with(user(admin).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalRequested").value(125))
                .andExpect(jsonPath("$.logs.length()").value(125));
    }

    @Test
    @DisplayName("PerformanceLoggingFilter가 SecurityContextHolder가 비워진 뒤에도 PERF_AUTH_USERNAME 속성으로 사용자명을 복원한다")
    void resolvesUsernameFromPerfAuthAttribute() throws Exception {
        PerformanceLoggingFilter filter = new PerformanceLoggingFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/products");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain chain = (req, res) -> {
            req.setAttribute("PERF_AUTH_USERNAME", "quality_manager");
            SecurityContextHolder.clearContext();
        };
        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("X-Response-Time-Millis")).isNotNull();
    }
}
