package com.example.ims;

import com.example.ims.controller.FileServingController;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.StoredFile;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.StoredFileRepository;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 작업 묶음 P1-C 보안 회귀 테스트 (P1-2 CSRF/Origin, P1-11 파일 접근 Fail-Closed).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@TestPropertySource(properties = {
        "cors.allowed-origins=https://trusted.example.com"
})
class P1CSecurityRegressionTest {

    @Autowired
    private MockMvc mockMvc;

    // P1-2: CSRF 토큰 없음 → 403
    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void p1_2_mutatingRequestWithoutCsrfToken_returns403() throws Exception {
        mockMvc.perform(post("/api/brands")
                        .header("Origin", "https://trusted.example.com")
                        .contentType("application/json")
                        .content("{\"name\":\"Test\"}"))
                .andExpect(status().isForbidden());
    }

    // P1-2: Origin/Referer 없음 → 403
    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void p1_2_mutatingRequestWithoutOrigin_returns403() throws Exception {
        mockMvc.perform(post("/api/brands")
                        .with(csrf())
                        .contentType("application/json")
                        .content("{\"name\":\"Test\"}"))
                .andExpect(status().isForbidden());
    }

    // P1-2: 허용 외 Origin → 403
    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void p1_2_mutatingRequestWithEvilOrigin_returns403() throws Exception {
        mockMvc.perform(post("/api/brands")
                        .with(csrf())
                        .header("Origin", "https://evil.example.com")
                        .contentType("application/json")
                        .content("{\"name\":\"Test\"}"))
                .andExpect(status().isForbidden());
    }

    // P1-2: 정상 CSRF 토큰 + 허용 Origin → CSRF/Origin 통과 (403 이 아님)
    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void p1_2_mutatingRequestWithValidCsrfAndAllowedOrigin_not403() throws Exception {
        int status = mockMvc.perform(post("/api/system-settings")
                        .with(csrf())
                        .header("Origin", "https://trusted.example.com")
                        .contentType("application/json")
                        .content("{}"))
                .andReturn().getResponse().getStatus();
        assertNotEquals(403, status, "정상 CSRF 토큰 + 허용 Origin 요청은 403 이면 안 됩니다.");
    }

    // P1-11: 소유 회사 ID 기반 Fail-Closed (타사 파일 403, 소유자 미매핑 파일 403, 본인 파일 200)
    @Test
    void p1_11_fileAccessControl_failClosedByDbOwner() {
        UserRepository userRepo = mock(UserRepository.class);
        ManufacturerRepository mfrRepo = mock(ManufacturerRepository.class);
        StoredFileRepository storedFileRepo = mock(StoredFileRepository.class);

        Manufacturer mfrA = new Manufacturer();
        mfrA.setId(10L);
        mfrA.setName("AlphaMfr");

        User userA = User.builder()
                .username("mfr_a")
                .role("ROLE_MANUFACTURER")
                .manufacturer(mfrA)
                .companyName("AlphaMfr")
                .build();
        when(userRepo.findByUsername("mfr_a")).thenReturn(Optional.of(userA));

        StoredFile ownFile = StoredFile.builder().filePath("uuid-own.pdf").fileName("uuid-own.pdf").manufacturerId(10L).build();
        StoredFile otherFile = StoredFile.builder().filePath("uuid-other.pdf").fileName("uuid-other.pdf").manufacturerId(20L).build();
        StoredFile orphanFile = StoredFile.builder().filePath("uuid-orphan.pdf").fileName("uuid-orphan.pdf").manufacturerId(null).build();

        when(storedFileRepo.findById("uuid-own.pdf")).thenReturn(Optional.of(ownFile));
        when(storedFileRepo.findById("uuid-other.pdf")).thenReturn(Optional.of(otherFile));
        when(storedFileRepo.findById("uuid-orphan.pdf")).thenReturn(Optional.of(orphanFile));
        when(storedFileRepo.findById("uuid-missing.pdf")).thenReturn(Optional.empty());

        FileServingController controller = new FileServingController(null, userRepo, mfrRepo, null, null, storedFileRepo, null);

        assertTrue(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(controller, "canManufacturerAccessFile", "mfr_a", "uuid-own.pdf")),
                "본인 소유 파일은 허용되어야 합니다.");
        assertFalse(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(controller, "canManufacturerAccessFile", "mfr_a", "uuid-other.pdf")),
                "타사 소유 UUID 파일은 차단되어야 합니다.");
        assertFalse(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(controller, "canManufacturerAccessFile", "mfr_a", "uuid-orphan.pdf")),
                "소유 회사 미매핑 파일은 기본 차단(Fail-Closed)되어야 합니다.");
        assertFalse(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(controller, "canManufacturerAccessFile", "mfr_a", "uuid-missing.pdf")),
                "DB 메타데이터가 없는 파일은 기본 차단(Fail-Closed)되어야 합니다.");
    }
}
