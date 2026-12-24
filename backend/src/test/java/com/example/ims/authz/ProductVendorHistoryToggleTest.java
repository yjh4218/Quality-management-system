package com.example.ims.authz;

import com.example.ims.entity.PackagingSpecComponent;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** 부자재 업체명과 제품 변경 이력은 권한 화면에서 각각 켜고 끈다. */
class ProductVendorHistoryToggleTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_VENDOR";
    private static final String VENDOR = "ZQVENDOR";
    private static final String BOXES = "{\"products\":[\"VIEW\",\"EXPORT\"]}";

    @Autowired ProductRepository products;
    @Autowired PackagingSpecificationRepository specs;
    @Autowired PackagingSpecComponentRepository components;

    private Long productId;

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole(ROLE, BOXES, "[]");
        saveUser("pf_vendor", ROLE, "당사");
        String code = "PV-" + UUID.randomUUID().toString().substring(0, 8);
        Product product = products.save(Product.builder().itemCode(code).productName(code).active(true).build());
        productId = product.getId();
        PackagingSpecification spec = specs.save(PackagingSpecification.builder().product(product).version(1).build());
        PackagingSpecComponent component = new PackagingSpecComponent();
        component.setSpecId(spec.getId());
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
