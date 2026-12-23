package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.StoredFileRepository;
import com.example.ims.service.FileOwnerBackfillService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "cors.allowed-origins=https://trusted.example.com")
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class FileOwnerBackfillTest {

    private static final String URL = "/api/admin/system/file-owner-backfill";

    @Autowired EntityManager em;
    @Autowired StoredFileRepository files;
    @Autowired FileOwnerBackfillService service;
    @Autowired MockMvc mvc;
    @Autowired com.example.ims.service.ClaimService claims;

    private Manufacturer maker(String name) {
        Manufacturer m = Manufacturer.builder().name(name).build();
        em.persist(m);
        return m;
    }

    private Claim.ClaimBuilder claim(String number) {
        return Claim.builder().claimNumber(number).country("KR").productName("p").itemCode("BF-1")
                .receiptDate(java.time.LocalDate.of(2026, 1, 1));
    }

    private void file(String path, Long owner) {
        em.persist(StoredFile.builder().filePath(path).fileName("f").fileData(new byte[]{1})
                .manufacturerId(owner).build());
    }

    private Long owner(String path) {
        em.flush();
        return files.findOwnerId(path);
    }

    @Test
    void fillsOnlyUnambiguousVisibleFiles() {
        Manufacturer a = maker("(주)백필가");
        Manufacturer b = maker("백필나");

        Product product = Product.builder().itemCode("BF-1").productName("p").manufacturerInfo(a)
                .certMsds("https://example.com/uploads/bf/msds%20a.pdf?x=1")
                .imagePaths(new java.util.ArrayList<>(List.of("/uploads/bf/product.png",
                        "/uploads/bf/shared.png", "/uploads/bf/owned.png", "/uploads/bf/internal/x.png")))
                .build();
        em.persist(product);
        em.persist(PackagingSpecification.builder().product(product).inboxLabelImage("uploads/bf/label.png").build());
        em.persist(claim("BF-C1").manufacturer("백필가").sharedWithManufacturer(true)
                .claimPhotos(List.of("/uploads/bf/claim-shared.png")).build());
        em.persist(claim("BF-C2").manufacturer("백필가").sharedWithManufacturer(false)
                .claimPhotos(List.of("/uploads/bf/claim-hidden.png")).build());
        em.persist(claim("BF-C3").manufacturer("백필나").sharedWithManufacturer(false)
                .claimPhotos(List.of("/uploads/bf/shared.png")).build());

        // 회사명을 확인할 수 없는 참조가 있으면 막는다
        em.persist(claim("BF-C4").manufacturer("없는회사").claimPhotos(List.of("/uploads/bf/unknown.png")).build());
        product.getImagePaths().add("/uploads/bf/unknown.png");
        // 제조사 감사 자료는 연결하지 않는다
        var template = com.example.ims.entity.AuditTemplate.builder().classificationName("BF 분류").build();
        em.persist(template);
        em.persist(ManufacturerAudit.builder().template(template).manufacturer(a).auditType("정기").reportFileUrl("/uploads/bf/audit.pdf")
                .auditDate(java.time.LocalDate.of(2026, 1, 1)).build());
        for (String p : List.of("bf/unknown.png", "bf/audit.pdf", "bf/msds a.pdf", "bf/product.png", "bf/shared.png", "bf/internal/x.png",
                "bf/label.png", "bf/claim-shared.png", "bf/claim-hidden.png", "bf/unreferenced.png")) {
            file(p, null);
        }
        file("bf/owned.png", b.getId());
        em.flush();

        var preview = service.preview();
        assertEquals(3, preview.assignable());
        assertEquals(List.of("bf/claim-shared.png"),
                preview.reviewRequired().stream().map(FileOwnerBackfillService.Review::path).toList());
        assertEquals(0, preview.updated());
        assertNull(owner("bf/product.png"));

        // 승인 없이는 제조사가 쓸 수 있는 자료만 근거인 파일을 연결하지 않는다
        var applied = service.apply(Set.of("bf/claim-hidden.png", "bf/shared.png", "bf/audit.pdf"));
        assertEquals(3, applied.updated());
        assertNull(owner("bf/claim-shared.png"));
        assertEquals(1, service.apply(Set.of("bf/claim-shared.png")).updated());
        assertNull(owner("bf/unknown.png"));
        assertNull(owner("bf/audit.pdf"));
        for (String p : List.of("bf/msds a.pdf", "bf/product.png", "bf/label.png", "bf/claim-shared.png")) {
            assertEquals(a.getId(), owner(p), p);
        }
        assertNull(owner("bf/shared.png"));
        assertNull(owner("bf/claim-hidden.png"));
        assertNull(owner("bf/internal/x.png"));
        assertNull(owner("bf/unreferenced.png"));
        assertEquals(b.getId(), owner("bf/owned.png"));
        assertTrue(applied.conflicts().stream().anyMatch(c -> c.path().equals("bf/shared.png")));
        assertEquals(0, service.apply(Set.of("bf/claim-shared.png")).updated());
    }

    @Test
    void manufacturerCannotRepointResponsePdf() {
        maker("백필다");
        Claim existing = claim("BF-C9").manufacturer("백필다").sharedWithManufacturer(true)
                .manufacturerResponsePdf("/uploads/bf/mine.pdf").build();
        em.persist(existing);
        em.flush();
        em.clear();
        User user = User.builder().username("bf-maker").name("m").role("ROLE_MANUFACTURER").companyName("백필다").build();
        Claim update = claim("BF-C9").manufacturer("백필다").manufacturerResponsePdf("/uploads/bf/victim.pdf").build();

        Claim saved = claims.updateClaim(existing.getId(), update, user);

        assertEquals("/uploads/bf/mine.pdf", saved.getManufacturerResponsePdf());
    }

    @Test
    @WithMockUser(roles = "QUALITY")
    void nonAdminIsRejected() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(post(URL).with(csrf()).header("Origin", "https://trusted.example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminNeedsCsrfToApply() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isOk());
        mvc.perform(post(URL).header("Origin", "https://trusted.example.com")).andExpect(status().isForbidden());
        mvc.perform(post(URL).with(csrf()).header("Origin", "https://trusted.example.com")).andExpect(status().isOk());
    }
}
