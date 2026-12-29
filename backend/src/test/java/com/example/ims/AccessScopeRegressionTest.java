package com.example.ims;

import com.example.ims.entity.Claim;
import com.example.ims.entity.ProductTestReport;
import com.example.ims.entity.StoredFile;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.MasterPackagingMaterial;
import com.example.ims.entity.CoaRequestLog;
import com.example.ims.entity.MedicalDeviceProduct;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.entity.WmsInboundHistory;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.ProductTestReportRepository;
import com.example.ims.repository.StoredFileRepository;
import com.example.ims.repository.ManufacturerAuditRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.MasterPackagingMaterialRepository;
import com.example.ims.repository.CoaRequestLogRepository;
import com.example.ims.repository.MedicalDeviceProductRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.RoleRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.WmsInboundHistoryRepository;
import com.example.ims.repository.WmsInboundRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 조회·수정 범위: 사내 역할의 화면 권한과 제조사 계정의 자사 범위. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class AccessScopeRegressionTest {

    private static final String MINE = "범위제조A";
    private static final String OTHERS = "범위제조B";
    private static final String VALID_CLAIM = "{\"receiptDate\":\"2026-01-02\",\"country\":\"KR\",\"itemCode\":\"SCOPE-A\","
            + "\"productName\":\"SCOPE-A\",\"manufacturer\":\"범위제조A\"}";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private ProductRepository products;
    @Autowired private PackagingSpecificationRepository specs;
    @Autowired private WmsInboundRepository inbounds;
    @Autowired private WmsInboundHistoryRepository histories;
    @Autowired private MedicalDeviceProductRepository devices;
    @Autowired private CoaRequestLogRepository coaLogs;
    @Autowired private ClaimRepository claims;
    @Autowired private StoredFileRepository storedFiles;
    @Autowired private ProductTestReportRepository testReports;
    @Autowired private com.example.ims.repository.AnnouncementRepository announcements;
    @Autowired private com.example.ims.service.ManufacturerService manufacturerService;
    @Autowired private MasterPackagingMaterialRepository materials;
    @Autowired private ManufacturerRepository manufacturers;
    @Autowired private ManufacturerAuditRepository audits;
    @Autowired private com.example.ims.repository.AuditTemplateRepository auditTemplates;
    @Autowired private com.example.ims.repository.ProductionAuditRepository productionAudits;
    @Autowired private org.springframework.cache.CacheManager cacheManager;
    @Autowired private com.example.ims.service.PermissionService permissions;
    @Autowired private com.example.ims.config.RateLimitFilter rateLimitFilter;

    private Product mine;
    private Product others;
    private PackagingSpecification mySpec;
    private PackagingSpecification otherSpec;
    private WmsInbound myInbound;
    private WmsInbound otherInbound;

    @BeforeEach
    void setUp() {
        // 앞 테스트에서 되돌려진 역할이 캐시에 남지 않게 한다.
        cacheManager.getCache("roles").clear();
        permissions.invalidateCache();
        // 업로드 분당 한도는 시험끼리 공유되므로 시험마다 비운다.
        ((com.github.benmanes.caffeine.cache.Cache<?, ?>) org.springframework.test.util.ReflectionTestUtils
                .getField(rateLimitFilter, "buckets")).invalidateAll();
        // 관리 화면 조회 권한 (V180 의 품질 담당자 기본 메뉴)
        role("ROLE_QUALITY", java.util.stream.Stream.of("capaManagement", "changeControl", "complaintSafetyManagement",
                        "designControls", "facilityManagement", "internalAuditManagement", "officialRecords",
                        "riskManagement", "supplierManagement", "traceabilityManagement", "trainingManagement",
                        "vigilanceRecallManagement", "products", "medicalDevices", "qualityPhotoAudit", "quality", "claims")
                .map(menu -> "\"" + menu + "\":" + (menu.equals("claims") ? "[\"VIEW\",\"EDIT\",\"SEND_MAIL\",\"EXPORT\"]"
                        : menu.equals("quality") ? "[\"VIEW\",\"EDIT\",\"APPROVE\"]"
                        : menu.equals("products") || menu.equals("qualityPhotoAudit") ? "[\"VIEW\",\"EDIT\"]" : "[\"VIEW\"]"))
                .collect(java.util.stream.Collectors.joining(",", "{", "}")));
        // 대시보드 조회 칸 (V180 의 제조사 기본 메뉴)
        role("ROLE_MANUFACTURER", "{\"dashboard\":[\"VIEW\"],\"products\":[\"VIEW\",\"EXPORT\"],\"medicalDevices\":[\"VIEW\"],\"qualityPhotoAudit\":[\"VIEW\"],"
                + "\"quality\":[\"VIEW\",\"EDIT\"],\"claims\":[\"VIEW\",\"EDIT\",\"EXPORT\"]}");
        functions("ROLE_MANUFACTURER", "[\"VIEW_CHANGE_HISTORY\",\"PRODUCT_PACKAGING_VIEW\",\"MANUFACTURER_SCORECARD_VIEW\"]");
        functions("ROLE_QUALITY", "[\"VIEW_CHANGE_HISTORY\",\"PRODUCT_PACKAGING_VIEW\"]");
        role("ROLE_SCOPE_VIEW", "{\"products\":[\"VIEW\"],\"quality\":[\"VIEW\"]}");
        role("ROLE_SCOPE_NONE", "{\"dashboard\":[\"VIEW\"]}");
        functions("ROLE_SCOPE_VIEW", "[\"PRODUCT_PACKAGING_VIEW\"]");
        account("scope_viewer", "ROLE_SCOPE_VIEW", null);
        account("scope_none", "ROLE_SCOPE_NONE", null);
        account("scope_quality", "ROLE_QUALITY", null);
        account("scope_plain", "ROLE_USER", null);
        account("scope_mfr", "ROLE_MANUFACTURER", MINE);
        account("scope_mfr_blank", "ROLE_MANUFACTURER", null);

        mine = product("SCOPE-A", MINE);
        others = product("SCOPE-B", OTHERS);
        mySpec = specs.save(PackagingSpecification.builder().product(mine).version(1).build());
        otherSpec = specs.save(PackagingSpecification.builder().product(others).version(1).build());
        myInbound = inbound("SCOPE-A", MINE);
        otherInbound = inbound("SCOPE-B", OTHERS);
    }

    // ---- 클레임 메일 ----

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "QUALITY", "QUALITY_TEAM", "RESPONSIBLE_SALES"})
    @DisplayName("클레임 메일 미리보기·발송: 허용 역할은 권한 검사를 통과한다")
    void claimMailAllowed(String role) throws Exception {
        assertThat(status(get("/api/claims/999999/email-preview?templateCode=NONE"), "scope_quality", role)).isNotEqualTo(403);
        assertThat(status(mailRequest(), "scope_quality", role)).isNotEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SALES", "USER", "MANUFACTURER", "DEVICE"})
    @DisplayName("클레임 메일 미리보기·발송: 그 밖의 역할은 거부한다")
    void claimMailDenied(String role) throws Exception {
        assertThat(status(get("/api/claims/999999/email-preview?templateCode=NONE"), "scope_viewer", role)).isEqualTo(403);
        assertThat(status(mailRequest(), "scope_viewer", role)).isEqualTo(403);
    }

    private MockHttpServletRequestBuilder mailRequest() {
        return post("/api/claims/999999/send-email").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    // ---- 관리 화면 API 의 고정 역할 ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/capa/kpis", "/api/quality/change-controls/requests", "/api/complaints/safety/kpis",
            "/api/quality/design-controls/projects", "/api/facilities/kpi", "/api/internal-audits/kpi",
            "/api/official-records/kpi", "/api/quality/risks", "/api/quality/suppliers/qualifications",
            "/api/traceability/kpis", "/api/training/courses", "/api/vigilance-recall/kpi"})
    @DisplayName("일반 사용자 역할만으로는 관리 화면 API 를 쓸 수 없고 품질 담당자는 쓴다")
    void plainUserIsNotAFixedRole(String url) throws Exception {
        assertThat(status(get(url), "scope_plain", "USER")).isEqualTo(403);
        assertThat(status(get(url), "scope_quality", "QUALITY")).isEqualTo(200);
    }

    @Test
    @DisplayName("일반 사용자 역할만으로는 클레임을 등록·수정·사진 업로드할 수 없다")
    void plainUserCannotWriteClaims() throws Exception {
        assertThat(status(post("/api/claims").contentType(MediaType.APPLICATION_JSON).content(VALID_CLAIM),
                "scope_plain", "USER")).isEqualTo(403);
        assertThat(status(put("/api/claims/999999").contentType(MediaType.APPLICATION_JSON).content(VALID_CLAIM),
                "scope_plain", "USER")).isEqualTo(403);
        assertThat(status(multipart("/api/claims/upload-photo")
                .file(new MockMultipartFile("file", "a.png", "image/png", new byte[] {1})),
                "scope_plain", "USER")).isEqualTo(403);
    }

    // ---- 포장사양서·라벨 조회 ----

    private List<String> urls(Product product, PackagingSpecification spec, WmsInbound inbound) {
        return List.of(
                "/api/packaging-specs/product-info/" + product.getItemCode(),
                "/api/packaging-specs/master-copy/" + product.getItemCode(),
                "/api/packaging-specs/" + spec.getId() + "/method-images",
                "/api/quality/inbound/" + inbound.getId() + "/label-info");
    }

    @Test
    @DisplayName("사내 역할: 화면 조회 권한이 있으면 조회한다")
    void internalWithMenuCanView() throws Exception {
        for (String url : urls(mine, mySpec, myInbound)) {
            assertThat(status(get(url), "scope_viewer", "SCOPE_VIEW")).as(url).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("사내 역할: 화면 조회 권한이 없으면 거부한다")
    void internalWithoutMenuIsDenied() throws Exception {
        for (String url : urls(mine, mySpec, myInbound)) {
            assertThat(status(get(url), "scope_none", "SCOPE_NONE")).as(url).isEqualTo(403);
        }
    }

    @Test
    @DisplayName("제조사: 자사 건은 조회한다")
    void manufacturerCanViewOwn() throws Exception {
        for (String url : urls(mine, mySpec, myInbound)) {
            assertThat(status(get(url), "scope_mfr", "MANUFACTURER")).as(url).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("제조사: 자사가 아닌 건은 없는 건과 같게 응답한다")
    void manufacturerCannotViewOthers() throws Exception {
        for (String url : urls(others, otherSpec, otherInbound)) {
            assertThat(status(get(url), "scope_mfr", "MANUFACTURER")).as(url).isEqualTo(404);
        }
        for (String url : List.of("/api/packaging-specs/product-info/SCOPE-NONE",
                "/api/packaging-specs/master-copy/SCOPE-NONE",
                "/api/packaging-specs/999999/method-images",
                "/api/quality/inbound/999999/label-info")) {
            assertThat(status(get(url), "scope_mfr", "MANUFACTURER")).as(url).isEqualTo(404);
        }
        for (String url : urls(mine, mySpec, myInbound)) {
            assertThat(status(get(url), "scope_mfr_blank", "MANUFACTURER")).as(url).isEqualTo(404);
        }
    }

    // ---- 생산감리 포장 기준 ----

    @Test
    @DisplayName("생산감리 포장 기준: 고정 역할은 조회하고, 제조사는 자사 공개 품목만 조회한다")
    void packagingContextScope() throws Exception {
        String base = "/api/production-audits/packaging-context/";
        assertThat(status(get(base + "SCOPE-B"), "scope_quality", "QUALITY")).isEqualTo(200);
        assertThat(status(get(base + "SCOPE-B"), "scope_viewer", "USER")).isEqualTo(403);
        assertThat(status(get(base + "SCOPE-A"), "scope_mfr", "MANUFACTURER")).isEqualTo(404);
        mine.setPhotoAuditDisclosed(true);
        products.save(mine);
        assertThat(status(get(base + "SCOPE-A"), "scope_mfr", "MANUFACTURER")).isEqualTo(200);
        assertThat(status(get(base + "SCOPE-B"), "scope_mfr", "MANUFACTURER")).isEqualTo(404);
        assertThat(status(get(base + "SCOPE-NONE"), "scope_mfr", "MANUFACTURER")).isEqualTo(404);
    }

    // ---- 입고 수정 ----

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("제조사 저장: 제조사 입력 항목만 반영하고 이력에도 그 항목만 남긴다")
    void manufacturerUpdatesOwnFieldsOnly(boolean batch) throws Exception {
        Long company = manufacturers.save(Manufacturer.builder().name(MINE).build()).getId();
        storedFile("coa.pdf", "coa.pdf", company);
        storedFile("coa-en.pdf", "coa-en.pdf", company);
        assertThat(update(batch, changed(myInbound), "scope_mfr", "MANUFACTURER")).isEqualTo(200);

        WmsInbound saved = inbounds.findById(myInbound.getId()).orElseThrow();
        assertThat(saved.getSpecificGravity()).isEqualTo(1.05);
        assertThat(saved.getCoaDecisionDate()).isEqualTo("2026-01-02");
        assertThat(saved.getTestReportNumbers()).isEqualTo("TR-1");
        assertThat(saved.getMfrRemarks()).isEqualTo("제조사 비고");
        assertThat(saved.getRemark()).isEqualTo("비고");
        assertThat(saved.getCoaFileUrl()).isEqualTo("/uploads/coa.pdf");
        assertThat(saved.getCoaFileUrlEng()).isEqualTo("/uploads/coa-en.pdf");

        assertThat(saved.getItemCode()).isEqualTo("SCOPE-A");
        assertThat(saved.getManufacturer()).isEqualTo(MINE);
        assertThat(saved.getQuantity()).isEqualTo(100);
        assertThat(saved.getLotNumber()).isEqualTo("LOT-1");
        assertThat(saved.getOverallStatus()).isEqualTo(WmsInbound.OverallStatus.STEP1_WAITING);
        assertThat(saved.getInboundInspectionStatus()).isEqualTo("검사 대기");
        assertThat(saved.getInboundInspectionResult()).isEqualTo("판정 중");
        assertThat(saved.getControlSampleStatus()).isEqualTo("검사 대기");
        assertThat(saved.getFinalInspectionResult()).isEqualTo("판정 중");
        assertThat(saved.getQualityDecisionDate()).isNull();

        assertThat(histories.findByWmsInboundIdOrderByModifiedAtDesc(myInbound.getId()))
                .extracting(WmsInboundHistory::getFieldName)
                .containsExactlyInAnyOrder("specificGravity", "coaDecisionDate", "testReportNumbers",
                        "mfrRemarks", "remark", "coaFileUrl", "coaFileUrlEng");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("제조사 저장: 자사가 아닌 입고 건은 거부한다")
    void manufacturerCannotUpdateOthers(boolean batch) throws Exception {
        assertThat(update(batch, changed(otherInbound), "scope_mfr", "MANUFACTURER")).isGreaterThanOrEqualTo(400);
        assertThat(inbounds.findById(otherInbound.getId()).orElseThrow().getMfrRemarks()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("회사명이 없는 제조사 계정은 제조사명이 없는 입고 건을 수정할 수 없다")
    void blankCompanyCannotUpdateBlankManufacturer(boolean batch) throws Exception {
        WmsInbound blank = inbound("SCOPE-C", "");

        assertThat(update(batch, changed(blank), "scope_mfr_blank", "MANUFACTURER")).isGreaterThanOrEqualTo(400);
        assertThat(inbounds.findById(blank.getId()).orElseThrow().getMfrRemarks()).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("사내 사용자 저장은 기존대로 모든 항목을 반영한다")
    void internalUpdatesAllFields(boolean batch) throws Exception {
        assertThat(update(batch, changed(myInbound), "scope_quality", "QUALITY")).isEqualTo(200);

        WmsInbound saved = inbounds.findById(myInbound.getId()).orElseThrow();
        assertThat(saved.getQuantity()).isEqualTo(999);
        assertThat(saved.getManufacturer()).isEqualTo(OTHERS);
        assertThat(saved.getInboundInspectionResult()).isEqualTo("적합");
        assertThat(saved.getMfrRemarks()).isEqualTo("제조사 비고");
    }

    /** 화면처럼 행 전체를 보내되 모든 항목을 바꾼 값 */
    private WmsInbound changed(WmsInbound row) {
        return WmsInbound.builder().id(row.getId()).grnNumber(row.getGrnNumber()).inboundDate(row.getInboundDate())
                .itemCode("CHANGED").productName("CHANGED").manufacturer(OTHERS).quantity(999).lotNumber("CHANGED")
                .expirationDate("2030-01-01").mfgDate("2025-01-01")
                .overallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE)
                .inboundInspectionStatus("검사 완료").inboundInspectionResult("적합")
                .controlSampleStatus("검사 완료").finalInspectionResult("적합").qualityDecisionDate("2026-01-01")
                .controlSampleRemarks("CHANGED").finalInspectionRemarks("CHANGED")
                .specificGravity(1.05).coaDecisionDate("2026-01-02").testReportNumbers("TR-1")
                .mfrRemarks("제조사 비고").remark("비고")
                .coaFileUrl("/uploads/coa.pdf").coaFileUrlEng("/uploads/coa-en.pdf")
                .build();
    }

    private int update(boolean batch, WmsInbound payload, String username, String role) throws Exception {
        MockHttpServletRequestBuilder request = batch
                ? put("/api/quality/inbound/batch").content(objectMapper.writeValueAsString(List.of(payload)))
                : put("/api/quality/inbound/" + payload.getId()).content(objectMapper.writeValueAsString(payload));
        return status(request.contentType(MediaType.APPLICATION_JSON), username, role);
    }

    private int status(MockHttpServletRequestBuilder request, String username, String role) throws Exception {
        return mockMvc.perform(request.with(user(username).roles(role)).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse().getStatus();
    }

    // ---- 제조사가 수정할 수 있는 클레임 항목 ----

    /** 화면이 보내는 것처럼 모든 항목을 채워 저장한다. */
    private com.fasterxml.jackson.databind.node.ObjectNode editedClaim(Claim claim) {
        var body = objectMapper.createObjectNode();
        body.put("version", claim.getVersion() == null ? 0 : claim.getVersion());
        body.put("receiptDate", "2026-03-03").put("country", "US").put("itemCode", "SCOPE-B")
                .put("productName", "바뀐 제품").put("manufacturer", OTHERS).put("lotNumber", "LOT-X")
                .put("claimContent", "바뀐 내용").put("qualityReceivedReturnedProduct", "수령")
                .put("qualityReceivedDate", "2026-03-04").put("qualityRemarks", "바뀐 품질 비고")
                .put("qualityStatus", "4. 클레임 종결").put("sharedWithManufacturer", false)
                .put("mfrStatus", "2. 원인분석").put("mfrRootCauseAnalysis", "원인")
                .put("mfrPreventativeAction", "대책").put("mfrRecallStatus", "회수")
                .put("mfrRecallDate", "2026-03-05").put("mfrTerminationDate", "2026-03-06")
                .put("mfrRemarks", "제조사 비고").put("manufacturerResponsePdf", "");
        return body;
    }

    private Claim save(Claim claim, String username, String role) throws Exception {
        assertThat(status(put("/api/claims/" + claim.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(editedClaim(claim).toString()), username, role)).isEqualTo(200);
        return claims.findById(claim.getId()).orElseThrow();
    }

    @Test
    @DisplayName("제조사: 클레임은 제조사 항목만 저장되고 나머지는 유지된다")
    void manufacturerUpdatesOnlyOwnClaimFields() throws Exception {
        Claim saved = save(claim(true), "scope_mfr", "MANUFACTURER");

        assertThat(saved.getReceiptDate()).isEqualTo(java.time.LocalDate.of(2026, 1, 2));
        assertThat(saved.getCountry()).isEqualTo("KR");
        assertThat(saved.getItemCode()).isEqualTo("SCOPE-A");
        assertThat(saved.getManufacturer()).isEqualTo(MINE);
        assertThat(saved.getLotNumber()).isNull();
        assertThat(saved.getQualityReceivedReturnedProduct()).isEqualTo("미수령");
        assertThat(saved.getQualityReceivedDate()).isNull();
        assertThat(saved.getQualityRemarks()).isNull();
        assertThat(saved.isSharedWithManufacturer()).isTrue();

        assertThat(saved.getMfrStatus()).isEqualTo("2. 원인분석");
        assertThat(saved.getMfrRootCauseAnalysis()).isEqualTo("원인");
        assertThat(saved.getMfrPreventativeAction()).isEqualTo("대책");
        assertThat(saved.getMfrRecallStatus()).isEqualTo("회수");
        assertThat(saved.getMfrRecallDate()).isEqualTo(java.time.LocalDate.of(2026, 3, 5));
        assertThat(saved.getMfrTerminationDate()).isEqualTo(java.time.LocalDate.of(2026, 3, 6));
        assertThat(saved.getMfrRemarks()).isEqualTo("제조사 비고");
    }

    @Test
    @DisplayName("사내 품질 담당자: 클레임의 접수·품질 항목을 그대로 수정한다")
    void internalUpdatesClaimFields() throws Exception {
        Claim saved = save(claim(true), "scope_quality", "QUALITY");

        assertThat(saved.getCountry()).isEqualTo("US");
        assertThat(saved.getQualityReceivedReturnedProduct()).isEqualTo("수령");
        assertThat(saved.getQualityRemarks()).isEqualTo("바뀐 품질 비고");
    }

    @Test
    @DisplayName("제조사: 오래된 버전으로는 저장할 수 없다")
    void manufacturerStaleVersionRejected() throws Exception {
        Claim claim = claim(true);
        var body = editedClaim(claim).put("version", 99);
        assertThat(status(put("/api/claims/" + claim.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(body.toString()), "scope_mfr", "MANUFACTURER")).isEqualTo(409);
    }

    // ---- 올린 파일의 원래 이름 ----

    private com.fasterxml.jackson.databind.JsonNode names(List<String> urls, String username, String role) throws Exception {
        var response = mockMvc.perform(post("/api/attachments/names").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("urls", urls)))
                        .with(user(username).roles(role)).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return objectMapper.readTree(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("원래 이름: 한글·공백·괄호가 업로드·조회·내려받기에서 그대로이고 같은 이름도 덮어쓰지 않는다")
    void originalNameKept() throws Exception {
        company(MINE);
        String name = "성적서 (최종) v2.pdf";

        String first = uploadCoa(name, "scope_mfr").getContentAsString();
        String second = uploadCoa(name, "scope_mfr").getContentAsString();

        assertThat(second).isNotEqualTo(first);
        var result = names(List.of(first, second), "scope_mfr", "MANUFACTURER");
        assertThat(result.get(first).asText()).isEqualTo(name);
        assertThat(result.get(second).asText()).isEqualTo(name);
        String disposition = mockMvc.perform(get("/uploads/{path}", first.substring("/uploads/".length()))
                        .with(user("scope_quality").roles("QUALITY")))
                .andReturn().getResponse().getHeader("Content-Disposition");
        assertThat(disposition).startsWith("inline").contains("filename*=UTF-8''"
                + java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"));
    }

    @Test
    @DisplayName("원래 이름: 제조사에게는 열람할 수 있는 파일만 주고, 이름이 없는 파일은 뺀다")
    void originalNameScope() throws Exception {
        storedFile("mine.pdf", "우리 파일.pdf", company(MINE).getId());
        storedFile("theirs.pdf", "다른 파일.pdf", company(OTHERS).getId());
        storedFile("old.pdf", "old.pdf", null);
        List<String> urls = List.of("/uploads/mine.pdf", "/uploads/theirs.pdf", "/uploads/old.pdf", "/uploads/none.pdf");

        assertThat(names(urls, "scope_mfr", "MANUFACTURER").fieldNames()).toIterable()
                .containsExactly("/uploads/mine.pdf");
        assertThat(names(urls, "scope_quality", "QUALITY").fieldNames()).toIterable()
                .containsExactlyInAnyOrder("/uploads/mine.pdf", "/uploads/theirs.pdf");
    }

    @Test
    @DisplayName("원래 이름: 비로그인과 한도를 넘는 요청은 거부한다")
    void originalNameLimits() throws Exception {
        assertThat(mockMvc.perform(post("/api/attachments/names").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"urls\":[]}").with(csrf()).header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
        var many = java.util.Collections.nCopies(101, "/uploads/a.pdf");
        assertThat(status(post("/api/attachments/names").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("urls", many))), "scope_quality", "QUALITY"))
                .isEqualTo(400);
    }

    @Test
    @DisplayName("사내 등록: 시험성적서와 제출 서류 이력은 저장된 원래 이름을 쓴다")
    void registrationUsesStoredName() throws Exception {
        storedFile("r.pdf", "원본.pdf", null);

        assertThat(addReport(mine.getId(), "/uploads/r.pdf", "scope_quality", "QUALITY")).isEqualTo(200);
        assertThat(testReports.findByProductIdAndIsDeletedFalse(mine.getId()))
                .extracting(ProductTestReport::getFileName).containsExactly("원본.pdf");

        Manufacturer company = company(MINE);
        company.getFiles().add(com.example.ims.entity.ManufacturerFile.builder().filePath("/uploads/r.pdf")
                .fileName("다른 이름.pdf").category("OTHER").manufacturer(company).build());
        assertThat(manufacturerService.save(company, "scope_quality").getFiles())
                .extracting(com.example.ims.entity.ManufacturerFile::getFileName).containsExactly("원본.pdf");
    }

    // ---- 공지 조회의 제조사 범위 ----

    private Long notice(String title, String targetType, String targetManufacturer) {
        return announcements.save(com.example.ims.entity.Announcement.builder().announcementNumber("T-" + title)
                .title(title).content("내용").targetType(targetType).targetManufacturer(targetManufacturer)
                .createdByUsername("scope_quality").build()).getId();
    }

    private List<String> noticeTitles(String url, String username, String role) throws Exception {
        var response = mockMvc.perform(get(url).with(user(username).roles(role))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        var body = objectMapper.readTree(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        return body.findValuesAsText("title").stream().filter(title -> title.startsWith("N-")).toList();
    }

    private void noticeData() {
        role("ROLE_MANUFACTURER_ANN", "{\"announcements\":[\"VIEW\"],\"ANNOUNCEMENT_ALL_VIEW\":[\"VIEW\"]}");
        role("ROLE_ANN_STAFF", "{\"announcements\":[\"VIEW\"]}");
        account("ann_mfr", "ROLE_MANUFACTURER_ANN", "(주) " + MINE);
        account("ann_mfr_blank", "ROLE_MANUFACTURER_ANN", null);
        account("ann_staff", "ROLE_ANN_STAFF", null);
        notice("N-all", "ALL", null);
        notice("N-mine", "MANUFACTURER", MINE);
        notice("N-theirs", "MANUFACTURER", OTHERS);
    }

    @Test
    @DisplayName("공지: 제조사는 목록과 대시보드에서 전체 대상과 자사 대상만 본다")
    void manufacturerSeesOwnNotices() throws Exception {
        noticeData();

        for (String url : List.of("/api/announcements", "/api/announcements/active")) {
            assertThat(noticeTitles(url, "ann_mfr", "MANUFACTURER_ANN"))
                    .containsExactlyInAnyOrder("N-all", "N-mine");
            assertThat(noticeTitles(url, "ann_mfr_blank", "MANUFACTURER_ANN")).containsExactly("N-all");
        }
        assertThat(noticeTitles("/api/announcements", "ann_staff", "ANN_STAFF"))
                .containsExactlyInAnyOrder("N-all", "N-mine", "N-theirs");
    }

    @Test
    @DisplayName("공지: 수신자 목록과 미리보기는 사내 역할만 조회한다")
    void recipientsAreInternalOnly() throws Exception {
        noticeData();
        Long id = notice("N-target", "MANUFACTURER", MINE);
        String draft = "{\"title\":\"t\",\"content\":\"c\",\"targetType\":\"ALL\"}";

        assertThat(status(get("/api/announcements/{id}/recipients", id), "ann_mfr", "MANUFACTURER_ANN")).isEqualTo(403);
        assertThat(status(post("/api/announcements/preview-recipients").contentType(MediaType.APPLICATION_JSON)
                .content(draft), "ann_mfr", "MANUFACTURER_ANN")).isEqualTo(403);
        assertThat(status(get("/api/announcements/{id}/recipients", id), "ann_staff", "ANN_STAFF")).isEqualTo(200);
        assertThat(status(post("/api/announcements/preview-recipients").contentType(MediaType.APPLICATION_JSON)
                .content(draft), "ann_staff", "ANN_STAFF")).isEqualTo(200);
    }

    // ---- 제조사 담당자 목록 ----

    private int departments(String companyName, String username, String role) throws Exception {
        return status(get("/api/manufacturers/departments").param("companyName", companyName), username, role);
    }

    @Test
    @DisplayName("담당자 목록: 제조사는 자사 회사명 전체 일치만, 사내는 모두 조회한다")
    void companyDepartmentsScope() throws Exception {
        assertThat(departments(MINE, "scope_mfr", "MANUFACTURER")).isEqualTo(200);
        assertThat(departments("(주) " + MINE, "scope_mfr", "MANUFACTURER")).isEqualTo(200);
        for (String name : List.of(OTHERS, MINE + "트레이딩", "범위", "")) {
            assertThat(departments(name, "scope_mfr", "MANUFACTURER")).as(name).isEqualTo(403);
        }
        assertThat(departments(MINE, "scope_mfr_blank", "MANUFACTURER")).isEqualTo(403);
        assertThat(departments(OTHERS, "scope_quality", "QUALITY")).isEqualTo(200);
    }

    @Test
    @DisplayName("제조사: 회사명 칸이 비어도 연결된 제조사의 클레임에 회신한다")
    void linkedManufacturerRepliesWithoutCompanyName() throws Exception {
        User account = users.findByUsername("scope_mfr_blank").orElseThrow();
        account.setManufacturer(company(MINE));
        users.save(account);

        Claim saved = save(claim(true), "scope_mfr_blank", "MANUFACTURER");

        assertThat(saved.getMfrRemarks()).isEqualTo("제조사 비고");
    }

    // ---- 공개 여부·클레임 조회·대시보드·토큰 업로드 ----

    @Autowired private com.example.ims.repository.DocumentRequirementRepository requirements;
    @Autowired private com.example.ims.repository.DocumentRequirementHistoryRepository requirementHistories;

    private int disclose(boolean value, String username, String role) throws Exception {
        return status(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/production-audits/pending/SCOPE-A/disclosure")
                .contentType(MediaType.APPLICATION_JSON).content("{\"isDisclosed\":" + value + "}"), username, role);
    }

    @Test
    @DisplayName("감리 공개 여부는 공개 관리 권한이 있어야 바꾼다")
    void disclosureNeedsPermission() throws Exception {
        // 역할 시드의 기본 권한과 무관하게 권한이 없는 상태에서 시작한다.
        qualityPermissions("[]");
        boolean current = products.findByItemCode("SCOPE-A").orElseThrow().isPhotoAuditDisclosed();

        assertThat(disclose(current, "scope_quality", "QUALITY")).isEqualTo(403);
        assertThat(disclose(!current, "scope_quality", "QUALITY")).isEqualTo(403);
        assertThat(products.findByItemCode("SCOPE-A").orElseThrow().isPhotoAuditDisclosed()).isEqualTo(current);

        qualityPermissions("[\"AUDIT_DISCLOSE_MANAGE\"]");
        assertThat(disclose(!current, "scope_quality", "QUALITY")).isEqualTo(200);
    }

    private void qualityPermissions(String permissionsJson) {
        cacheManager.getCache("roles").clear();
        Role quality = roles.findByRoleKey("ROLE_QUALITY").orElseThrow();
        quality.setAllowedPermissions(permissionsJson);
        roles.save(quality);
        cacheManager.getCache("roles").clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/claims", "/api/claims/paged", "/api/claims/dashboard"})
    @DisplayName("클레임 조회는 클레임 계열 메뉴 조회 권한이 필요하다")
    void claimReadNeedsMenu(String url) throws Exception {
        assertThat(status(get(url), "scope_quality", "QUALITY")).isEqualTo(200);
        assertThat(status(get(url), "scope_mfr", "MANUFACTURER")).isEqualTo(200);
        assertThat(status(get(url), "scope_none", "SCOPE_NONE")).isEqualTo(403);
        assertThat(status(get(url), "scope_plain", "USER")).isEqualTo(403);
        Long id = claim(true).getId();
        assertThat(status(get("/api/claims/" + id), "scope_quality", "QUALITY")).isEqualTo(200);
        assertThat(status(get("/api/claims/" + id), "scope_none", "SCOPE_NONE")).isEqualTo(403);
    }

    @Test
    @DisplayName("제조사 대시보드의 클레임은 공개된 것만 센다")
    void manufacturerDashboardShowsSharedClaims() throws Exception {
        claims.save(Claim.builder().receiptDate(java.time.LocalDate.now()).country("KR").itemCode("SCOPE-A")
                .productName("공개").manufacturer(MINE).sharedWithManufacturer(true).build());
        claims.save(Claim.builder().receiptDate(java.time.LocalDate.now()).country("KR").itemCode("SCOPE-A")
                .productName("비공개").manufacturer(MINE).sharedWithManufacturer(false).build());

        String stats = mockMvc.perform(get("/api/dashboard/stats").with(user("scope_mfr").roles("MANUFACTURER")))
                .andReturn().getResponse().getContentAsString();
        String main = mockMvc.perform(get("/api/dashboard").with(user("scope_mfr").roles("MANUFACTURER")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        assertThat(objectMapper.readTree(stats).get("claimCountThisMonth").asLong()).isEqualTo(1);
        assertThat(objectMapper.readTree(main).get("recentClaims")).hasSize(1);
    }

    @Test
    @DisplayName("토큰 업로드는 함께 보낸 파일을 저장해 연결한다")
    void tokenUploadLinksUploadedFile() throws Exception {
        Long company = company(MINE).getId();
        var requirement = requirements.save(com.example.ims.entity.DocumentRequirement.builder()
                .manufacturerId(company).documentEnumType(com.example.ims.entity.DocumentEnumType.values()[0]).build());
        requirement.setSecurityToken("scope-token");
        requirement.setTokenExpiresAt(java.time.LocalDateTime.now().plusDays(1));
        requirements.save(requirement);

        int response = mockMvc.perform(multipart("/api/document-requests/vendor-upload")
                        .file(new MockMultipartFile("file", "제출 서류.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                        .param("token", "scope-token").param("fileUrl", "/uploads/other.pdf")
                        .param("fileName", "other.pdf"))
                .andReturn().getResponse().getStatus();

        assertThat(response).isEqualTo(200);
        var history = requirementHistories.findByRequirementIdOrderByUploadedAtDesc(requirement.getId()).get(0);
        assertThat(history.getFileName()).isEqualTo("제출 서류.pdf");
        StoredFile stored = storedFiles.findById(history.getFileUrl().substring("/uploads/".length())).orElseThrow();
        assertThat(stored.getManufacturerId()).isEqualTo(company);
    }

    // ---- 제조사의 파일 연결 ----

    private Manufacturer company(String name) {
        return manufacturers.save(Manufacturer.builder().name(name).build());
    }

    private void storedFile(String path, String name, Long ownerId) {
        storedFiles.save(StoredFile.builder().filePath(path).fileName(name).contentType("application/pdf")
                .fileSize(1L).fileData(new byte[] {1}).manufacturerId(ownerId).build());
    }

    private org.springframework.mock.web.MockHttpServletResponse uploadCoa(String name, String username) throws Exception {
        return mockMvc.perform(multipart("/api/quality/inbound/upload-coa")
                        .file(new MockMultipartFile("file", name, "application/pdf", "%PDF-1.4".getBytes()))
                        .with(user(username).roles("MANUFACTURER")).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse();
    }

    private int saveCoa(String urls, String username) throws Exception {
        WmsInbound row = inbounds.findById(myInbound.getId()).orElseThrow();
        WmsInbound payload = WmsInbound.builder().id(row.getId()).coaFileUrl(urls).build();
        return update(false, payload, username, "MANUFACTURER");
    }

    private String coaUrls() {
        return inbounds.findById(myInbound.getId()).orElseThrow().getCoaFileUrl();
    }

    @Test
    @DisplayName("제조사: 성적서를 올리면 바로 소유가 기록되고 그대로 저장·열람할 수 있다")
    void manufacturerUploadsAndSavesCoa() throws Exception {
        Long company = company("(주) " + MINE).getId();

        var response = uploadCoa("성적서 (1차).pdf", "scope_mfr");

        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        String url = response.getContentAsString();
        StoredFile stored = storedFiles.findById(url.substring("/uploads/".length())).orElseThrow();
        assertThat(stored.getManufacturerId()).isEqualTo(company);
        assertThat(stored.getFileName()).isEqualTo("성적서 (1차).pdf");
        assertThat(saveCoa(url, "scope_mfr")).isEqualTo(200);
        assertThat(coaUrls()).isEqualTo(url);
        assertThat(mockMvc.perform(get("/uploads/{name}", stored.getFilePath())
                .with(user("scope_mfr").roles("MANUFACTURER"))).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("제조사: 회사가 하나로 정해지지 않으면 업로드를 거부하고 안내한다")
    void uploadNeedsOneCompany() throws Exception {
        String name = "upload-" + java.util.UUID.randomUUID() + ".pdf";
        var none = uploadCoa(name, "scope_mfr");
        company(MINE);
        company("(주) " + MINE);
        var two = uploadCoa(name, "scope_mfr");

        for (var response : List.of(none, two)) {
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("담당자에게 문의");
        }
        assertThat(storedFiles.findAll()).extracting(StoredFile::getFileName).doesNotContain(name);
    }

    @Test
    @DisplayName("제조사: 입고 성적서에는 기존 주소와 자사가 올린 파일만 연결한다")
    void manufacturerLinksOnlyOwnFiles() throws Exception {
        Long company = company(MINE).getId();
        Long other = company(OTHERS).getId();
        storedFile("mine.pdf", "mine.pdf", company);
        storedFile("theirs.pdf", "theirs.pdf", other);
        storedFile("unowned.pdf", "unowned.pdf", null);
        String kept = "/uploads/coa.pdf";
        myInbound.setCoaFileUrl(kept);
        inbounds.save(myInbound);

        for (String url : List.of("/uploads/theirs.pdf", "/uploads/unowned.pdf", "/uploads/none.pdf",
                "https://files.example/uploads/mine.pdf", "mine.pdf")) {
            assertThat(saveCoa(kept + "," + url, "scope_mfr")).as(url).isGreaterThanOrEqualTo(400);
            assertThat(coaUrls()).as(url).isEqualTo(kept);
        }
        assertThat(saveCoa(kept + ",/uploads/mine.pdf", "scope_mfr")).isEqualTo(200);
        assertThat(saveCoa("/uploads/mine.pdf", "scope_mfr")).isEqualTo(200);
        assertThat(saveCoa("", "scope_mfr")).isEqualTo(200);
    }

    private int addReport(Long productId, String path, String username, String role) throws Exception {
        var body = objectMapper.createObjectNode().put("reportName", "성적서").put("fileName", "다른 이름.pdf")
                .put("filePath", path).put("fileType", "application/pdf");
        return status(post("/api/products/" + productId + "/test-reports").contentType(MediaType.APPLICATION_JSON)
                .content(body.toString()), username, role);
    }

    @Test
    @DisplayName("제품 시험성적서: 제조사 계정은 등록할 수 없다")
    void manufacturerCannotAddReport() throws Exception {
        storedFile("mine.pdf", "원본.pdf", company(MINE).getId());
        storedFile("theirs.pdf", "theirs.pdf", company(OTHERS).getId());

        assertThat(addReport(mine.getId(), "/uploads/theirs.pdf", "scope_mfr", "MANUFACTURER")).isEqualTo(403);
        assertThat(addReport(mine.getId(), "https://files.example/uploads/mine.pdf", "scope_mfr", "MANUFACTURER"))
                .isEqualTo(403);
        assertThat(testReports.findByProductIdAndIsDeletedFalse(mine.getId())).isEmpty();

        assertThat(addReport(mine.getId(), "http://localhost/uploads/mine.pdf", "scope_mfr", "MANUFACTURER"))
                .isEqualTo(403);
        assertThat(testReports.findByProductIdAndIsDeletedFalse(mine.getId())).isEmpty();
    }

    // ---- 회사 정보가 없는 제조사 계정 ----

    private void companyData() {
        claim(true);
        materials.save(MasterPackagingMaterial.builder().bomCode("BOM-SCOPE").componentName("SCOPE-PART")
                .manufacturer(MINE).build());
        Manufacturer company = manufacturers.save(Manufacturer.builder().name(MINE).build());
        mine.setManufacturerInfo(company);
        products.save(mine);
        var template = auditTemplates.save(com.example.ims.entity.AuditTemplate.builder().classificationName("SCOPE 분류").build());
        audits.save(ManufacturerAudit.builder().manufacturer(company).template(template).auditDate(java.time.LocalDate.now())
                .auditType("정기").grade("A").build());
        Product master = product("SCOPE-M", MINE);
        master.setMaster(true);
        master.setParentItemCode("SCOPE-M");
        products.save(master);
        Product derived = product("SCOPE-M1", MINE);
        derived.setParentItemCode("SCOPE-M");
        products.save(derived);
    }

    /** 목록 주소와, 응답에서 목록이 담긴 위치 */
    private static final String[][] COMPANY_LISTS = {
            {"/api/quality/inbound", ""},
            {"/api/quality/inbound/release-record", ""},
            {"/api/claims", ""},
            {"/api/claims/paged", "/content"},
            {"/api/products/search", "/content"},
            {"/api/products/master-common-specs", ""}};

    /** 화면 권한을 추가로 받은 제조사만 쓰는 목록 */
    private static final String[][] GRANTED_LISTS = {
            {"/api/admin/master-data/materials", ""},
            {"/api/admin/master-data/materials/search", ""},
            {"/api/manufacturer-audits/search", ""}};

    private void grantedAccounts() {
        role("ROLE_MANUFACTURER_EXT", "{\"packagingTemplates\":[\"VIEW\"],\"manufacturerAudits\":[\"VIEW\"]}");
        account("scope_mfr_ext", "ROLE_MANUFACTURER_EXT", MINE);
        account("scope_mfr_ext_blank", "ROLE_MANUFACTURER_EXT", null);
    }

    @Test
    @DisplayName("회사 정보가 없는 제조사 계정에는 목록이 비어 있다")
    void blankCompanySeesNothing() throws Exception {
        companyData();
        org.assertj.core.api.SoftAssertions softly = new org.assertj.core.api.SoftAssertions();
        for (String[] list : COMPANY_LISTS) {
            var json = objectMapper.readTree(body(list[0], "scope_mfr_blank", "MANUFACTURER")).at(list[1]);
            softly.assertThat(json.isArray()).as(list[0] + " 응답 형식: " + json).isTrue();
            softly.assertThat(json.size()).as(list[0]).isZero();
        }
        Product unnamed = product("SCOPE-NOMFR", "");
        unnamed.setPhotoAuditDisclosed(true);
        products.save(unnamed);
        var pending = objectMapper.readTree(body("/api/production-audits/pending", "scope_mfr_blank", "MANUFACTURER"));
        softly.assertThat(pending.isArray() && pending.isEmpty()).as("생산감리 대기: " + pending).isTrue();
        grantedAccounts();
        for (String[] list : GRANTED_LISTS) {
            var json = objectMapper.readTree(body(list[0], "scope_mfr_ext_blank", "MANUFACTURER_EXT")).at(list[1]);
            softly.assertThat(json.isArray()).as(list[0] + " 응답 형식: " + json).isTrue();
            softly.assertThat(json.size()).as(list[0]).isZero();
        }
        var stats = objectMapper.readTree(body("/api/dashboard/stats", "scope_mfr_blank", "MANUFACTURER"));
        softly.assertThat(stats.get("auditGradeDistribution")).as("대시보드 평가 등급: " + stats).isEmpty();
        softly.assertAll();
    }

    @Test
    @DisplayName("회사 정보가 있는 제조사 계정은 자사 목록을 본다")
    void manufacturerSeesOwnLists() throws Exception {
        companyData();
        org.assertj.core.api.SoftAssertions softly = new org.assertj.core.api.SoftAssertions();
        for (String[] list : COMPANY_LISTS) {
            var json = objectMapper.readTree(body(list[0], "scope_mfr", "MANUFACTURER")).at(list[1]);
            softly.assertThat(json.size()).as(list[0]).isPositive();
            softly.assertThat(json.toString()).as(list[0]).doesNotContain(OTHERS);
        }
        grantedAccounts();
        for (String[] list : GRANTED_LISTS) {
            var json = objectMapper.readTree(body(list[0], "scope_mfr_ext", "MANUFACTURER_EXT")).at(list[1]);
            softly.assertThat(json.isArray() && !json.isEmpty()).as(list[0] + " " + json).isTrue();
        }
        softly.assertAll();
    }

    // ---- 클레임 상세의 메일 링크 ----

    @Test
    @DisplayName("제조사: 공개되지 않은 클레임은 메일 링크로 열어도 공개되지 않는다")
    void mailLinkDoesNotShare() throws Exception {
        Claim hidden = claim(false);
        assertThat(status(get("/api/claims/" + hidden.getId() + "?fromEmail=true"), "scope_mfr", "MANUFACTURER"))
                .isEqualTo(403);
        assertThat(claims.findById(hidden.getId()).orElseThrow().isSharedWithManufacturer()).isFalse();
    }

    @Test
    @DisplayName("제조사: 공개된 클레임은 기존 메일 링크로 그대로 연다")
    void mailLinkOpensSharedClaim() throws Exception {
        assertThat(status(get("/api/claims/" + claim(true).getId() + "?fromEmail=true"), "scope_mfr", "MANUFACTURER"))
                .isEqualTo(200);
    }

    private Claim claim(boolean shared) {
        return claims.save(Claim.builder().receiptDate(java.time.LocalDate.of(2026, 1, 2)).country("KR")
                .itemCode("SCOPE-A").productName("SCOPE-A").manufacturer(MINE)
                .sharedWithManufacturer(shared).build());
    }

    // ---- 회사명 전체 일치 ----

    private List<String> productUrls(Product product) {
        return List.of(
                "/api/packaging-specs/product/" + product.getId(),
                "/api/products/" + product.getId() + "/test-reports",
                "/api/products/" + product.getId(),
                "/api/products/" + product.getId() + "/history");
    }

    @Test
    @DisplayName("제조사: 법인 표기만 다른 회사명의 품목은 조회한다")
    void manufacturerViewsSameCompany() throws Exception {
        for (String url : productUrls(product("SCOPE-SAME", "(주) " + MINE))) {
            assertThat(status(get(url), "scope_mfr", "MANUFACTURER")).as(url).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("제조사: 회사명 일부만 겹치거나 제조사가 빈 품목은 거부한다")
    void manufacturerNeedsFullName() throws Exception {
        for (Product p : List.of(product("SCOPE-LONG", MINE + "트레이딩"), product("SCOPE-EMPTY", ""))) {
            for (String url : productUrls(p)) {
                assertThat(status(get(url), "scope_mfr", "MANUFACTURER")).as(url).isIn(403, 404);
            }
        }
    }

    @Test
    @DisplayName("의료기기 품목: 제조사는 회사명이 전체 일치하는 것만, 사내는 모두 조회한다")
    void medicalDeviceScope() throws Exception {
        MedicalDeviceProduct same = device("DEV-SAME", "(주) " + MINE);
        MedicalDeviceProduct longer = device("DEV-LONG", MINE + "트레이딩");
        MedicalDeviceProduct empty = device("DEV-EMPTY", "");

        String list = body("/api/medical-devices?keyword=DEV-", "scope_mfr", "MANUFACTURER");
        assertThat(objectMapper.readTree(list).get("content").findValuesAsText("itemCode")).containsExactly("DEV-SAME");
        assertThat(status(get("/api/medical-devices/" + same.getId()), "scope_mfr", "MANUFACTURER")).isEqualTo(200);
        assertThat(status(get("/api/medical-devices/" + longer.getId()), "scope_mfr", "MANUFACTURER")).isEqualTo(404);
        assertThat(status(get("/api/medical-devices/" + empty.getId()), "scope_mfr", "MANUFACTURER")).isEqualTo(404);
        assertThat(objectMapper.readTree(body("/api/medical-devices?keyword=DEV-", "scope_quality", "QUALITY"))
                .get("content")).hasSize(3);
    }

    @Test
    @DisplayName("COA 요청 이력: 제조사는 회사명 전체 일치, 사내 검색은 부분 일치")
    void coaHistoryScope() throws Exception {
        coaLog("COA-SAME", "(주) " + MINE);
        coaLog("COA-LONG", MINE + "트레이딩");
        String url = "/api/quality/coa-requests/history";

        assertThat(objectMapper.readTree(body(url, "scope_mfr", "MANUFACTURER")).get("logs").findValuesAsText("itemCode"))
                .containsExactly("COA-SAME");
        assertThat(objectMapper.readTree(body(url, "scope_mfr_blank", "MANUFACTURER")).get("logs")).isEmpty();
        assertThat(objectMapper.readTree(body(url + "?manufacturer=" + MINE, "scope_quality", "QUALITY"))
                .get("logs").findValuesAsText("itemCode")).containsExactlyInAnyOrder("COA-SAME", "COA-LONG");
    }

    // ---- 제조사의 단건 조회 응답 ----

    private String response(String url, String username, String role) throws Exception {
        var result = mockMvc.perform(get(url).with(user(username).roles(role))).andReturn().getResponse();
        return result.getStatus() + " " + result.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("제조사: 자사가 아닌 건과 없는 건의 응답이 같다")
    void manufacturerGetsSameAnswerForOthersAndMissing() throws Exception {
        Manufacturer other = company(OTHERS);
        company(MINE);
        Claim theirClaim = claims.save(Claim.builder().receiptDate(java.time.LocalDate.of(2026, 1, 2)).country("KR")
                .itemCode("SCOPE-B").productName("SCOPE-B").manufacturer(OTHERS).sharedWithManufacturer(true).build());
        Long requirement = requirements.save(com.example.ims.entity.DocumentRequirement.builder()
                .manufacturerId(other.getId()).documentEnumType(com.example.ims.entity.DocumentEnumType.values()[0])
                .build()).getId();
        var audit = new com.example.ims.entity.ProductionAudit();
        audit.setItemCode("SCOPE-B");
        audit.setProductName("SCOPE-B");
        audit.setManufacturerName(OTHERS);
        audit.setProductionDate(java.time.LocalDate.now());
        audit.setDisclosed(true);
        Long productionAudit = productionAudits.save(audit).getId();

        String[][] pairs = {
                {"/api/claims/" + theirClaim.getId(), "/api/claims/999999"},
                {"/api/document-requests/" + requirement + "/histories", "/api/document-requests/999999/histories"},
                {"/api/manufacturers/" + other.getId() + "/scorecard", "/api/manufacturers/999999/scorecard"},
                {"/api/production-audits/" + productionAudit, "/api/production-audits/999999"},
                {"/api/products/master/SCOPE-B", "/api/products/master/SCOPE-NONE"},
                {"/api/products/" + others.getId() + "/history", "/api/products/999999/history"}};
        for (String[] pair : pairs) {
            String theirs = response(pair[0], "scope_mfr", "MANUFACTURER");
            assertThat(theirs).as(pair[0]).startsWith("404");
            assertThat(response(pair[1], "scope_mfr", "MANUFACTURER")).as(pair[1]).isEqualTo(theirs);
        }
        for (String url : List.of(pairs[0][0], pairs[4][0], pairs[5][0])) {
            assertThat(response(url, "scope_quality", "QUALITY")).as(url).startsWith("200");
        }
        assertThat(response("/api/products/master/SCOPE-NONE", "scope_quality", "QUALITY")).isEqualTo("200 ");
    }

    @Test
    @DisplayName("의료기기 지표: 제조사는 자사 품목만, 사내는 모두 집계한다")
    void medicalDeviceMetricsScope() throws Exception {
        long before = objectMapper.readTree(body("/api/medical-devices/metrics", "scope_quality", "QUALITY"))
                .get("totalCount").asLong();
        device("DEV-MINE", MINE);
        device("DEV-OTHER", OTHERS);

        assertThat(objectMapper.readTree(body("/api/medical-devices/metrics", "scope_mfr", "MANUFACTURER"))
                .get("totalCount").asLong()).isEqualTo(1);
        assertThat(objectMapper.readTree(body("/api/medical-devices/metrics", "scope_quality", "QUALITY"))
                .get("totalCount").asLong()).isEqualTo(before + 2);
    }

    // ---- 구성품 BOM 집계 ----

    private List<String> bomItemCodes(String username, String role) throws Exception {
        String request = objectMapper.writeValueAsString(java.util.stream.Stream.of("BOM-MINE", "BOM-OTHER", "BOM-NONE")
                .map(code -> java.util.Map.of("itemCode", code, "productName", code, "quantity", 2))
                .toList());
        var response = mockMvc.perform(post("/api/packaging-specs/components/aggregate-bom")
                        .contentType(MediaType.APPLICATION_JSON).content(request)
                        .with(user(username).roles(role)).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return objectMapper.readTree(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                .findValuesAsText("parentComponentCode").stream().distinct().toList();
    }

    @Test
    @DisplayName("BOM 집계: 제조사는 자사 품목만, 품질 담당자는 있는 품목을 모두 받는다")
    void bomAggregationScope() throws Exception {
        for (String[] item : new String[][] {{"BOM-MINE", MINE}, {"BOM-OTHER", OTHERS}}) {
            Product target = product(item[0], item[1]);
            target.setPackagingMaterial(com.example.ims.entity.PackagingMaterial.builder().materialBody("PET").build());
            products.save(target);
        }

        assertThat(bomItemCodes("scope_mfr", "MANUFACTURER")).containsExactly("BOM-MINE");
        assertThat(bomItemCodes("scope_mfr_blank", "MANUFACTURER")).isEmpty();
        assertThat(bomItemCodes("scope_quality", "QUALITY")).containsExactly("BOM-MINE", "BOM-OTHER");
    }

    private String body(String url, String username, String role) throws Exception {
        return mockMvc.perform(get(url).with(user(username).roles(role)))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private MedicalDeviceProduct device(String itemCode, String manufacturer) {
        return devices.save(MedicalDeviceProduct.builder().itemCode(itemCode).productName(itemCode)
                .manufacturer(manufacturer).build());
    }

    private void coaLog(String itemCode, String manufacturer) {
        coaLogs.save(CoaRequestLog.builder().itemCode(itemCode).manufacturer(manufacturer)
                .requestedAt(LocalDateTime.now()).build());
    }

    private void functions(String key, String permissions) {
        Role role = roles.findByRoleKey(key).orElseThrow();
        role.setAllowedPermissions(permissions);
        roles.save(role);
    }

    private void role(String key, String menus) {
        if (roles.findByRoleKey(key).isEmpty()) {
            roles.save(Role.builder().roleKey(key).displayName(key).allowedMenus(menus).build());
        }
    }

    private void account(String username, String role, String company) {
        users.save(User.builder().username(username).password("encoded").name(username)
                .companyName(company).role(role).enabled(true).build());
    }

    private Product product(String itemCode, String manufacturer) {
        return products.save(Product.builder().itemCode(itemCode).productName(itemCode)
                .manufacturer(manufacturer).active(true).build());
    }

    private WmsInbound inbound(String itemCode, String manufacturer) {
        return inbounds.save(WmsInbound.builder().grnNumber("GRN-" + itemCode).inboundDate(LocalDateTime.now())
                .itemCode(itemCode).productName(itemCode).lotNumber("LOT-1").manufacturer(manufacturer)
                .quantity(100).build());
    }
}
