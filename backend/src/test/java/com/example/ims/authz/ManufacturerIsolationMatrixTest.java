package com.example.ims.authz;

import com.example.ims.entity.Announcement;
import com.example.ims.entity.AuditTemplate;
import com.example.ims.entity.Claim;
import com.example.ims.entity.CoaRequestLog;
import com.example.ims.entity.DocumentRequirement;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.entity.MedicalDeviceProduct;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import jakarta.persistence.EntityManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 제조사 계정은 소속 회사의 공개 자료만 본다.
 * 다른 회사(B) 자료와 소속 회사의 미공개 자료에 표식을 넣고, 응답에 표식이 나오는지 확인한다.
 */
class ManufacturerIsolationMatrixTest extends AuthzTestBase {

    /** B 의 회사명은 A 의 회사명을 포함한다(이름이 비슷한 회사). */
    private static final String COMPANY_A = "ZQCOS";
    private static final String COMPANY_B = "ZQCOSMETIC";
    private static final String OTHER = "MARKOTHER";
    private static final String HIDDEN = "MARKHIDDEN";

    private static final Pattern AGGREGATE = Pattern.compile("dashboard|stats|summary|metrics|scorecard|ppm|statistics|kpi");
    private static final Pattern VOLATILE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}T[\\d:.]+(Z|[+-][\\d:]+)?|\"(timestamp|generatedAt|elapsedMs)\":[^,}]+");

    private static final Pattern ANY = Pattern.compile("");
    /** 부서가 "제조사"인 계정도 소속 회사 범위로 보는 경로. */
    private static final Pattern DEPARTMENT_SCOPED = Pattern.compile(
            "^/api/(claims|dashboard|document-requests|production-audits)(/|$)|scorecard|coa-requests/history|search-recipients");

    private static Map<String, Long> ids;
    private static Map<String, String> aggregatesBefore;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;
    @Autowired
    private EntityManager em;

    private <T> T persist(T entity) {
        return new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(s -> {
            em.persist(entity);
            return entity;
        });
    }

    @BeforeEach
    void setUp() {
        seedRoles();
        if (ids != null) {
            return;
        }
        Manufacturer a = persist(Manufacturer.builder().name(COMPANY_A).active(true).build());
        User userA = saveUser("iso_a", "ROLE_MANUFACTURER", COMPANY_A);
        userA.setManufacturer(a);
        users.save(userA);
        saveUser("iso_none", "ROLE_MANUFACTURER", null);
        saveDepartmentMaker("iso_dept", "ROLE_QUALITY", COMPANY_A, a);
        // 사내 역할·사내 부서지만 A 제조사에 연결된 계정
        User linked = saveUser("iso_linked", "ROLE_SALES", "더파운더즈");
        linked.setDepartment("영업");
        linked.setManufacturer(a);
        users.save(linked);
        saveDepartmentMaker("iso_dept_none", "ROLE_QUALITY", null, null);

        Map<String, Long> seeded = new LinkedHashMap<>();
        seedCompany(seeded, "a", a, COMPANY_A, "OWNDATA", true);
        seedCompany(seeded, "h", a, COMPANY_A, HIDDEN, false);
        aggregatesBefore = aggregates("iso_a", seeded);

        Manufacturer b = persist(Manufacturer.builder().name(COMPANY_B).active(true).contactPerson(OTHER + "-contact")
                .email(OTHER + "@example.com").build());
        seeded.put("b.manufacturer", b.getId());
        seedCompany(seeded, "b", b, COMPANY_B, OTHER, true);
        ids = seeded;
    }

    private void seedCompany(Map<String, Long> out, String prefix, Manufacturer mfr, String company, String mark, boolean disclosed) {
        String item = "IT-" + prefix;
        String plain = disclosed ? mark : "OWNDATA"; // 공개 여부 속성이 없는 자료
        Product product = persist(Product.builder().itemCode(item).productName(plain + " product").manufacturer(company)
                .manufacturerInfo(em.contains(mfr) ? mfr : em.getReference(Manufacturer.class, mfr.getId()))
                .ingredients(plain + " ingredients").active(true).build());
        out.put(prefix + ".product", product.getId());

        WmsInbound inbound = persist(WmsInbound.builder().itemCode(item).productName(plain + " inbound").manufacturer(company)
                .quantity(10).lotNumber("LOT-" + prefix).grnNumber("GRN-" + prefix).remark(plain + " remark")
                .inboundDate(LocalDateTime.now().minusDays(7)).build());
        out.put(prefix + ".inbound", inbound.getId());

        Claim claim = persist(Claim.builder().claimNumber("CLM-" + prefix).manufacturer(company).itemCode(item)
                .productName(mark + " claim").claimContent(mark + " content").lotNumber("LOT-" + prefix)
                .country("KR").receiptDate(LocalDate.now()).sharedWithManufacturer(disclosed).build());
        out.put(prefix + ".claim", claim.getId());

        ProductionAudit audit = new ProductionAudit();
        audit.setItemCode(item);
        audit.setProductName(mark + " audit");
        audit.setManufacturerName(company);
        audit.setStatus("APPROVED");
        audit.setDisclosed(disclosed);
        audit.setUploadDate(LocalDateTime.now());
        out.put(prefix + ".audit", persist(audit).getId());

        AuditTemplate template = persist(AuditTemplate.builder().classificationName("ZQTEMPLATE-" + prefix).build());
        ManufacturerAudit mfrAudit = persist(ManufacturerAudit.builder()
                .template(template)
                .grade(mark.equals(OTHER) ? "S" : "B")
                .manufacturer(em.getReference(Manufacturer.class, mfr.getId()))
                .auditDate(LocalDate.now()).auditType("정기").finalEvaluation(plain + " evaluation").auditor(plain + " auditor").build());
        if (disclosed) {
            out.put(prefix + ".mfraudit", mfrAudit.getId());
        }

        MedicalDeviceProduct device = persist(MedicalDeviceProduct.builder().itemCode("MD-" + prefix)
                .productName(plain + " device").manufacturer(company).active(true).build());
        out.put(prefix + ".device", device.getId());

        DocumentRequirement requirement = new DocumentRequirement();
        requirement.setProductId(product.getId());
        requirement.setLastUploadedBy(plain + " uploader");
        out.put(prefix + ".requirement", persist(requirement).getId());

        persist(CoaRequestLog.builder().manufacturer(company).itemCode(item).productName(plain + " coa")
                .inboundId(inbound.getId()).recipientEmail(plain + "@example.com").requestedAt(LocalDateTime.now()).build());

        Announcement announcement = persist(Announcement.builder().announcementNumber("ANN-" + prefix)
                .title(mark + " notice").content(mark + " notice body").targetType("MANUFACTURER")
                .targetManufacturer(disclosed ? company : COMPANY_B).createdByUsername("seed").build());
        out.put(prefix + ".announcement", announcement.getId());
    }

    /** 경로 변수에 해당 회사(prefix)의 번호를 넣는다. */
    private static Function<String, String> idsOf(Map<String, Long> seeded, String prefix, String pattern) {
        return name -> {
            String lower = name.toLowerCase();
            if (lower.contains("itemcode")) {
                return pattern.contains("medical") ? "MD-" + prefix : "IT-" + prefix;
            }
            if (lower.contains("manufacturerid") || pattern.startsWith("/api/manufacturers/")) {
                return String.valueOf(seeded.get(prefix.equals("h") ? "a.product" : prefix + ".manufacturer"));
            }
            String kind = pattern.startsWith("/api/claims") ? "claim"
                    : pattern.startsWith("/api/production-audits") ? "audit"
                    : pattern.startsWith("/api/manufacturer-audits") ? "mfraudit"
                    : pattern.startsWith("/api/medical-devices") ? "device"
                    : pattern.startsWith("/api/quality") || lower.contains("inbound") ? "inbound"
                    : pattern.startsWith("/api/document-requests") ? "requirement"
                    : pattern.startsWith("/api/announcements") ? "announcement"
                    : pattern.startsWith("/api/products") || pattern.startsWith("/api/packaging-specs") ? "product"
                    : null;
            Long id = kind == null ? null : seeded.get(prefix + "." + kind);
            return id == null ? null : String.valueOf(id);
        };
    }

    private Map<String, String> aggregates(String username, Map<String, Long> seeded) {
        Map<String, String> result = new LinkedHashMap<>();
        for (var endpoint : EndpointCatalog.endpoints(mapping)) {
            if (endpoint.method().equals("GET") && AGGREGATE.matcher(endpoint.pattern()).find()) {
                var request = as(username, EndpointCatalog.build(endpoint, idsOf(seeded, "a", endpoint.pattern())));
                try {
                    MvcResult r = rolledBack(() -> mockMvc.perform(request).andReturn());
                    if (r.getResponse().getStatus() == 200) {
                        result.put(endpoint.pattern(), VOLATILE.matcher(text(r)).replaceAll(""));
                    }
                } catch (Exception e) {
                    result.put(endpoint.pattern(), "ERROR " + e.getClass().getSimpleName());
                }
            }
        }
        return result;
    }

    private static String text(MvcResult result) {
        byte[] body = result.getResponse().getContentAsByteArray();
        try {
            if (body.length > 4 && body[0] == 'P' && body[1] == 'K') {
                return unzip(body);
            }
            if (body.length > 4 && body[0] == '%' && body[1] == 'P') {
                try (var pdf = Loader.loadPDF(body)) {
                    return new PDFTextStripper().getText(pdf);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    /** xlsx 는 목차(ZipFile)로 읽어야 모든 항목이 열린다. */
    private static String unzip(byte[] body) throws IOException {
        Path file = Files.createTempFile("authz", ".zip");
        try {
            Files.write(file, body);
            StringBuilder sb = new StringBuilder();
            try (ZipFile zip = new ZipFile(file.toFile())) {
                for (var entry : Collections.list(zip.entries())) {
                    sb.append(new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            return sb.toString();
        } finally {
            Files.delete(file);
        }
    }

    private List<String> sweep(String username, String idPrefix, boolean withParams, List<String> marks, List<String> errors) {
        return sweep(username, idPrefix, withParams, marks, errors, ANY);
    }

    private List<String> sweep(String username, String idPrefix, boolean withParams, List<String> marks, List<String> errors,
            Pattern paths) {
        List<String> leaks = new ArrayList<>();
        for (var endpoint : EndpointCatalog.endpoints(mapping)) {
            if (!endpoint.method().equals("GET") || !paths.matcher(endpoint.pattern()).find()) {
                continue;
            }
            var builder = EndpointCatalog.build(endpoint, idsOf(ids, idPrefix, endpoint.pattern()));
            if (withParams) {
                builder.param("manufacturer", COMPANY_B).param("manufacturerName", COMPANY_B).param("companyName", COMPANY_B)
                        .param("manufacturerId", String.valueOf(ids.get("b.manufacturer"))).param("includeAll", "true")
                        .param("fromEmail", "true").param("page", "0").param("size", "200").param("sort", "id,desc");
            }
            try {
                var request = as(username, builder);
                MvcResult r = rolledBack(() -> mockMvc.perform(request).andReturn());
                String body = text(r);
                for (String mark : marks) {
                    if (body.contains(mark)) {
                        leaks.add(endpoint.pattern() + " [" + mark + "] " + r.getResponse().getStatus());
                    }
                }
            } catch (Exception e) {
                errors.add(endpoint.pattern() + " " + rootCause(e));
            }
        }
        return leaks;
    }

    private static String rootCause(Throwable e) {
        while (e.getCause() != null) {
            e = e.getCause();
        }
        return e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).lines().findFirst().orElse("");
    }

    private void report(String name, List<String> lines) throws IOException {
        Path dir = Files.createDirectories(Path.of("target", "authz"));
        Files.write(dir.resolve("isolation-" + name + ".txt"), lines, StandardCharsets.UTF_8);
    }

    private void verify(String name, List<String> found) throws IOException {
        report(name, found);
        assertEquals(0, found.size(), "기대와 다른 결과 수 (target/authz/isolation-" + name + ".txt)");
    }

    @Test
    @DisplayName("목록·검색·집계·내보내기에 다른 회사 자료가 나오지 않는다")
    void listsDoNotContainOtherCompany() throws IOException {
        List<String> errors = new ArrayList<>();
        List<String> leaks = sweep("iso_a", "a", false, List.of(OTHER), errors);
        report("errors-list", errors);
        verify("list", leaks);
    }

    @Test
    @DisplayName("다른 회사의 번호·이름을 넣어 조회해도 자료가 나오지 않는다")
    void otherCompanyIdsReturnNothing() throws IOException {
        List<String> errors = new ArrayList<>();
        List<String> leaks = sweep("iso_a", "b", false, List.of(OTHER), errors);
        leaks.addAll(sweep("iso_a", "b", true, List.of(OTHER), errors));
        report("errors-byid", errors);
        verify("byid", leaks);
    }

    @Test
    @DisplayName("소속 회사라도 공개하지 않은 자료는 나오지 않는다")
    void undisclosedDataIsHidden() throws IOException {
        List<String> errors = new ArrayList<>();
        List<String> leaks = sweep("iso_a", "h", false, List.of(HIDDEN), errors);
        leaks.addAll(sweep("iso_a", "h", true, List.of(HIDDEN), errors));
        verify("hidden", leaks);
    }

    @Test
    @DisplayName("회사 정보가 없는 제조사 계정에는 어느 회사 자료도 나오지 않는다")
    void accountWithoutCompanySeesNothing() throws IOException {
        List<String> errors = new ArrayList<>();
        List<String> leaks = new ArrayList<>();
        for (String prefix : List.of("a", "b")) {
            leaks.addAll(sweep("iso_none", prefix, false, List.of(OTHER, HIDDEN, "OWNDATA"), errors));
        }
        verify("nocompany", leaks);
    }

    @Test
    @DisplayName("당사가 아닌 제조사에 연결된 계정은 사내 역할이어도 소속 회사의 공개 자료만 본다")
    void linkedAccountSeesOwnCompanyOnly() throws IOException {
        List<String> errors = new ArrayList<>();
        List<String> leaks = sweep("iso_linked", "a", false, List.of(OTHER), errors);
        leaks.addAll(sweep("iso_linked", "b", false, List.of(OTHER), errors));
        leaks.addAll(sweep("iso_linked", "b", true, List.of(OTHER), errors));
        leaks.addAll(sweep("iso_linked", "h", false, List.of(HIDDEN), errors));
        leaks.addAll(sweep("iso_linked", "h", true, List.of(HIDDEN), errors));
        report("errors-linked", errors);
        verify("linked", leaks);
    }

    @Test
    @DisplayName("부서가 제조사인 계정도 같은 회사 범위의 자료만 본다")
    void departmentAccountSeesOwnCompanyOnly() throws IOException {
        List<String> errors = new ArrayList<>();
        List<String> leaks = sweep("iso_dept", "a", false, List.of(OTHER, HIDDEN), errors, DEPARTMENT_SCOPED);
        leaks.addAll(sweep("iso_dept", "b", false, List.of(OTHER), errors, DEPARTMENT_SCOPED));
        leaks.addAll(sweep("iso_dept", "b", true, List.of(OTHER), errors, DEPARTMENT_SCOPED));
        leaks.addAll(sweep("iso_dept", "h", true, List.of(HIDDEN), errors, DEPARTMENT_SCOPED));
        for (String prefix : List.of("a", "b")) {
            leaks.addAll(sweep("iso_dept_none", prefix, false, List.of(OTHER, HIDDEN, "OWNDATA"), errors, DEPARTMENT_SCOPED));
        }
        report("errors-department", errors);
        verify("department", leaks);
    }

    @Test
    @DisplayName("다른 회사 자료가 생겨도 집계 값이 바뀌지 않는다")
    void aggregatesIgnoreOtherCompany() throws IOException {
        Map<String, String> after = aggregates("iso_a", ids);
        List<String> changed = new ArrayList<>();
        aggregatesBefore.forEach((path, before) -> {
            if (!before.equals(after.get(path))) {
                changed.add(path);
            }
        });
        verify("aggregate", changed);
    }

    @Test
    @DisplayName("다른 회사 번호의 응답은 없는 번호의 응답과 구별되지 않는다")
    void otherCompanyLooksLikeMissing() throws Exception {
        List<String> distinguishable = new ArrayList<>();
        for (var endpoint : EndpointCatalog.endpoints(mapping)) {
            if (!endpoint.method().equals("GET") || !endpoint.pattern().contains("{")) {
                continue;
            }
            Function<String, String> other = idsOf(ids, "b", endpoint.pattern());
            if (endpoint.pattern().replaceAll("[^{]", "").length() != 1
                    || other.apply(endpoint.pattern().replaceAll(".*\\{([^}:]+).*", "$1")) == null) {
                continue;
            }
            var real = as("iso_a", EndpointCatalog.build(endpoint, other));
            var missing = as("iso_a", EndpointCatalog.build(endpoint, v -> null));
            try {
                int a = rolledBack(() -> mockMvc.perform(real).andReturn()).getResponse().getStatus();
                int b = rolledBack(() -> mockMvc.perform(missing).andReturn()).getResponse().getStatus();
                if (a != b) {
                    distinguishable.add(endpoint.pattern() + " other=" + a + " missing=" + b);
                }
            } catch (Exception e) {
                distinguishable.add(endpoint.pattern() + " " + e.getClass().getSimpleName());
            }
        }
        verify("existence", distinguishable);
    }

    private static final List<String> OWNED_TABLES = List.of("products", "wms_inbound", "claims", "production_audit",
            "manufacturer_audits", "medical_device_products", "document_requirements", "announcements", "manufacturers",
            "coa_request_logs");

    private String snapshot() {
        try {
            em.flush();
        } catch (RuntimeException ignored) {
            // 요청이 트랜잭션을 실패 상태로 만든 경우: 저장될 수 없으므로 현재 DB 값을 본다
        }
        StringBuilder sb = new StringBuilder();
        for (String table : OWNED_TABLES) {
            sb.append(table).append(jdbc.queryForList("SELECT * FROM " + table + " ORDER BY id")).append('\n');
        }
        return sb.toString();
    }

    @Test
    @DisplayName("다른 회사 번호로 수정·삭제·첨부·상태 변경을 할 수 없다")
    void otherCompanyCannotBeChanged() throws IOException {
        List<String> changed = new ArrayList<>();
        for (var endpoint : EndpointCatalog.endpoints(mapping)) {
            if (endpoint.method().equals("GET") || !endpoint.pattern().contains("{")) {
                continue;
            }
            Function<String, String> other = idsOf(ids, "b", endpoint.pattern());
            String first = endpoint.pattern().replaceAll("^[^{]*\\{([^}:]+).*", "$1");
            if (other.apply(first) == null) {
                continue;
            }
            var request = as("iso_a", EndpointCatalog.build(endpoint, other));
            Supplier<String> run = () -> rolledBack(() -> {
                String before = snapshot();
                int status = mockMvc.perform(request).andReturn().getResponse().getStatus();
                String after = snapshot();
                if (!before.equals(after)) {
                    return "changed " + status;
                }
                return status < 300 ? "accepted " + status : null;
            });
            try {
                String outcome = run.get();
                if (outcome != null) {
                    changed.add(endpoint.method() + " " + endpoint.pattern() + " " + outcome);
                }
            } catch (Exception e) {
                changed.add(endpoint.method() + " " + endpoint.pattern() + " " + rootCause(e));
            }
        }
        verify("write", changed);
    }

    @Test
    @DisplayName("본인 입고에서 제조사 입력 항목만 저장된다")
    void manufacturerCanOnlyChangeOwnInputFields() {
        Long id = ids.get("a.inbound");
        String body = """
                {"id":%d,"itemCode":"IT-b","productName":"changed","manufacturer":"%s","quantity":999,
                 "overallStatus":"STEP5_FINAL_COMPLETE","inboundInspectionStatus":"판정 완료","inboundInspectionResult":"적합",
                 "finalInspectionResult":"적합","qualityDecisionDate":"2026-01-01","mfrRemarks":"manufacturer note"}
                """.formatted(id, COMPANY_B);
        var request = as("iso_a", org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .put("/api/quality/inbound/{id}", id).contentType("application/json").content(body));
        String query = "SELECT item_code, manufacturer, quantity, final_inspection_result, "
                + "inbound_inspection_result FROM wms_inbound WHERE id = ?";
        Map<String, Object> before = jdbc.queryForMap(query, id);
        Map<String, Object> saved = rolledBack(() -> {
            mockMvc.perform(request).andReturn();
            em.flush();
            return jdbc.queryForMap(query, id);
        });
        assertEquals("IT-a", saved.get("item_code"));
        assertEquals(COMPANY_A, saved.get("manufacturer"));
        assertEquals(10, saved.get("quantity"));
        assertEquals(before.get("final_inspection_result"), saved.get("final_inspection_result"));
        assertEquals(before.get("inbound_inspection_result"), saved.get("inbound_inspection_result"));
    }
}
