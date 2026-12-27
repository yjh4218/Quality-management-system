package com.example.ims.controller;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class Batch2DeepLinkAndMasterSpecTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private ApprovalDocTypeRepository docTypeRepository;
    @Autowired private ProductionAuditRepository productionAuditRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private com.example.ims.repository.RoleRepository roleRepository;
    @Autowired private com.example.ims.service.PermissionService permissionService;

    @Test
    @WithMockUser(username = "b2admin", roles = {"ADMIN"})
    void approvalSubmitAndDetailReturnsReferenceAndProdAuditMetadata() throws Exception {
        User admin = userRepository.save(User.builder()
                .username("b2admin")
                .password("encoded")
                .name("Admin")
                .role("ROLE_ADMIN")
                .companyName("TheFounders")
                .enabled(true)
                .build());

        docTypeRepository.findByCode("PROD_AUDIT").orElseGet(() ->
                docTypeRepository.save(ApprovalDocType.builder()
                        .code("PROD_AUDIT")
                        .name("생산감리")
                        .sourceTable("production_audits")
                        .sourceScreen("qualityPhotoAudit")
                        .isActive(true)
                        .build()));

        ProductionAudit rawAudit = new ProductionAudit();
        rawAudit.setItemCode("B2-ITEM-001");
        rawAudit.setProductName("Batch2 Audit Product");
        rawAudit.setManufacturerName("TestManu");
        rawAudit.setProductionDate(LocalDate.now());
        rawAudit.setContainerImages("/uploads/container1.jpg");
        rawAudit.setBoxImages("/uploads/box1.jpg");
        rawAudit.setStatus("SUBMITTED");
        ProductionAudit audit = productionAuditRepository.save(rawAudit);

        User lineApprover = userRepository.save(User.builder().username("b2approver").password("encoded")
                .name("결재자").companyName(admin.getCompanyName()).role("ROLE_QUALITY").enabled(true).build());

        // 마지막 결재자는 생산감리 수정 칸이 있어야 상신할 수 있다.
        // 앞 테스트가 되돌린 역할이 캐시에 남아 있을 수 있어 먼저 비운다
        permissionService.invalidateCache();
        com.example.ims.entity.Role quality = roleRepository.findByRoleKey("ROLE_QUALITY").orElseGet(() ->
                com.example.ims.entity.Role.builder().roleKey("ROLE_QUALITY").displayName("품질").build());
        quality.setAllowedMenus("{\"qualityPhotoAudit\":[\"VIEW\",\"EDIT\"]}");
        roleRepository.saveAndFlush(quality);
        permissionService.invalidateCache();

        Map<String, Object> submitReq = Map.of(
                "docTypeCode", "PROD_AUDIT",
                "sourceRecordId", audit.getId(),
                "referenceType", "PRODUCTION_AUDIT",
                "referenceId", audit.getId(),
                "title", "[생산감리] Batch2 Audit",
                "content", "감리 내용",
                "adhocApproverUserIds", List.of(lineApprover.getId())
        );

        MvcResult res = mockMvc.perform(post("/api/approvals").header("Origin", "https://qms-test.kro.kr")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(submitReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.referenceType").value("PRODUCTION_AUDIT"))
                .andExpect(jsonPath("$.referenceId").value(audit.getId()))
                .andExpect(jsonPath("$.sourceMetadata.itemCode").value("B2-ITEM-001"))
                .andExpect(jsonPath("$.sourceMetadata.containerImages").value("/uploads/container1.jpg"))
                .andReturn();

        JsonNode created = objectMapper.readTree(res.getResponse().getContentAsString());
        long docId = created.get("id").asLong();

        mockMvc.perform(get("/api/approvals/" + docId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.referenceType").value("PRODUCTION_AUDIT"))
                .andExpect(jsonPath("$.referenceId").value(audit.getId()))
                .andExpect(jsonPath("$.sourceMetadata.boxImages").value("/uploads/box1.jpg"));
    }

    @Test
    @WithMockUser(username = "b2admin2", roles = {"ADMIN"})
    void masterCommonSpecsDetectsDriftAndSyncsDerivedProducts() throws Exception {
        userRepository.save(User.builder()
                .username("b2admin2")
                .password("encoded")
                .name("Admin2")
                .role("ROLE_ADMIN")
                .enabled(true)
                .build());

        Dimensions masterDim = new Dimensions();
        masterDim.setWidth(50.0);
        masterDim.setLength(40.0);
        masterDim.setHeight(120.0);

        Product master = productRepository.save(Product.builder()
                .itemCode("MST-100")
                .productName("Master Serum")
                .isMaster(true)
                .active(true)
                .ingredients("Water, Glycerin, Niacinamide")
                .dimensions(masterDim)
                .build());

        Dimensions driftedDim = new Dimensions();
        driftedDim.setWidth(55.0);
        driftedDim.setLength(40.0);
        driftedDim.setHeight(120.0);

        Product derived = productRepository.save(Product.builder()
                .itemCode("DRV-100-AMZ")
                .productName("Master Serum (Amazon)")
                .parentItemCode("MST-100")
                .isMaster(false)
                .active(true)
                .ingredients("Water, Glycerin")
                .dimensions(driftedDim)
                .build());

        MvcResult listRes = mockMvc.perform(get("/api/products/master-common-specs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode groups = objectMapper.readTree(listRes.getResponse().getContentAsString());
        JsonNode targetGroup = null;
        for (JsonNode g : groups) {
            if ("MST-100".equals(g.get("masterItemCode").asText())) {
                targetGroup = g;
                break;
            }
        }
        assertThat(targetGroup).isNotNull();
        assertThat(targetGroup.get("totalDriftCount").asInt()).isEqualTo(1);
        assertThat(targetGroup.get("derivedItems").get(0).get("ingredientMismatch").asBoolean()).isTrue();
        assertThat(targetGroup.get("derivedItems").get(0).get("boxSpecMismatch").asBoolean()).isTrue();

        Map<String, Object> syncReq = Map.of(
                "masterProductId", master.getId(),
                "targetProductIds", List.of(derived.getId()),
                "syncIngredients", true,
                "syncBoxSpec", true
        );

        mockMvc.perform(post("/api/products/master-common-specs/sync").header("Origin", "https://qms-test.kro.kr")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(syncReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1));

        Product refreshed = productRepository.findById(derived.getId()).orElseThrow();
        assertThat(refreshed.getIngredients()).isEqualTo("Water, Glycerin, Niacinamide");
        assertThat(refreshed.getDimensions().getWidth()).isEqualTo(50.0);
    }

    @Test
    @WithMockUser(username = "b2viewer", roles = {"USER"})
    void nonEditorCannotSyncMasterCommonSpecs() throws Exception {
        mockMvc.perform(post("/api/products/master-common-specs/sync").header("Origin", "https://qms-test.kro.kr")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"masterProductId\":1,\"targetProductIds\":[2]}"))
                .andExpect(status().isForbidden());
    }
}
