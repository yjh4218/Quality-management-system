package com.example.ims.authz;

import com.example.ims.entity.Brand;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.PackagingMaterial;
import com.example.ims.entity.PackagingSpecComponent;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.entity.Role;
import com.example.ims.entity.SalesChannel;
import com.example.ims.repository.BrandRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.SalesChannelRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import com.example.ims.repository.PackagingSpecComponentRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 부자재 업체명과 제품 변경 이력은 권한 화면에서 각각 켜고 끈다. */
class ProductVendorHistoryToggleTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_VENDOR";
    private static final String VENDOR = "ZQVENDOR";
    private static final String BOXES = "{\"products\":[\"VIEW\",\"EXPORT\"]}";

    @Autowired ProductRepository products;
    @Autowired PackagingSpecificationRepository specs;
    @Autowired PackagingSpecComponentRepository components;

    @Autowired BrandRepository brands;
    @Autowired SalesChannelRepository channels;
    @Autowired ManufacturerRepository manufacturers;
    @Autowired ObjectMapper mapper;

    private static final String PRODUCT_VENDOR = "ZQBOXVENDOR";
    private static final String EDIT_BOXES = "{\"products\":[\"VIEW\",\"EDIT\"]}";

    private Long productId;
    private String code;
    private Long specId;
    private String productRefs;
    private String makerMenus;
    private String makerPermissions;

    /** 사내 시험 역할은 포장 정보를 보는 상태에서 업체명·이력 칸을 확인한다. */
    @Override
    com.example.ims.entity.Role saveRole(String key, String menusJson, String permsJson) {
        if (ROLE.equals(key)) {
            permsJson = "[]".equals(permsJson) ? "[\"PRODUCT_PACKAGING_VIEW\"]"
                    : permsJson.replaceFirst("\\[", "[\"PRODUCT_PACKAGING_VIEW\",");
        }
        return super.saveRole(key, menusJson, permsJson);
    }

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(ROLE, BOXES, "[]");
        saveUser("pf_vendor", ROLE, "당사");
        code = "PV-" + UUID.randomUUID().toString().substring(0, 8);
        Manufacturer mfr = manufacturers.save(Manufacturer.builder().name(code + "-M").active(true).build());
        Brand brand = brands.save(Brand.builder().name(code + "-B").build());
        SalesChannel channel = channels.save(SalesChannel.builder().name(code + "-C").build());
        productRefs = "\"manufacturerInfo\":{\"id\":" + mfr.getId() + "},\"brand\":{\"id\":" + brand.getId()
                + "},\"channels\":[{\"id\":" + channel.getId() + "}],\"components\":[]";
        Product product = products.save(Product.builder().itemCode(code).productName(code).active(true)
                .manufacturerInfo(mfr).brand(brand).channels(new ArrayList<>(List.of(channel)))
                .packagingMaterial(PackagingMaterial.builder().manufacturerContainer(PRODUCT_VENDOR)
                        .materialBody("PET").build())
                .build());
        productId = product.getId();
        PackagingSpecification spec = specs.save(PackagingSpecification.builder().product(product).version(1).build());
        PackagingSpecComponent component = new PackagingSpecComponent();
        component.setSpecId(spec.getId());
        specId = spec.getId();
        component.setComponentName("cap");
        component.setSupplier(VENDOR);
        components.save(component);
    }

    @Test
    @DisplayName("업체명 권한을 끄면 상세 응답과 엑셀에서 빠지고 켜면 나온다")
    void vendorName() throws Exception {
        for (boolean on : new boolean[] {false, true}) {
            saveRole(ROLE, BOXES, on ? "[\"PRODUCT_VENDOR_VIEW\"]" : "[]");
            String full = body(get("/api/packaging-specs/full/product/{id}", productId));
            assertThat(full).contains("cap");
            assertThat(full.contains(VENDOR)).as("상세 " + on).isEqualTo(on);
            assertThat(excel().contains(VENDOR)).as("엑셀 " + on).isEqualTo(on);
        }
    }

    @Test
    @DisplayName("변경 이력은 조회 칸과 이력 권한이 모두 있어야 나온다")
    void history() throws Exception {
        saveRole(ROLE, BOXES, "[]");
        assertThat(status(get("/api/products/{id}/history", productId))).isEqualTo(403);
        saveRole(ROLE, BOXES, "[\"VIEW_CHANGE_HISTORY\"]");
        assertThat(status(get("/api/products/{id}/history", productId))).isEqualTo(200);
        saveRole(ROLE, "{}", "[\"VIEW_CHANGE_HISTORY\"]");
        assertThat(status(get("/api/products/{id}/history", productId))).isEqualTo(403);
    }

    @AfterEach
    void restoreMakerRole() {
        if (makerMenus != null) {
            saveRole("ROLE_MANUFACTURER", makerMenus, makerPermissions);
        }
    }

    @Test
    @DisplayName("업체명 권한을 끄면 제품 상세·목록·검색에서 빠지고 켜면 나온다")
    void productVendorName() throws Exception {
        for (boolean on : new boolean[] {false, true}) {
            saveRole(ROLE, BOXES, on ? "[\"PRODUCT_VENDOR_VIEW\"]" : "[]");
            for (String url : List.of("/api/products/" + productId, "/api/products?size=50&itemCode=" + code,
                    "/api/products/search?size=50&itemCode=" + code)) {
                String response = body(get(url));
                assertThat(response).as(url).contains(code);
                assertThat(response.contains(PRODUCT_VENDOR)).as(url + " " + on).isEqualTo(on);
            }
        }
    }

    @Test
    @DisplayName("업체명을 못 보는 계정이 저장해도 제품과 사양서의 업체명이 남는다")
    void vendorNameKeptOnSave() throws Exception {
        saveRole(ROLE, EDIT_BOXES, "[]");
        String update = "{\"itemCode\":\"" + code + "\",\"productName\":\"" + code + "\"," + productRefs
                + ",\"packagingMaterial\":{\"materialBody\":\"PE\"}}";
        assertThat(status(json(put("/api/products/{id}", productId), update))).isEqualTo(200);
        PackagingMaterial stored = products.findById(productId).orElseThrow().getPackagingMaterial();
        assertThat(stored.getMaterialBody()).isEqualTo("PE");
        assertThat(stored.getManufacturerContainer()).isEqualTo(PRODUCT_VENDOR);

        ObjectNode full = (ObjectNode) mapper.readTree(body(get("/api/packaging-specs/full/product/{id}", productId)));
        ((ObjectNode) full.get("components").get(0)).put("componentName", "renamed");
        assertThat(status(json(post("/api/packaging-specs/save-full"), mapper.writeValueAsString(full))))
                .isEqualTo(200);
        assertThat(components.findBySpecId(specId)).singleElement().satisfies(saved -> {
            assertThat(saved.getComponentName()).isEqualTo("renamed");
            assertThat(saved.getSupplier()).isEqualTo(VENDOR);
        });
    }

    @Test
    @DisplayName("제품 등록·수정·업로드는 제품 편집 칸을 켜면 되고 끄면 닫힌다")
    void productWriteFollowsEditBox() throws Exception {
        String update = "{\"itemCode\":\"" + code + "\",\"productName\":\"" + code + "\"," + productRefs + "}";
        String create = update.replace(code + "\",", code + "-N\",");
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes());
        for (boolean on : new boolean[] {false, true}) {
            saveRole(ROLE, on ? EDIT_BOXES : BOXES, "[\"PRODUCT_MASTER_MANAGE\"]");
            int expected = on ? 200 : 403;
            assertThat(status(json(put("/api/products/{id}", productId), update))).as("수정 " + on).isEqualTo(expected);
            assertThat(status(json(post("/api/products"), create))).as("등록 " + on).isEqualTo(expected);
            assertThat(status(multipart("/api/products/upload").file(file)) != 403).as("업로드 " + on).isEqualTo(on);
            assertThat(status(multipart("/api/products/upload-ingredients").file(file)) != 403)
                    .as("성분 파일 " + on).isEqualTo(on);
        }
    }

    @Test
    @DisplayName("제조사는 칸을 켜도 업로드와 BOM 요약을 쓸 수 없다")
    void makerStaysClosed() throws Exception {
        Role maker = roles.findByRoleKey("ROLE_MANUFACTURER").orElseThrow();
        makerMenus = maker.getAllowedMenus();
        makerPermissions = maker.getAllowedPermissions();
        saveRole("ROLE_MANUFACTURER", "{\"products\":[\"VIEW\",\"EDIT\"],\"qualityPhotoAudit\":[\"EDIT\"],"
                + "\"manufacturers\":[\"EDIT\"]}", "[]");
        saveUser("pf_maker", "ROLE_MANUFACTURER", "타사");
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes());

        assertThat(mockMvc.perform(as("pf_maker", multipart("/api/products/upload").file(file))).andReturn()
                .getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(as("pf_maker", get("/api/packaging-specs/product-bom-summary"))).andReturn()
                .getResponse().getStatus()).isEqualTo(403);
        saveRole(ROLE, BOXES, "[]");
        assertThat(status(get("/api/packaging-specs/product-bom-summary"))).isEqualTo(200);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private int status(MockHttpServletRequestBuilder builder) throws Exception {
        return send(builder).getResponse().getStatus();
    }

    private String body(MockHttpServletRequestBuilder builder) throws Exception {
        return send(builder).getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private MvcResult send(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(as("pf_vendor", builder)).andReturn();
    }

    private String excel() throws Exception {
        byte[] bytes = send(get("/api/packaging-specs/export-excel/{id}", productId)).getResponse().getContentAsByteArray();
        StringBuilder text = new StringBuilder();
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            book.forEach(sheet -> sheet.forEach(row -> row.forEach(cell -> text.append(cell).append('\n'))));
        }
        return text.toString();
    }
}
