package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.example.ims.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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

/** 제조사 계정이 저장하는 파일 경로는 기존 값이거나 자사가 올린 파일이어야 한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ManufacturerFilePathTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private ProductRepository products;
    @Autowired private ManufacturerRepository manufacturers;
    @Autowired private PackagingSpecificationRepository specs;
    @Autowired private PackagingMethodImageRepository images;
    @Autowired private StoredFileRepository storedFiles;
    @Autowired private SalesChannelRepository channels;
    @Autowired private BrandRepository brands;
    @Autowired private FileStorageService fileStorage;
    @Autowired private org.springframework.cache.CacheManager cacheManager;
    @Autowired private com.example.ims.service.PermissionService permissions;

    private Manufacturer mine;
    private Product own;
    private PackagingSpecification spec;
    private PackagingMethodImage image;
    private Brand brand;
    private SalesChannel channel;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        permissions.invalidateCache();
        Role role = roles.findByRoleKey("ROLE_MANUFACTURER")
                .orElseGet(() -> Role.builder().roleKey("ROLE_MANUFACTURER").displayName("제조사").build());
        role.setAllowedMenus("{\"products\":[\"VIEW\",\"EDIT\",\"DELETE\"]}");
        role.setAllowedPermissions("[\"PRODUCT_MASTER_MANAGE\"]");
        roles.save(role);

        mine = manufacturers.save(Manufacturer.builder().name("경로자사").active(true).build());
        Manufacturer theirs = manufacturers.save(Manufacturer.builder().name("경로타사").active(true).build());
        users.save(User.builder().username("fp_maker").password("encoded").name("fp_maker").companyName("경로자사")
                .manufacturer(mine).role("ROLE_MANUFACTURER").enabled(true).build());

        brand = brands.save(Brand.builder().name("경로브랜드").build());
        channel = channels.save(SalesChannel.builder().name("경로채널").build());
        stored("mine.png", mine.getId());
        stored("mine2.png", mine.getId());
        stored("theirs.png", theirs.getId());
        stored("theirs2.png", theirs.getId());
        stored("internal.png", null);
        stored("internal2.png", null);
        stored("pkg_3d_theirs.png", theirs.getId());

        own = products.save(Product.builder().itemCode("FP-OWN").productName("FP-OWN").manufacturerInfo(mine)
                .manufacturer(mine.getName()).brand(brand).channels(new ArrayList<>(List.of(channel)))
                .imagePaths(new ArrayList<>(List.of("/uploads/internal.png", "/uploads/theirs.png")))
                .active(true).build());
        spec = specs.save(PackagingSpecification.builder().product(own).version(1)
                .markingLocationImage("/uploads/internal.png").build());
        image = images.save(PackagingMethodImage.builder().packagingSpecId(spec.getId())
                .imageUrl("/uploads/internal.png").imagePath("/uploads/internal.png").displayOrder(1000.0).build());
    }

    @Test
    @DisplayName("제품: 기존 값과 자사 파일은 저장되고 타사·주인 없는 파일은 거부한다")
    void productPaths() throws Exception {
        // theirs.png·internal.png 는 이 품목에 이미 있는 값이므로 다른 경로로 확인한다.
        for (String bad : List.of("/uploads/theirs2.png", "/uploads/internal2.png", "/uploads/none.png",
                "\\\\uploads\\\\theirs2.png", "https://example.com/uploads/theirs2.png?a=/uploads/mine.png",
                "/uploads/mine.png/../theirs2.png", "/uploads/MINE.png")) {
            assertThat(status(json(put("/api/products/" + own.getId()), product("\"certStandard\":\"" + bad + "\""))))
                    .as(bad).isEqualTo(403);
        }
        assertThat(status(json(put("/api/products/" + own.getId()),
                product("\"certStandard\":\"/uploads/mine.png\",\"imagePaths\":[\"/uploads/internal.png\"]"))))
                .isEqualTo(200);
        // 교체로 빠진 파일이 타사 것이면 남긴다.
        assertThat(storedFiles.findByFilePath("theirs.png")).isPresent();
    }

    @Test
    @DisplayName("제품: 교체한 자사 파일은 지운다")
    void ownOldFileIsDeleted() throws Exception {
        own.setCertMsds("/uploads/mine.png");
        products.saveAndFlush(own);
        assertThat(status(json(put("/api/products/" + own.getId()), product("\"certMsds\":\"/uploads/mine2.png\""))))
                .isEqualTo(200);
        assertThat(storedFiles.findByFilePath("mine.png")).isEmpty();
        assertThat(storedFiles.findByFilePath("internal.png")).isPresent();
    }

    @Test
    @DisplayName("포장사양·구성품 행·사진: 새 경로는 자사 파일만 받는다")
    void specPaths() throws Exception {
        String head = "{\"spec\":{\"id\":" + spec.getId() + ",\"product\":{\"id\":" + own.getId() + "}";
        for (String body : List.of(head + ",\"inboxLabelImage\":\"/uploads/theirs2.png\"}}",
                head + "},\"components\":[{\"componentName\":\"행\",\"imagePath\":\"/uploads/none.png\"}]}",
                head + "},\"methodImages\":[{\"imageUrl\":\"/uploads/none.png\",\"packagingSpecId\":1}]}")) {
            assertThat(status(json(post("/api/packaging-specs/save-full"), body))).as(body).isEqualTo(403);
        }
        assertThat(status(json(post("/api/packaging-specs"), "{\"product\":{\"id\":" + own.getId()
                + "},\"palletLabelImage\":\"/uploads/none.png\"}"))).isEqualTo(403);
        assertThat(status(json(put("/api/packaging-specs/method-images/" + image.getId()),
                "{\"thumbnailUrl\":\"/uploads/none.png\"}"))).isEqualTo(403);
        assertThat(status(json(post("/api/packaging-specs/save-full"), head
                + ",\"markingLocationImage\":\"/uploads/internal.png\",\"inboxLabelImage\":\"/uploads/mine.png\"},"
                + "\"components\":[{\"componentName\":\"행\",\"imagePath\":\"/uploads/mine2.png\"}]}")))
                .isEqualTo(200);
    }

    @Test
    @DisplayName("제조사가 올린 파일은 그대로 저장할 수 있다")
    void uploadThenSave() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "photo.png", "image/png",
                java.util.Base64.getDecoder().decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="));
        String response = send(multipart("/api/packaging-specs/" + spec.getId() + "/label-image").file(file)
                .param("labelType", "outbox")).getResponse().getContentAsString(StandardCharsets.UTF_8);
        String url = response.replaceAll(".*\"fileUrl\":\"([^\"]+)\".*", "$1");
        try {
            assertThat(url).startsWith("/uploads/");
            assertThat(status(json(put("/api/products/" + own.getId()), product("\"certFunction\":\"" + url + "\""))))
                    .isEqualTo(200);
        } finally {
            fileStorage.deleteFile(url);
        }
    }

    private void stored(String path, Long owner) {
        storedFiles.save(StoredFile.builder().filePath(path).fileName(path).fileData(new byte[] {1})
                .manufacturerId(owner).build());
    }

    private String product(String fields) {
        return "{\"itemCode\":\"FP-OWN\",\"productName\":\"FP-OWN\",\"manufacturerInfo\":{\"id\":" + mine.getId()
                + "},\"brand\":{\"id\":" + brand.getId() + "},\"channels\":[{\"id\":" + channel.getId() + "}],"
                + "\"components\":[]," + fields + "}";
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private org.springframework.test.web.servlet.MvcResult send(MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.with(user("fp_maker").authorities(
                new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_MANUFACTURER"),
                new org.springframework.security.core.authority.SimpleGrantedAuthority("MENU_PRODUCTS_EDIT"))).with(csrf())
                .header("Origin", "https://qms-test.kro.kr")).andReturn();
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return send(request).getResponse().getStatus();
    }
}
