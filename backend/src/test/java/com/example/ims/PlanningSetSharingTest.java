package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 기획세트 공동 제조사 조회: 계정 종류별 조회·숨김·해제. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class PlanningSetSharingTest {

    private static final String REP = "세트대표사";
    private static final String MAKER = "구성품사";
    private static final String OTHER = "타구성품사";
    private static final String DESIGNATED = "지정사";
    private static final String UNRELATED = "무관사";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private ProductRepository products;
    @Autowired private ManufacturerRepository manufacturers;
    @Autowired private PackagingSpecificationRepository specs;
    @Autowired private PackagingSpecComponentRepository rows;
    @Autowired private ProductSharedManufacturerRepository designations;
    @Autowired private ProductHistoryRepository histories;
    @Autowired private SalesChannelRepository channels;
    @Autowired private org.springframework.cache.CacheManager cacheManager;
    @Autowired private com.example.ims.service.PermissionService permissions;

    private Manufacturer rep;
    private Manufacturer designated;
    private Manufacturer unrelated;
    private Product set;
    private Product makerItem;
    private PackagingSpecification setSpec;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        permissions.invalidateCache();
        role("ROLE_MANUFACTURER", "{\"products\":[\"VIEW\",\"EDIT\",\"EXPORT\"]}");
        role("ROLE_QUALITY", "{\"products\":[\"VIEW\",\"EDIT\",\"EXPORT\"]}");

        rep = manufacturer(REP);
        Manufacturer maker = manufacturer(MAKER);
        Manufacturer other = manufacturer(OTHER);
        designated = manufacturer(DESIGNATED);
        unrelated = manufacturer(UNRELATED);
        account("ps_rep", "ROLE_MANUFACTURER", rep, REP);
        account("ps_maker", "ROLE_MANUFACTURER", maker, MAKER);
        account("ps_designated", "ROLE_MANUFACTURER", null, DESIGNATED);
        account("ps_unrelated", "ROLE_MANUFACTURER", unrelated, UNRELATED);
        account("ps_blank", "ROLE_MANUFACTURER", null, null);
        account("ps_quality", "ROLE_QUALITY", null, null);
        account("ps_admin", "ROLE_ADMIN", null, null);

        makerItem = products.save(item("PS-ITEM-M", maker).build());
        products.save(item("PS-ITEM-O", other).build());

        List<ProductIngredient> ingredients = new ArrayList<>();
        set = item("PS-SET", rep).isPlanningSet(true)
                .certStandard("/uploads/documents/ps-standard.pdf")
                .imagePath("/uploads/products/ps-set.png")
                .components(new ArrayList<>(List.of(component("PS-ITEM-M"), component("PS-ITEM-O"))))
                .productIngredients(ingredients)
                .build();
        ProductIngredient water = new ProductIngredient();
        water.setProduct(set);
        water.setKorName("정제수");
        water.setContentPercent("71.5");
        water.setContentPpm("715000");
        water.setContentPpb("715000000");
        ingredients.add(water);
        set = products.save(set);
        designations.save(new ProductSharedManufacturer(null, set.getId(), designated.getId(), "ps_quality",
                LocalDateTime.now()));

        setSpec = specs.save(PackagingSpecification.builder().product(set).version(1).build());
        row("SET-BOX", "세트 박스", null, null);
        row("M-1", "[PS-ITEM-M] 캡", null, "[구성품: PS-ITEM-M]");
        row("O-1", "[PS-ITEM-O] 펌프", null, "[구성품: PS-ITEM-O]");
        row("PS-ITEM-M", "PS-ITEM-M", null, "[PS-ITEM-M] 구성품 부자재");
        row("PS-ITEM-O", "PS-ITEM-O", null, "[PS-ITEM-O] 구성품 부자재");
        row("PS-ITEM-O-2", "라벨", null, null);
        row("M-NEW", "새 캡", "PS-ITEM-M", null);
        row("O-NEW", "새 펌프", "PS-ITEM-O", null);
        row("OWN-O", "비고 없는 타사 행", "PS-ITEM-O", null);
        // 근거가 서로 어긋나는 행
        row("X-1", "어긋남1", "PS-ITEM-M", "[구성품: PS-ITEM-O]");
        row("X-2", "[PS-ITEM-M] 어긋남2", null, "[PS-ITEM-O] 메모");
        row("X-3", "[PS-ITEM-O] 어긋남3", "PS-ITEM-M", null);

        // 단품 사양의 BOM 코드와 같은 이전 행
        PackagingSpecification otherSpec = specs.save(PackagingSpecification.builder()
                .product(products.findByItemCode("PS-ITEM-O").orElseThrow()).version(1).build());
        rows.save(PackagingSpecComponent.builder().specId(otherSpec.getId()).bomCode("BOM-O").componentName("튜브").build());
        row("BOM-O", "튜브", null, null);
    }

    @Test
    @DisplayName("목록·검색: 관련 제조사와 사내에게만 세트가 보이고 개수가 맞는다")
    void list() throws Exception {
        for (String url : List.of("/api/products?size=50", "/api/products/search?itemCode=PS-SET")) {
            for (String account : List.of("ps_rep", "ps_maker", "ps_designated", "ps_quality")) {
                assertThat(codes(url, account)).as(account + url).contains("PS-SET");
            }
            for (String account : List.of("ps_unrelated", "ps_blank")) {
                assertThat(codes(url, account)).as(account + url).doesNotContain("PS-SET");
            }
        }
        JsonNode page = json("/api/products?size=1", "ps_maker");
        assertThat(page.get("totalElements").asLong()).isEqualTo(2);
        assertThat(json("/api/products/search?size=1", "ps_designated").get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    @DisplayName("상세·사양 응답: 공동 제조사에게는 함량·문서가 비고 원본은 그대로다")
    void redaction() throws Exception {
        for (String account : List.of("ps_maker", "ps_designated")) {
            for (String url : List.of("/api/products/" + set.getId(), "/api/packaging-specs/product-info/PS-SET")) {
                String body = body(url, account);
                assertThat(body).as(account + url).contains("PS-SET")
                        .doesNotContain("71.5", "715000", "ps-standard");
            }
            for (String url : List.of("/api/packaging-specs/full/product/" + set.getId(),
                    "/api/packaging-specs/product/" + set.getId())) {
                assertThat(body(url, account)).as(account + url).doesNotContain("ps-standard");
            }
        }
        assertThat(body("/api/products/" + set.getId(), "ps_maker")).contains("정제수");
        for (String account : List.of("ps_quality", "ps_rep")) {
            assertThat(body("/api/products/" + set.getId(), account)).contains("71.5", "715000000", "ps-standard");
        }
        assertThat(set.getProductIngredients().get(0).getContentPercent()).isEqualTo("71.5");
        assertThat(set.getCertStandard()).isNotNull();
    }

    @Test
    @DisplayName("공동 제조사 응답에는 대표 제조사의 이름과 번호만 담긴다")
    void representativeContact() throws Exception {
        rep.setContactPerson("담당자가나");
        rep.setPhoneNumber("010-0000-1111");
        rep.setEmail("contact@example.com");
        rep.setDescription("제조사설명문");
        rep.getFiles().add(ManufacturerFile.builder().manufacturer(rep).filePath("/uploads/documents/rep-file.pdf")
                .fileName("rep-file.pdf").build());
        manufacturers.saveAndFlush(rep);
        String[] hidden = { "담당자가나", "010-0000-1111", "contact@example.com", "제조사설명문", "rep-file" };

        for (String url : List.of("/api/products/" + set.getId(), "/api/packaging-specs/product-info/PS-SET",
                "/api/packaging-specs/product/" + set.getId(),
                "/api/packaging-specs/full/product/" + set.getId())) {
            for (String account : List.of("ps_maker", "ps_designated")) {
                assertThat(body(url, account)).as(account + url).doesNotContain(hidden);
            }
        }
        for (String account : List.of("ps_quality", "ps_rep")) {
            assertThat(body("/api/products/" + set.getId(), account)).as(account).contains("담당자가나", "010-0000-1111");
        }
        assertThat(rep.getContactPerson()).isEqualTo("담당자가나");
    }

    @Test
    @DisplayName("구성에 없는 품목코드가 적힌 행은 저장 뒤에도 공동 제조사에게 보이지 않는다")
    void unknownParentCode() throws Exception {
        String save = "{\"spec\":{\"id\":" + setSpec.getId() + ",\"product\":{\"id\":" + set.getId() + "}},"
                + "\"components\":[{\"bomCode\":\"Z-1\",\"componentName\":\"행\",\"parentItemCode\":\"PS-NONE\"}]}";
        assertThat(status(post("/api/packaging-specs/save-full").contentType(MediaType.APPLICATION_JSON)
                .content(save), "ps_quality")).isEqualTo(200);
        assertThat(rows.findBySpecId(setSpec.getId())).extracting(PackagingSpecComponent::getParentItemCode)
                .containsExactly("PS-NONE");
        assertThat(rowCodes("ps_maker")).isEmpty();
    }

    @Test
    @DisplayName("구성품 행: 자사 구성품과 세트 자체의 행만 보인다")
    void componentRows() throws Exception {
        assertThat(rowCodes("ps_maker")).containsExactlyInAnyOrder("SET-BOX", "M-1", "PS-ITEM-M", "M-NEW");
        assertThat(rowCodes("ps_designated")).containsExactly("SET-BOX");
        assertThat(rowCodes("ps_quality")).hasSize(13);
        assertThat(rowCodes("ps_rep")).hasSize(13);

        String request = "[{\"itemCode\":\"PS-SET\",\"quantity\":1}]";
        String aggregated = perform(post("/api/packaging-specs/components/aggregate-bom")
                .contentType(MediaType.APPLICATION_JSON).content(request), "ps_maker");
        assertThat(aggregated).contains("SET-BOX", "M-NEW").doesNotContain("O-NEW", "BOM-O", "PS-ITEM-O-2");
    }

    @Test
    @DisplayName("엑셀·PDF: 캐시가 채워진 뒤에도 계정별 결과가 섞이지 않는다")
    void exports() throws Exception {
        String url = "/api/packaging-specs/export-excel/" + set.getId();
        assertThat(sheetText(url, "ps_quality")).contains("O-NEW", "M-NEW");
        assertThat(sheetText(url, "ps_maker")).contains("M-NEW", "SET-BOX").doesNotContain("O-NEW", "BOM-O");
        assertThat(sheetText(url, "ps_quality")).contains("O-NEW");
        String pdf = "/api/packaging-specs/export-pdf/" + set.getId();
        assertThat(status(get(pdf), "ps_maker")).isEqualTo(200);
        assertThat(status(get(pdf), "ps_unrelated")).isEqualTo(403);
        assertThat(sheetText("/api/products/export", "ps_maker")).contains("PS-SET");
        assertThat(sheetText("/api/products/export", "ps_unrelated")).doesNotContain("PS-SET");
    }

    @Autowired com.example.ims.repository.PackagingSpecRevisionRepository revisionRows;

    @Test
    @DisplayName("포장 전용 조회: 공동 제조사에게 다른 회사 부자재와 개정 내용이 담기지 않는다")
    void packagingEndpoints() throws Exception {
        var revision = new com.example.ims.entity.PackagingSpecRevision();
        revision.setSpecId(setSpec.getId());
        revision.setContent("REV-NOTE");
        revisionRows.save(revision);
        String full = "/api/packaging-specs/full/product/" + set.getId();
        assertThat(body(full, "ps_quality")).contains("REV-NOTE");
        assertThat(body(full, "ps_maker")).doesNotContain("REV-NOTE", "O-NEW", "BOM-O");
        for (String url : List.of("/api/packaging-specs/product-info/PS-SET",
                "/api/packaging-specs/master-copy/PS-SET",
                "/api/packaging-specs/" + setSpec.getId() + "/method-images")) {
            assertThat(body(url, "ps_maker")).as(url).doesNotContain("O-NEW", "BOM-O", "REV-NOTE");
        }
        String aggregated = mockMvc.perform(post("/api/packaging-specs/components/aggregate-bom")
                        .with(user("ps_maker").roles(role("ps_maker"))).with(csrf())
                        .header("Origin", "http://localhost:3000")
                        .contentType(MediaType.APPLICATION_JSON).content("[{\"itemCode\":\"PS-SET\"}]"))
                .andReturn().getResponse().getContentAsString();
        assertThat(aggregated).doesNotContain("O-NEW", "BOM-O");
    }

    @Test
    @DisplayName("관계없는 제조사와 회사 정보 없는 계정은 없는 품목처럼 응답한다")
    void none() throws Exception {
        for (String account : List.of("ps_unrelated", "ps_blank")) {
            assertThat(status(get("/api/products/" + set.getId()), account)).isEqualTo(404);
            assertThat(status(get("/api/products/" + set.getId() + "/shared-manufacturers"), account)).isEqualTo(404);
            assertThat(status(get("/api/packaging-specs/product-info/PS-SET"), account)).isEqualTo(404);
            assertThat(status(get("/api/packaging-specs/master-copy/PS-SET"), account)).isEqualTo(404);
            assertThat(status(get("/api/packaging-specs/" + setSpec.getId() + "/method-images"), account)).isEqualTo(404);
            assertThat(status(get("/api/packaging-specs/full/product/" + set.getId()), account)).isEqualTo(403);
        }
    }

    @Test
    @DisplayName("공동 제조사에게도 다른 품목·이력·쓰기는 열리지 않는다")
    void sharedStaysReadOnly() throws Exception {
        Long otherItem = products.findByItemCode("PS-ITEM-O").orElseThrow().getId();
        assertThat(status(get("/api/products/" + otherItem), "ps_maker")).isEqualTo(404);
        assertThat(status(get("/api/packaging-specs/full/product/" + otherItem), "ps_maker")).isEqualTo(403);
        assertThat(status(get("/api/products/" + set.getId() + "/history"), "ps_maker")).isEqualTo(404);
        assertThat(status(get("/api/products/master/PS-SET"), "ps_maker")).isEqualTo(404);
        assertThat(status(get("/api/products/" + set.getId() + "/test-reports"), "ps_maker")).isNotEqualTo(200);
        String save = "{\"spec\":{\"product\":{\"id\":" + set.getId() + "}},\"components\":[]}";
        for (String account : List.of("ps_maker", "ps_designated")) {
            assertThat(status(post("/api/packaging-specs/save-full").contentType(MediaType.APPLICATION_JSON)
                    .content(save), account)).isEqualTo(403);
            assertThat(status(post("/api/packaging-specs/" + setSpec.getId() + "/3d-snapshot")
                    .contentType(MediaType.APPLICATION_JSON).content("{}"), account)).isEqualTo(403);
            assertThat(status(delete("/api/products/" + set.getId()), account)).isEqualTo(403);
        }
        assertThat(rows.findBySpecId(setSpec.getId())).hasSize(13);
    }

    @Test
    @DisplayName("파일: 세트의 이미지만 열리고 문서와 숨긴 행의 사진은 열리지 않는다")
    void files() throws Exception {
        row("M-IMG", "[PS-ITEM-M] 사진", null, null).setImagePath("/uploads/products/ps-m.png");
        row("O-IMG", "[PS-ITEM-O] 사진", null, null).setImagePath("/uploads/products/ps-o.png");

        for (String open : List.of("/uploads/products/ps-set.png", "/uploads/products/ps-m.png")) {
            assertThat(status(get(open), "ps_maker")).as(open).isNotEqualTo(403);
        }
        for (String closed : List.of("/uploads/products/ps-o.png", "/uploads/documents/ps-standard.pdf")) {
            assertThat(status(get(closed), "ps_maker")).as(closed).isEqualTo(403);
        }
        assertThat(status(get("/uploads/products/ps-set.png"), "ps_unrelated")).isEqualTo(403);
    }

    @Test
    @DisplayName("구성품 제거·지정 해제·세트 해제·구성품 삭제 직후 조회가 막힌다")
    void revocation() throws Exception {
        String detail = "/api/products/" + set.getId();
        assertThat(status(get(detail), "ps_maker")).isEqualTo(200);
        assertThat(status(get(detail), "ps_designated")).isEqualTo(200);

        makerItem.setDeleted(true);
        products.saveAndFlush(makerItem);
        assertThat(status(get(detail), "ps_maker")).isEqualTo(404);
        makerItem.setDeleted(false);
        products.saveAndFlush(makerItem);
        assertThat(status(get(detail), "ps_maker")).isEqualTo(200);

        set.getComponents().removeIf(c -> c.getItemCode().equals("PS-ITEM-M"));
        products.saveAndFlush(set);
        assertThat(status(get(detail), "ps_maker")).isEqualTo(404);
        assertThat(codes("/api/products?size=50", "ps_maker")).doesNotContain("PS-SET");

        designations.deleteAll(designations.findByProductId(set.getId()));
        assertThat(status(get(detail), "ps_designated")).isEqualTo(404);

        set.getComponents().add(component("PS-ITEM-M"));
        set.setPlanningSet(false);
        products.saveAndFlush(set);
        assertThat(status(get(detail), "ps_maker")).isEqualTo(404);
    }

    @Test
    @DisplayName("지정: 대표 제조사와 중복은 빼고, 항목이 없으면 그대로 두고, 이력에 남긴다")
    void designation() throws Exception {
        Long id = set.getId();
        assertThat(status(update("\"sharedManufacturerIds\":[" + unrelated.getId() + "," + rep.getId() + ","
                + unrelated.getId() + "]"), "ps_admin")).isEqualTo(200);
        assertThat(designations.findByProductId(id)).extracting(ProductSharedManufacturer::getManufacturerId)
                .containsExactly(unrelated.getId());
        assertThat(histories.findByProductIdOrderByModifiedAtDesc(id))
                .anyMatch(h -> "공동 제조사".equals(h.getFieldName()) && UNRELATED.equals(h.getNewValue()));

        assertThat(status(update(null), "ps_admin")).isEqualTo(200);
        assertThat(designations.findByProductId(id)).hasSize(1);

        JsonNode view = json("/api/products/" + id + "/shared-manufacturers", "ps_quality");
        assertThat(view.get("access").asText()).isEqualTo("OWNER");
        assertThat(view.get("designated")).hasSize(1);
        assertThat(view.get("automatic")).hasSize(2);
        assertThat(json("/api/products/" + id + "/shared-manufacturers", "ps_maker").get("designated")).isEmpty();

        designated.setActive(false);
        manufacturers.saveAndFlush(designated);
        assertThat(status(update("\"sharedManufacturerIds\":[" + designated.getId() + "]"), "ps_admin"))
                .isEqualTo(400);
    }

    // ---- 도우미 ----

    private MockHttpServletRequestBuilder update(String extra) {
        Product current = products.findById(set.getId()).orElseThrow();
        SalesChannel channel = channels.findAll().stream().findFirst()
                .orElseGet(() -> channels.save(SalesChannel.builder().name("공동조회채널").build()));
        String body = "{\"itemCode\":\"PS-SET\",\"productName\":\"PS-SET\",\"isPlanningSet\":true,"
                + "\"manufacturerInfo\":{\"id\":" + rep.getId() + "},\"version\":" + current.getVersion()
                + ",\"channels\":[{\"id\":" + channel.getId() + "}]"
                + ",\"components\":[{\"itemCode\":\"PS-ITEM-M\",\"productName\":\"PS-ITEM-M\",\"quantity\":1},"
                + "{\"itemCode\":\"PS-ITEM-O\",\"productName\":\"PS-ITEM-O\",\"quantity\":1}]"
                + (extra == null ? "" : "," + extra) + "}";
        return put("/api/products/" + set.getId()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String role(String account) {
        return switch (account) {
            case "ps_quality" -> "QUALITY";
            case "ps_admin" -> "ADMIN";
            default -> "MANUFACTURER";
        };
    }

    private int status(MockHttpServletRequestBuilder request, String account) throws Exception {
        return mockMvc.perform(request.with(user(account).roles(role(account))).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse().getStatus();
    }

    private String perform(MockHttpServletRequestBuilder request, String account) throws Exception {
        return mockMvc.perform(request.with(user(account).roles(role(account))).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String body(String url, String account) throws Exception {
        return perform(get(url), account);
    }

    private JsonNode json(String url, String account) throws Exception {
        return objectMapper.readTree(body(url, account));
    }

    private List<String> codes(String url, String account) throws Exception {
        List<String> codes = new ArrayList<>();
        json(url, account).get("content").forEach(node -> codes.add(node.get("itemCode").asText()));
        return codes;
    }

    private List<String> rowCodes(String account) throws Exception {
        List<String> codes = new ArrayList<>();
        json("/api/packaging-specs/full/product/" + set.getId(), account).get("components")
                .forEach(node -> codes.add(node.get("bomCode").asText()));
        return codes;
    }

    private String sheetText(String url, String account) throws Exception {
        byte[] bytes = mockMvc.perform(get(url).with(user(account).roles(role(account))))
                .andReturn().getResponse().getContentAsByteArray();
        StringBuilder text = new StringBuilder();
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            workbook.forEach(sheet -> sheet.forEach(line -> line.forEach(cell -> text.append(cell).append('\n'))));
        }
        return text.toString();
    }

    private void role(String key, String menus) {
        Role role = roles.findByRoleKey(key).orElseGet(() -> Role.builder().roleKey(key).displayName(key).build());
        role.setAllowedMenus(menus);
        role.setAllowedPermissions("[\"VIEW_CHANGE_HISTORY\",\"PRODUCT_PACKAGING_VIEW\"]");
        roles.save(role);
    }

    private void account(String username, String role, Manufacturer linked, String company) {
        users.save(User.builder().username(username).password("encoded").name(username)
                .companyName(company).manufacturer(linked).role(role).enabled(true).build());
    }

    private Manufacturer manufacturer(String name) {
        return manufacturers.save(Manufacturer.builder().name(name).active(true).build());
    }

    private Product.ProductBuilder item(String code, Manufacturer manufacturer) {
        return Product.builder().itemCode(code).productName(code).manufacturerInfo(manufacturer)
                .manufacturer(manufacturer.getName()).active(true);
    }

    private static ProductComponent component(String code) {
        return ProductComponent.builder().itemCode(code).productName(code).quantity(1).build();
    }

    private PackagingSpecComponent row(String bomCode, String name, String parent, String remarks) {
        return rows.save(PackagingSpecComponent.builder().specId(setSpec.getId()).bomCode(bomCode)
                .componentName(name).parentItemCode(parent).remarks(remarks).quantity(1).build());
    }
}
