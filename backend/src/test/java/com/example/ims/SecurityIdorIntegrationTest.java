package com.example.ims;

import com.example.ims.dto.InspectionGradeCriteriaDto;
import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class SecurityIdorIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductionAuditRepository productionAuditRepository;
    @Autowired private ClaimRepository claimRepository;
    @Autowired private StoredFileRepository storedFileRepository;
    @Autowired private RegulatoryIngredientRepository regulatoryIngredientRepository;

    @Autowired private com.example.ims.repository.RoleRepository roleRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired private com.example.ims.service.PermissionService permissionService;

    private Product mfgAProduct;
    private Product mfgBProduct;
    private ProductionAudit mfgAAudit;
    private ProductionAudit mfgBAudit;
    private Claim mfgBClaim;

    @BeforeEach
    void setUp() {
        if (roleRepository.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            com.example.ims.ReferenceRoleSeed.apply(jdbc);
        }
        permissionService.invalidateCache();
        Manufacturer mfrA = manufacturerRepository.save(Manufacturer.builder()
                .name("한국콜마")
                .category("화장품")
                .manufacturerCode("MFR-A")
                .build());
        Manufacturer mfrB = manufacturerRepository.save(Manufacturer.builder()
                .name("글로벌 코스메틱")
                .category("화장품")
                .manufacturerCode("MFR-B")
                .build());

        userRepository.save(User.builder()
                .username("ko_idor")
                .password("encoded")
                .name("제조사A")
                .companyName("한국콜마")
                .manufacturer(mfrA)
                .role("ROLE_MANUFACTURER")
                .enabled(true)
                .build());

        userRepository.save(User.builder()
                .username("user_idor")
                .password("encoded")
                .name("일반사용자")
                .companyName("더파운더즈")
                .role("ROLE_USER")
                .enabled(true)
                .build());

        mfgAProduct = productRepository.save(Product.builder()
                .itemCode("IDOR-A-001")
                .productName("한국콜마 크림")
                .manufacturerInfo(mfrA)
                .manufacturer("한국콜마")
                .isMaster(true)
                .active(true)
                .build());

        mfgBProduct = productRepository.save(Product.builder()
                .itemCode("IDOR-B-001")
                .productName("글로벌코스메틱 세럼")
                .manufacturerInfo(mfrB)
                .manufacturer("글로벌 코스메틱")
                .isMaster(true)
                .active(true)
                .build());

        mfgAAudit = new ProductionAudit();
        mfgAAudit.setItemCode("IDOR-A-001");
        mfgAAudit.setProductName("한국콜마 크림");
        mfgAAudit.setManufacturerName("한국콜마");
        mfgAAudit.setProductionDate(LocalDate.now());
        mfgAAudit.setUploadDate(LocalDateTime.now());
        mfgAAudit.setDisclosed(true);
        mfgAAudit = productionAuditRepository.save(mfgAAudit);

        mfgBAudit = new ProductionAudit();
        mfgBAudit.setItemCode("IDOR-B-001");
        mfgBAudit.setProductName("글로벌코스메틱 세럼");
        mfgBAudit.setManufacturerName("글로벌 코스메틱");
        mfgBAudit.setProductionDate(LocalDate.now());
        mfgBAudit.setUploadDate(LocalDateTime.now());
        mfgBAudit.setDisclosed(true);
        mfgBAudit = productionAuditRepository.save(mfgBAudit);

        mfgBClaim = claimRepository.save(Claim.builder()
                .claimNumber("CLM-IDOR-B-001")
                .country("KR")
                .itemCode("IDOR-B-001")
                .productName("글로벌코스메틱 세럼")
                .manufacturer("글로벌 코스메틱")
                .receiptDate(LocalDate.now())
                .complaintCategory("QUALITY_DEFECT")
                .build());

        storedFileRepository.save(StoredFile.builder()
                .filePath("pkg_lbl_outbox_idor_test.png")
                .fileName("pkg_lbl_outbox_idor_test.png")
                .manufacturerId(mfrA.getId())
                .fileData(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47})
                .fileSize(4L)
                .contentType("image/png")
                .build());
    }

    @Test
    @DisplayName("ROLE_USER는 품목 쓰기 및 검수등급기준 수정 시 403 Forbidden 차단")
    void roleUserCannotMutateProductsOrInspectionCriteria() throws Exception {
        var normalUser = user("user_idor").roles("USER");

        mockMvc.perform(post("/api/products").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(normalUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemCode\":\"NEW-01\",\"productName\":\"Test\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/products/" + mfgAProduct.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(normalUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemCode\":\"IDOR-A-001\",\"productName\":\"Hacked\"}"))
                .andExpect(status().isForbidden());

        InspectionGradeCriteriaDto validDto = InspectionGradeCriteriaDto.builder()
                .lookbackDays(30)
                .tightenedDefectCount(2)
                .releaseConsecutivePass(3)
                .reducedConsecutivePass(5)
                .build();

        mockMvc.perform(put("/api/quality-reports/inspection-grade-criteria").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(normalUser)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validDto)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("비로그인 사용자는 /uploads/** 이미지 직접 접근 시 401 Unauthorized 차단")
    void anonymousCannotAccessUploadsImage() throws Exception {
        mockMvc.perform(get("/uploads/pkg_lbl_outbox_idor_test.png"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("제조사 A(ko)는 제조사 B 단건 리소스 및 피드백/타사 파일 접근 시 403 또는 404 차단, 본인 감리/스티커는 200 OK")
    void manufacturerCrossTenantIdorBlockedAndOwnAuditAllowed() throws Exception {
        var mfgA = user("ko_idor").roles("MANUFACTURER");

        // 타사 품목 단건·이력·마스터는 없는 품목과 같이 404
        int prodStatus = mockMvc.perform(get("/api/products/" + mfgBProduct.getId()).with(mfgA))
                .andReturn().getResponse().getStatus();
        assertThat(prodStatus).isIn(403, 404);

        mockMvc.perform(get("/api/products/" + mfgBProduct.getId() + "/history").with(mfgA))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/products/master/" + mfgBProduct.getItemCode()).with(mfgA))
                .andExpect(status().isNotFound());

        // 타사 생산감리 단건
        int auditBStatus = mockMvc.perform(get("/api/production-audits/" + mfgBAudit.getId()).with(mfgA))
                .andReturn().getResponse().getStatus();
        assertThat(auditBStatus).isIn(403, 404);

        // 타사 클레임 단건
        int claimBStatus = mockMvc.perform(get("/api/claims/" + mfgBClaim.getId()).with(mfgA))
                .andReturn().getResponse().getStatus();
        assertThat(claimBStatus).isIn(403, 404, 409);

        // 관리자 피드백 캡처 및 타사 파일 경로
        mockMvc.perform(get("/uploads/feedback/admin_capture.png").with(mfgA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/uploads/글로벌 코스메틱_spec.png").with(mfgA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/uploads/글로벌_코스메틱_spec.png").with(mfgA))
                .andExpect(status().isForbidden());

        // 본인 생산감리 조회 및 채널 스티커 이미지 200 OK
        mockMvc.perform(get("/api/production-audits/" + mfgAAudit.getId()).with(mfgA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/uploads/pkg_lbl_outbox_idor_test.png").with(mfgA))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("P2-4: 원료 크롤러 저장 시 컬럼 길이 초과 문자열이 TEXT 확장으로 절삭 없이 원문 저장됨")
    void regulatoryIngredientTruncatesOversizedFieldsSafely() {
        String longCas = "12345-67-8,".repeat(40); // > 255 chars
        RegulatoryIngredient saved = regulatoryIngredientRepository.saveAndFlush(RegulatoryIngredient.builder()
                .inciName("Test Inci")
                .koreanName("테스트 성분")
                .casNumber(longCas)
                .sourceApi("INGD")
                .krStatus("ALLOWED")
                .build());
        assertThat(saved.getCasNumber()).isEqualTo(longCas);
    }
}
