package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 편집·삭제 권한을 가진 제조사 계정도 자사 품목만 변경한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ManufacturerWriteScopeTest {

    private static final String MINE = "쓰기자사";
    private static final String THEIRS = "쓰기타사";
    private static final long MISSING = 999_999L;

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private ProductRepository products;
    @Autowired private ManufacturerRepository manufacturers;
    @Autowired private PackagingSpecificationRepository specs;
    @Autowired private PackagingSpecComponentRepository rows;
    @Autowired private PackagingMethodImageRepository images;
    @Autowired private MedicalDeviceProductRepository devices;
    @Autowired private ProductSharedManufacturerRepository designations;
    @Autowired private org.springframework.cache.CacheManager cacheManager;
    @Autowired private com.example.ims.service.PermissionService permissions;

    private Manufacturer mine;
    private Manufacturer theirs;
    private Product own;
    private Product other;
    private Product shared;
    private PackagingSpecification ownSpec;
    private PackagingSpecification otherSpec;
    private PackagingSpecification sharedSpec;
    private PackagingMethodImage ownImage;
    private PackagingMethodImage otherImage;
    private String account = "ws_maker";
    private String accountRole = "ROLE_MANUFACTURER";

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        permissions.invalidateCache();
        Role role = roles.findByRoleKey("ROLE_MANUFACTURER")
                .orElseGet(() -> Role.builder().roleKey("ROLE_MANUFACTURER").displayName("제조사").build());
        role.setAllowedMenus("{\"products\":[\"VIEW\",\"EDIT\",\"DELETE\"],\"medicalDevices\":[\"VIEW\"]}");
        role.setAllowedPermissions("[\"PRODUCT_MASTER_MANAGE\"]");
        roles.save(role);

        mine = manufacturers.save(Manufacturer.builder().name(MINE).active(true).build());
        theirs = manufacturers.save(Manufacturer.builder().name(THEIRS).active(true).build());
        users.save(User.builder().username("ws_maker").password("encoded").name("ws_maker").companyName(MINE)
                .manufacturer(mine).role("ROLE_MANUFACTURER").enabled(true).build());

        own = products.save(product("WS-OWN", mine).build());
        other = products.save(product("WS-OTHER", theirs).build());
        shared = products.save(product("WS-SET", theirs).isPlanningSet(true).components(new ArrayList<>()).build());
        designations.save(new ProductSharedManufacturer(null, shared.getId(), mine.getId(), "ws",
                java.time.LocalDateTime.now()));

        ownSpec = spec(own);
        otherSpec = spec(other);
        sharedSpec = spec(shared);
        ownImage = image(ownSpec);
        otherImage = image(otherSpec);
    }

    @Test
    @DisplayName("포장사양 저장: 제조사는 자사·타사 모두 저장할 수 없다")
    void saveSpecs() throws Exception {
        for (Long target : List.of(other.getId(), shared.getId(), MISSING)) {
            String body = "{\"product\":{\"id\":" + target + "}}";
            assertThat(status(json(post("/api/packaging-specs"), body))).isEqualTo(403);
            assertThat(status(json(post("/api/packaging-specs/save-full"), "{\"spec\":" + body + "}"))).isEqualTo(403);
        }
        // 사양서 번호와 품목 번호가 서로 다른 품목을 가리키는 요청
        for (Long specId : List.of(otherSpec.getId(), sharedSpec.getId(), MISSING)) {
            assertThat(status(json(post("/api/packaging-specs/save-full"),
                    "{\"spec\":{\"id\":" + specId + ",\"product\":{\"id\":" + own.getId() + "}}}"))).isEqualTo(403);
        }
        // 다른 품목 BOM 행 번호를 실은 저장
        assertThat(status(json(post("/api/packaging-specs"),
                "{\"product\":{\"id\":" + own.getId() + "},\"bomItems\":[{\"id\":1}]}"))).isEqualTo(403);
        assertThat(status(json(post("/api/packaging-specs/save-full"),
                "{\"spec\":{\"product\":{\"id\":" + own.getId() + "}},\"components\":[]}"))).isEqualTo(403);
        assertThat(specs.findByProductId(other.getId())).extracting(PackagingSpecification::getId)
                .containsExactly(otherSpec.getId());
    }

    @Test
    @DisplayName("사진·도면·복사: 제조사는 할 수 없다")
    void images() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});
        MockMultipartFile files = new MockMultipartFile("files", "a.png", "image/png", new byte[] {1});
        for (Long specId : List.of(otherSpec.getId(), sharedSpec.getId(), MISSING)) {
            assertThat(status(multipart("/api/packaging-specs/" + specId + "/method-images/batch-upload").file(files)))
                    .isEqualTo(403);
            assertThat(status(multipart("/api/packaging-specs/" + specId + "/label-image").file(file)
                    .param("labelType", "inbox"))).isEqualTo(403);
            assertThat(status(json(post("/api/packaging-specs/" + specId + "/3d-snapshot"), "{}"))).isEqualTo(403);
            assertThat(status(post("/api/packaging-specs/" + specId + "/method-images/copy-from/" + ownSpec.getId())))
                    .isEqualTo(403);
            assertThat(status(post("/api/packaging-specs/" + ownSpec.getId() + "/method-images/copy-from/" + specId)))
                    .isEqualTo(403);
        }
        for (String source : List.of("WS-OTHER", "WS-SET", "WS-NONE")) {
            assertThat(status(post("/api/packaging-specs/" + ownSpec.getId()
                    + "/method-images/copy-from-product/" + source))).as(source).isEqualTo(403);
        }
        for (Long imageId : List.of(otherImage.getId(), MISSING)) {
            assertThat(status(json(put("/api/packaging-specs/method-images/" + imageId), "{}"))).isEqualTo(403);
            assertThat(status(delete("/api/packaging-specs/method-images/" + imageId))).isEqualTo(403);
            assertThat(status(post("/api/packaging-specs/method-images/" + imageId + "/restore"))).isEqualTo(403);
        }
        assertThat(status(json(put("/api/packaging-specs/method-images/" + ownImage.getId()), "{}"))).isEqualTo(403);
        assertThat(status(post("/api/packaging-specs/" + ownSpec.getId() + "/method-images/copy-from-product/WS-OWN")))
                .isEqualTo(403);
        assertThat(images.findActiveBySpecId(otherSpec.getId())).hasSize(1);
    }

    @Test
    @DisplayName("부서만 제조사인 계정도 자사 것만 보고 바꾼다")
    void departmentAccount() throws Exception {
        role("ROLE_SALES");
        users.save(User.builder().username("ws_dept").password("encoded").name("ws_dept").companyName(MINE)
                .department("제조사").role("ROLE_SALES").enabled(true).build());
        MedicalDeviceProduct ownDevice = devices.save(device("WS-DEV-1", MINE));
        MedicalDeviceProduct otherDevice = devices.save(device("WS-DEV-2", THEIRS));
        account = "ws_dept";
        accountRole = "ROLE_SALES";

        for (String url : List.of("/api/products?size=50", "/api/products/search?size=50",
                "/api/medical-devices?size=50")) {
            assertThat(body(get(url))).as(url).doesNotContain("WS-OTHER", "WS-DEV-2");
        }
        assertThat(body(get("/api/products?size=50"))).contains("WS-OWN");
        assertThat(status(get("/api/products/" + own.getId()))).isEqualTo(200);
        assertThat(status(get("/api/products/" + other.getId()))).isEqualTo(404);
        assertThat(status(get("/api/packaging-specs/product/" + other.getId()))).isEqualTo(403);
        assertThat(status(get("/api/medical-devices/" + ownDevice.getId()))).isEqualTo(200);
        assertThat(status(get("/api/medical-devices/" + otherDevice.getId()))).isEqualTo(404);
        assertThat(body(get("/api/packaging-specs/product-bom-summary"))).doesNotContain("WS-OTHER");
        assertThat(status(json(post("/api/packaging-specs/save-full"),
                "{\"spec\":{\"product\":{\"id\":" + other.getId() + "}}}"))).isEqualTo(403);
    }

    @Test
    @DisplayName("BOM 요약: 자사 품목의 행만 나온다")
    void bomSummary() throws Exception {
        for (PackagingSpecification target : List.of(ownSpec, otherSpec, sharedSpec)) {
            rows.save(PackagingSpecComponent.builder().specId(target.getId())
                    .bomCode("BOM-" + target.getProduct().getItemCode()).componentName("행").quantity(1).build());
        }
        assertThat(body(get("/api/packaging-specs/product-bom-summary")))
                .contains("BOM-WS-OWN").doesNotContain("BOM-WS-OTHER", "BOM-WS-SET");
        for (Long target : List.of(other.getId(), shared.getId(), MISSING)) {
            assertThat(body(get("/api/packaging-specs/product-bom-summary?productId=" + target))).isEqualTo("[]");
        }
    }

    @Test
    @DisplayName("의료기기: 제조사는 등록·수정·삭제할 수 없다")
    void medicalDevices() throws Exception {
        MedicalDeviceProduct ownDevice = devices.save(device("WS-DEV-1", MINE));
        MedicalDeviceProduct otherDevice = devices.save(device("WS-DEV-2", THEIRS));
        for (Long id : List.of(otherDevice.getId(), MISSING)) {
            int update = status(json(put("/api/medical-devices/" + id), deviceJson("WS-DEV-2", MINE)));
            int remove = status(delete("/api/medical-devices/" + id));
            assertThat(update).isEqualTo(remove).isBetween(400, 499);
        }
        assertThat(status(json(put("/api/medical-devices/" + ownDevice.getId()), deviceJson("WS-DEV-1", THEIRS))))
                .isEqualTo(403);
        assertThat(status(json(post("/api/medical-devices"), deviceJson("WS-DEV-3", THEIRS)))).isEqualTo(403);
        assertThat(status(json(put("/api/medical-devices/" + ownDevice.getId()), deviceJson("WS-DEV-1", MINE))))
                .isEqualTo(403);
        assertThat(status(delete("/api/medical-devices/" + ownDevice.getId()))).isEqualTo(403);
        assertThat(devices.findById(otherDevice.getId()).orElseThrow().getProductName()).isEqualTo("WS-DEV-2");
    }

    @Test
    @DisplayName("제품: 제조사는 수정·삭제할 수 없다")
    void productWrites() throws Exception {
        for (Long id : List.of(other.getId(), shared.getId(), MISSING)) {
            assertThat(status(json(put("/api/products/" + id), productJson("WS-X", mine)))).isEqualTo(403);
            assertThat(status(delete("/api/products/" + id))).isEqualTo(403);
        }
        assertThat(status(json(put("/api/products/" + own.getId()), productJson("WS-OWN", theirs)))).isEqualTo(403);
        assertThat(products.findById(own.getId()).orElseThrow().getManufacturerInfo().getId()).isEqualTo(mine.getId());
        assertThat(status(delete("/api/products/" + own.getId()))).isEqualTo(403);
    }

    private void role(String key) {
        Role role = roles.findByRoleKey(key).orElseGet(() -> Role.builder().roleKey(key).displayName(key).build());
        role.setAllowedMenus("{\"products\":[\"VIEW\",\"EDIT\",\"DELETE\"],\"medicalDevices\":[\"VIEW\"]}");
        roles.save(role);
    }

    private Product.ProductBuilder product(String code, Manufacturer manufacturer) {
        return Product.builder().itemCode(code).productName(code).manufacturerInfo(manufacturer)
                .manufacturer(manufacturer.getName()).active(true);
    }

    private PackagingSpecification spec(Product product) {
        return specs.save(PackagingSpecification.builder().product(product).version(1).build());
    }

    private PackagingMethodImage image(PackagingSpecification spec) {
        return images.save(PackagingMethodImage.builder().packagingSpecId(spec.getId())
                .imageUrl("/uploads/ws.png").imagePath("/uploads/ws.png").displayOrder(1000.0).build());
    }

    private static MedicalDeviceProduct device(String code, String manufacturer) {
        return MedicalDeviceProduct.builder().itemCode(code).productName(code).manufacturer(manufacturer)
                .active(true).build();
    }

    private static String deviceJson(String code, String manufacturer) {
        return "{\"itemCode\":\"" + code + "\",\"productName\":\"" + code + "\",\"manufacturer\":\"" + manufacturer
                + "\",\"deviceClassification\":\"CLASS_1\"}";
    }

    private static String productJson(String code, Manufacturer manufacturer) {
        return "{\"itemCode\":\"" + code + "\",\"productName\":\"" + code + "\",\"manufacturerInfo\":{\"id\":"
                + manufacturer.getId() + "}}";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private org.springframework.test.web.servlet.MvcResult send(MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.with(user(account).authorities(
                        new SimpleGrantedAuthority(accountRole),
                        new SimpleGrantedAuthority("MENU_PRODUCTS_EDIT"),
                        new SimpleGrantedAuthority("MENU_PRODUCTS_DELETE")))
                        .with(csrf()).header("Origin", "https://qms-test.kro.kr"))
                .andReturn();
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return send(request).getResponse().getStatus();
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return send(request).getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
