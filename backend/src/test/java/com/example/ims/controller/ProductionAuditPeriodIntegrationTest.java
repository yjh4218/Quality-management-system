package com.example.ims.controller;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ProductionAuditPeriodIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductionAuditRepository productionAuditRepository;

    @BeforeEach
    void setUp() {
        Manufacturer mfr = manufacturerRepository.save(Manufacturer.builder()
                .name("감리기간테스트제조사")
                .category("화장품")
                .manufacturerCode("MFR-PA-PERIOD")
                .build());

        userRepository.save(User.builder()
                .username("audit_period_admin")
                .password("encoded")
                .name("감리기간관리자")
                .companyName("더파운더즈")
                .role("ROLE_ADMIN")
                .enabled(true)
                .build());

        // 1. 3개월 이내 등록 품목
        productRepository.save(Product.builder()
                .itemCode("PA-RECENT-001")
                .productName("3개월 이내 감리 품목")
                .manufacturerInfo(mfr)
                .manufacturer("감리기간테스트제조사")
                .isMaster(true)
                .active(true)
                .build());

        // 2. 3개월 이전(5개월 전) 등록 품목
        productRepository.save(Product.builder()
                .itemCode("PA-OLD-001")
                .productName("5개월 전 감리 품목")
                .manufacturerInfo(mfr)
                .manufacturer("감리기간테스트제조사")
                .isMaster(true)
                .active(true)
                .build());

        // 3. 등록일(uploadDate)이 없는 감사 건 품목
        productRepository.save(Product.builder()
                .itemCode("PA-NULLDATE-001")
                .productName("등록일 미지정 감리 품목")
                .manufacturerInfo(mfr)
                .manufacturer("감리기간테스트제조사")
                .isMaster(true)
                .active(true)
                .build());

        // 4. 아예 감리 미등록(PENDING) 품목
        productRepository.save(Product.builder()
                .itemCode("PA-PENDING-001")
                .productName("미진행 대기 품목")
                .manufacturerInfo(mfr)
                .manufacturer("감리기간테스트제조사")
                .isMaster(true)
                .active(true)
                .build());

        // Audit 1: 1개월 전 등록
        ProductionAudit recentAudit = new ProductionAudit();
        recentAudit.setItemCode("PA-RECENT-001");
        recentAudit.setProductName("3개월 이내 감리 품목");
        recentAudit.setManufacturerName("감리기간테스트제조사");
        recentAudit.setStatus("SUBMITTED");
        recentAudit = productionAuditRepository.saveAndFlush(recentAudit);
        recentAudit.setUploadDate(LocalDateTime.now().minusMonths(1));
        productionAuditRepository.saveAndFlush(recentAudit);

        // Audit 2: 5개월 전 등록
        ProductionAudit oldAudit = new ProductionAudit();
        oldAudit.setItemCode("PA-OLD-001");
        oldAudit.setProductName("5개월 전 감리 품목");
        oldAudit.setManufacturerName("감리기간테스트제조사");
        oldAudit.setStatus("APPROVED");
        oldAudit = productionAuditRepository.saveAndFlush(oldAudit);
        oldAudit.setUploadDate(LocalDateTime.now().minusMonths(5));
        productionAuditRepository.saveAndFlush(oldAudit);

        // Audit 3: 등록일 null
        ProductionAudit nullDateAudit = new ProductionAudit();
        nullDateAudit.setItemCode("PA-NULLDATE-001");
        nullDateAudit.setProductName("등록일 미지정 감리 품목");
        nullDateAudit.setManufacturerName("감리기간테스트제조사");
        nullDateAudit.setStatus("SUBMITTED");
        nullDateAudit = productionAuditRepository.saveAndFlush(nullDateAudit);
        nullDateAudit.setUploadDate(null);
        productionAuditRepository.saveAndFlush(nullDateAudit);
    }

    @Test
    @DisplayName("신제품 생산감리 기본 3개월 조회: 3개월 이내 포함, 5개월 전 제외, 등록일 null 및 미진행 품목은 항상 포함")
    void productionAuditDefaultThreeMonthPolicyAndPendingException() throws Exception {
        // 1. 기본 /api/production-audits (파라미터 미전달 시 3개월 기준)
        mockMvc.perform(get("/api/production-audits")
                        .with(user("audit_period_admin").roles("ADMIN"))
                        .param("manufacturerName", "감리기간테스트제조사"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-RECENT-001")))
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-NULLDATE-001")))
                .andExpect(jsonPath("$[*].itemCode", not(hasItem("PA-OLD-001"))));

        // 2. all=true 전체 기간 조회 시 5개월 전 건까지 모두 포함
        mockMvc.perform(get("/api/production-audits")
                        .with(user("audit_period_admin").roles("ADMIN"))
                        .param("manufacturerName", "감리기간테스트제조사")
                        .param("all", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-RECENT-001")))
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-OLD-001")))
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-NULLDATE-001")));

        // 3. 명시적 최근 1개월 기간 지정 시에도 등록일 null 감사 건은 제외되지 않음
        LocalDate oneMonthAgo = LocalDate.now().minusMonths(1).minusDays(1);
        LocalDate today = LocalDate.now();
        mockMvc.perform(get("/api/production-audits")
                        .with(user("audit_period_admin").roles("ADMIN"))
                        .param("manufacturerName", "감리기간테스트제조사")
                        .param("startDate", oneMonthAgo.toString())
                        .param("endDate", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-RECENT-001")))
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-NULLDATE-001")))
                .andExpect(jsonPath("$[*].itemCode", not(hasItem("PA-OLD-001"))));

        // 4. 미등록(미진행 PENDING) 품목 API는 기간과 무관하게 전체 조회 포함
        mockMvc.perform(get("/api/production-audits/pending")
                        .with(user("audit_period_admin").roles("ADMIN"))
                        .param("manufacturerName", "감리기간테스트제조사"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].itemCode", hasItem("PA-PENDING-001")));
    }
}
