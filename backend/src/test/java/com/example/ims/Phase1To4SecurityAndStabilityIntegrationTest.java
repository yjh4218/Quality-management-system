package com.example.ims;

import com.example.ims.dto.PackagingSpecFullDto;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class Phase1To4SecurityAndStabilityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private SupplierQualificationRepository supplierQualificationRepository;
    @Autowired private ChangeRequestRepository changeRequestRepository;
    @Autowired private NonConformanceReportRepository nonConformanceReportRepository;
    @Autowired private ControlledDocumentRepository controlledDocumentRepository;
    @Autowired private TrainingCourseRepository trainingCourseRepository;

    private Product testProduct;

    @BeforeEach
    void setUp() {
        userRepository.save(User.builder()
                .username("phase_admin")
                .password("encoded")
                .name("테스트관리자")
                .companyName("더파운더즈")
                .role("ROLE_ADMIN")
                .enabled(true)
                .build());

        Manufacturer mfrA = manufacturerRepository.save(Manufacturer.builder()
                .name("검증제조사A")
                .category("화장품")
                .identificationCode("SEC-MFR-01")
                .manufacturerCode("ERP-MFR-01")
                .active(true)
                .deleted(false)
                .build());

        manufacturerRepository.save(Manufacturer.builder()
                .name("검증제조사B")
                .category("화장품")
                .identificationCode("SEC-MFR-02")
                .manufacturerCode("ERP-MFR-02")
                .active(true)
                .deleted(false)
                .build());

        departmentRepository.save(Department.builder()
                .companyName("더파운더즈")
                .code("HQ-DEV")
                .name("개발품질팀")
                .isActive(true)
                .displayOrder(1)
                .build());

        departmentRepository.save(Department.builder()
                .companyName("검증제조사A")
                .code("MFR-QA")
                .name("제조사품질보증팀")
                .isActive(true)
                .displayOrder(1)
                .build());

        testProduct = productRepository.save(Product.builder()
                .itemCode("PKG-409-TEST")
                .productName("포장사양서 409 검증 품목")
                .manufacturerInfo(mfrA)
                .manufacturer("검증제조사A")
                .isMaster(true)
                .active(true)
                .build());
    }

    @Test
    @DisplayName("비로그인 제조사 목록 401 차단 + 회사 식별코드 인증(verify-company) 및 부서 연동 검증")
    void unauthenticatedManufacturerListBlockedAndVerifyCompanyFlow() throws Exception {
        // 1. 비로그인 전체 제조사 목록 조회 차단
        mockMvc.perform(get("/api/manufacturers"))
                .andExpect(status().isUnauthorized());

        // 2. 유효한 제조사 식별코드 인증 -> 해당 단일 회사명과 등록 부서만 반환
        mockMvc.perform(post("/api/auth/verify-company").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "type", "MANUFACTURER",
                                "companyCode", "SEC-MFR-01"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.companyName").value("검증제조사A"))
                .andExpect(jsonPath("$.data.departments[*].name", hasItem("제조사품질보증팀")))
                .andExpect(jsonPath("$.data.departments[*].name", not(hasItem("개발품질팀"))));

        // 3. 잘못된 식별코드 -> 400 + 존재 여부 미노출 단일 메시지
        mockMvc.perform(post("/api/auth/verify-company").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "type", "MANUFACTURER",
                                "companyCode", "WRONG-CODE-999"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("유효하지 않은 회사 식별코드입니다. 담당자에게 코드를 확인해 주세요."));

        // 4. 본사(HQ) 선택 -> 본사 부서만 반환
        mockMvc.perform(post("/api/auth/verify-company").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("type", "HQ"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.companyName").value("더파운더즈"))
                .andExpect(jsonPath("$.data.departments[*].name", hasItem("개발품질팀")));
    }

    @Test
    @DisplayName("변경관리 400 해소 및 기간 조회 11개 컨트롤러 일괄 200 OK 검증")
    void allElevenDateFilteredControllersReturn200() throws Exception {
        var admin = user("phase_admin").roles("ADMIN");

        mockMvc.perform(get("/api/quality/change-controls/requests")
                        .with(admin)
                        .param("page", "0")
                        .param("size", "100")
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/approvals")
                        .with(admin)
                        .param("tab", "COMPLETED")
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/bug-reports")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/internal-audits")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/mail-histories/all")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ncr")
                        .with(admin)
                        .param("page", "0")
                        .param("size", "50")
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/notifications")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/production-audits")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/quality/inbound")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/traceability/batches")
                        .with(admin)
                        .param("page", "0")
                        .param("size", "50")
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/vigilance")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/recalls")
                        .with(admin)
                        .param("startDate", "2026-09-10")
                        .param("endDate", "2026-12-10"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("포장사양서 구성품 포함 2회 연속 저장 및 엑셀 다운로드 시 409 낙관적 락 자가 충돌 없음")
    void packagingSpecConsecutiveSaveAndExportNo409Conflict() throws Exception {
        var admin = user("phase_admin").roles("ADMIN");

        PackagingSpecification spec = PackagingSpecification.builder()
                .product(testProduct)
                .version(1)
                .outboxQty(40)
                .palletTierQty(10)
                .palletTierCount(4)
                .build();

        PackagingSpecComponent comp = PackagingSpecComponent.builder()
                .bomCode("BOM-409-01")
                .componentName("테스트 단상자")
                .quantity(1)
                .build();

        PackagingSpecRevision rev = PackagingSpecRevision.builder()
                .revisionNo(1)
                .content("초기 등록")
                .build();

        PackagingSpecFullDto firstPayload = PackagingSpecFullDto.builder()
                .spec(spec)
                .components(List.of(comp))
                .revisions(List.of(rev))
                .build();

        MvcResult firstRes = mockMvc.perform(post("/api/packaging-specs/save-full").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spec.id").isNumber())
                .andExpect(jsonPath("$.components[0].id").isNumber())
                .andReturn();

        // 직전 저장 응답의 기존 spec.id 및 component.id를 그대로 다시 담아 2차 연속 저장 -> 409 없이 200 OK
        PackagingSpecFullDto returnedDto = objectMapper.readValue(
                firstRes.getResponse().getContentAsString(),
                PackagingSpecFullDto.class
        );
        returnedDto.getSpec().setProduct(Product.builder().id(testProduct.getId()).build());
        returnedDto.getComponents().get(0).setComponentName("테스트 단상자 수정");

        mockMvc.perform(post("/api/packaging-specs/save-full").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(returnedDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components[0].componentName").value("테스트 단상자 수정"));

        mockMvc.perform(get("/api/packaging-specs/export-excel/{productId}", testProduct.getId())
                        .with(admin))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("공급업체 자격 조회 및 주요 리포지토리 null/빈문자열/일반검색어 3종 lower(bytea) 오류 없이 200 OK")
    void supplierQualificationsAndNullKeywordQueriesReturn200() throws Exception {
        var admin = user("phase_admin").roles("ADMIN");
        var pageable = org.springframework.data.domain.PageRequest.of(0, 50);

        for (String kw : new String[] { null, "", "%test%" }) {
            org.junit.jupiter.api.Assertions.assertNotNull(
                    supplierQualificationRepository.searchQualifications(null, null, null, kw, pageable));
            org.junit.jupiter.api.Assertions.assertNotNull(
                    changeRequestRepository.searchChangeRequests(kw, null, null, null, pageable));
            org.junit.jupiter.api.Assertions.assertNotNull(
                    nonConformanceReportRepository.searchNcrs(kw, null, null, null, null, pageable));
            org.junit.jupiter.api.Assertions.assertNotNull(
                    controlledDocumentRepository.findDocumentsPaged(kw, null, null, null, pageable));
            org.junit.jupiter.api.Assertions.assertNotNull(
                    trainingCourseRepository.searchCourses(null, null, null, kw));
            org.junit.jupiter.api.Assertions.assertNotNull(
                    userRepository.searchUsers(kw, kw, kw, null));
        }

        mockMvc.perform(get("/api/quality/suppliers/qualifications")
                        .with(admin)
                        .param("page", "0")
                        .param("size", "200"))
                .andExpect(status().isOk());
    }
}
