package com.example.ims.authz;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.PackagingMaterial;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserPermissionOverrideRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 포장 정보 조회 권한: 응답에서 빠지고, 권한 없는 저장에도 저장된 자료는 남는다. */
class PackagingPermissionTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PKG_STAFF";
    private static final String MENUS = "{\"products\":[\"VIEW\",\"EDIT\",\"EXPORT\"],\"claims\":[\"VIEW\"]}";

    @Autowired UserPermissionOverrideRepository overrides;
    @Autowired ManufacturerRepository manufacturers;
    @Autowired ProductRepository products;
    @Autowired ObjectMapper json;
    @Autowired com.example.ims.repository.PackagingSpecificationRepository specs;
    @Autowired com.example.ims.repository.SalesChannelRepository salesChannels;

    private User account(String name, String roleKey, String permissions) {
        seedRoles();
        saveRole(roleKey, MENUS, permissions);
        saveUser("pkg_admin", "ROLE_ADMIN", "더파운더즈");
        User user = saveUser(name, roleKey, "더파운더즈");
        overrides.deleteAll(overrides.findByUserIdAndDeletedFalse(user.getId()));
        permissionService.forgetOverrides(user.getId());
        return user;
    }

    private Manufacturer manufacturer(String name) {
        return manufacturers.findAll().stream().filter(m -> name.equals(m.getName())).findFirst()
                .orElseGet(() -> manufacturers.save(Manufacturer.builder().name(name).build()));
    }

    private Product product(String code) {
        Manufacturer maker = manufacturer("PKG가나제조");
        PackagingMaterial material = new PackagingMaterial();
        material.setMaterialBody("PET-BODY");
        material.setManufacturerContainer("용기업체");
        return products.save(Product.builder().itemCode(code).productName(code).active(true)
                .manufacturer(maker.getName()).manufacturerInfo(maker).channels(new ArrayList<>())
                .packagingMaterial(material)
                .packagingCertificates(new ArrayList<>(List.of("/uploads/pkg-cert.pdf")))
                .build());
    }

    private String body(User user, String url) throws Exception {
        permissionService.forgetOverrides(user.getId());
        return mockMvc.perform(as(user.getUsername(), get(url))).andReturn().getResponse().getContentAsString();
    }

    private int status(User user, String url) throws Exception {
        permissionService.forgetOverrides(user.getId());
        return mockMvc.perform(as(user.getUsername(), get(url))).andReturn().getResponse().getStatus();
    }

    private int override(User target, String effect) throws Exception {
        Map<String, String> item = Map.of("menuKey", "PRODUCT_PACKAGING_VIEW", "action", "MANAGE",
                "effect", effect, "reason", "담당 변경");
        int status = mockMvc.perform(as("pkg_admin", put("/api/admin/users/" + target.getId() + "/permissions"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", List.of(item), "reason", "원래대로"))))
                .andReturn().getResponse().getStatus();
        permissionService.forgetOverrides(target.getId());
        return status;
    }

    private void assertStored(Long productId) {
        assertThat(jdbc.queryForObject("SELECT material_body FROM products WHERE id = ?", String.class, productId))
                .isEqualTo("PET-BODY");
        assertThat(jdbc.queryForList(
                "SELECT certificate_path FROM product_packaging_certificates WHERE product_id = ?", String.class, productId))
                .containsExactly("/uploads/pkg-cert.pdf");
    }

    @Test
    @DisplayName("권한 없는 계정이 저장해도 포장 자료와 증빙 파일이 남는다")
    void savingWithoutPermissionKeepsData() throws Exception {
        User user = account("pkg_save", ROLE, "[]");
        Product product = product("PKG-SAVE");
        String url = "/api/products/" + product.getId();
        ObjectNode received = (ObjectNode) json.readTree(body(user, url));
        assertThat(received.has("packagingMaterial")).isFalse();
        assertThat(received.has("packagingCertificates")).isFalse();

        received.put("productName", "PKG-SAVE 수정");
        received.putObject("packagingMaterial").put("materialBody", "");
        received.putArray("packagingCertificates");
        var channel = salesChannels.save(com.example.ims.entity.SalesChannel.builder().name("PKG-CH").build());
        received.putArray("channels").addObject().put("id", channel.getId());
        var response = mockMvc.perform(as(user.getUsername(), put(url))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(received)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        assertThat(products.findById(product.getId()).orElseThrow().getProductName()).isEqualTo("PKG-SAVE 수정");
        assertStored(product.getId());
    }

    @Test
    @DisplayName("켬·끔과 계정별 추가·차단이 응답과 포장 전용 조회에 적용된다")
    void onOffAndOverrides() throws Exception {
        Product product = product("PKG-VIEW");
        String url = "/api/products/" + product.getId();
        String full = "/api/packaging-specs/full/product/" + product.getId();
        String specs = "/api/packaging-specs/product/" + product.getId();
        User a = account("pkg_a", ROLE, "[]");
        User b = account("pkg_b", ROLE, "[]");

        assertThat(body(a, url)).doesNotContain("PET-BODY", "pkg-cert");
        assertThat(body(a, "/api/products")).doesNotContain("PET-BODY", "pkg-cert");
        assertThat(status(a, full)).isEqualTo(403);
        assertThat(status(a, specs)).isEqualTo(403);
        assertThat(status(a, "/api/packaging-specs/export-excel/" + product.getId())).isEqualTo(403);

        assertThat(override(a, "ALLOW")).isEqualTo(200);
        assertThat(body(a, url)).contains("PET-BODY", "pkg-cert");
        assertThat(status(a, full)).isEqualTo(200);
        assertThat(status(b, full)).isEqualTo(403);

        saveRole(ROLE, MENUS, "[\"PRODUCT_PACKAGING_VIEW\"]");
        assertThat(body(b, url)).contains("PET-BODY");
        assertThat(override(b, "DENY")).isEqualTo(200);
        assertThat(body(b, url)).doesNotContain("PET-BODY", "pkg-cert");
        assertThat(status(b, specs)).isEqualTo(403);
    }

    @Test
    @DisplayName("제조사는 기본으로 안 보이고, 켜도 자사 품목만 본다")
    void makers() throws Exception {
        Product product = product("PKG-MAKER");
        seedRoles();
        saveUser("pkg_admin", "ROLE_ADMIN", "더파운더즈");
        User mine = saveUser("pkg_maker", "ROLE_MANUFACTURER", "PKG가나제조");
        User other = saveUser("pkg_other", "ROLE_MANUFACTURER", "PKG다라제조");
        manufacturer("PKG다라제조");
        String url = "/api/products/" + product.getId();
        String full = "/api/packaging-specs/full/product/" + product.getId();

        assertThat(body(mine, url)).contains("PKG-MAKER").doesNotContain("PET-BODY", "pkg-cert");
        assertThat(status(mine, full)).isEqualTo(403);
        assertThat(override(mine, "ALLOW")).isEqualTo(200);
        assertThat(override(other, "ALLOW")).isEqualTo(200);
        assertThat(body(mine, url)).contains("PET-BODY");
        assertThat(status(mine, full)).isEqualTo(200);
        assertThat(body(other, url)).doesNotContain("PET-BODY", "pkg-cert");
        assertThat(status(other, full)).isNotEqualTo(200);
    }

    @Test
    @DisplayName("제품 엑셀의 포장사양 열은 권한이 있을 때만 채운다")
    void productExport() throws Exception {
        Product product = product("PKG-XLS");
        specs.save(com.example.ims.entity.PackagingSpecification.builder()
                .product(product).version(1).containerMarkingText("PKG-MARK").build());
        User user = account("pkg_xls", ROLE, "[]");
        String url = "/api/products/export?itemCode=PKG-XLS";
        assertThat(sheet(user, url)).contains("PKG-XLS").doesNotContain("PKG-MARK");
        assertThat(override(user, "ALLOW")).isEqualTo(200);
        assertThat(sheet(user, url)).contains("PKG-MARK");
    }

    private String sheet(User user, String url) throws Exception {
        permissionService.forgetOverrides(user.getId());
        byte[] bytes = mockMvc.perform(as(user.getUsername(), get(url))).andReturn().getResponse().getContentAsByteArray();
        StringBuilder text = new StringBuilder();
        try (var workbook = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(bytes))) {
            workbook.forEach(s -> s.forEach(line -> line.forEach(cell -> text.append(cell).append('\n'))));
        }
        return text.toString();
    }

    @Test
    @DisplayName("업체명 권한 없이 저장해도 부자재 업체명이 남는다")
    void savingWithoutVendorPermission() throws Exception {
        User user = account("pkg_vendor", ROLE + "_V", "[\"PRODUCT_PACKAGING_VIEW\"]");
        Product product = product("PKG-VENDOR");
        String url = "/api/products/" + product.getId();
        ObjectNode received = (ObjectNode) json.readTree(body(user, url));
        var channel = salesChannels.save(com.example.ims.entity.SalesChannel.builder().name("PKG-CH-V").build());
        received.putArray("channels").addObject().put("id", channel.getId());
        var response = mockMvc.perform(as(user.getUsername(), put(url))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(received)))
                .andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT manufacturer_container FROM products WHERE id = ?",
                String.class, product.getId())).isEqualTo("용기업체");
    }

    @Test
    @DisplayName("BOM 조회 화면의 요약은 그 화면의 칸으로 열린다")
    void bomScreenKeepsSummary() throws Exception {
        seedRoles();
        saveRole("ROLE_PKG_BOM", "{\"productBomInquiry\":[\"VIEW\"]}", "[]");
        User user = saveUser("pkg_bom", "ROLE_PKG_BOM", "더파운더즈");
        assertThat(status(user, "/api/packaging-specs/product-bom-summary")).isEqualTo(200);
    }
}
