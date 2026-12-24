package com.example.ims;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class CompanyCodeRegistrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private ManufacturerRepository manufacturerRepository;

    private Manufacturer manufacturer;

    @BeforeEach
    void setUp() {
        manufacturer = manufacturerRepository.save(Manufacturer.builder()
                .name("가입확인제조사")
                .category("화장품")
                .identificationCode("REG-MFR-01")
                .active(true)
                .deleted(false)
                .build());
    }

    @Test
    @DisplayName("회사 식별코드가 맞으면 해당 제조사 소속으로 가입된다")
    void registerWithCompanyCode() throws Exception {
        register("regcode1", "companyCode", "REG-MFR-01").andExpect(status().isOk());

        User saved = userRepository.findByUsername("regcode1").orElseThrow();
        assertThat(saved.getManufacturer().getId()).isEqualTo(manufacturer.getId());
        assertThat(saved.getRole()).isEqualTo("ROLE_MANUFACTURER");
    }

    @Test
    @DisplayName("회사 식별코드가 틀리면 가입되지 않는다")
    void rejectWrongCompanyCode() throws Exception {
        register("regcode2", "companyCode", "WRONG-CODE").andExpect(status().isBadRequest());

        assertThat(userRepository.findByUsername("regcode2")).isEmpty();
    }

    @Test
    @DisplayName("회사 식별코드 없이 inviteToken 만 보내면 거부된다")
    void inviteTokenAloneIsRejected() throws Exception {
        register("regcode3", "inviteToken", "any-token").andExpect(status().isBadRequest());
        send("/api/auth/verify-company", Map.of("type", "MANUFACTURER", "inviteToken", "any-token"))
                .andExpect(status().isBadRequest());

        assertThat(userRepository.findByUsername("regcode3")).isEmpty();
    }

    @Test
    @DisplayName("초대 링크 주소는 처리되지 않는다")
    void invitePathsAreNotHandled() throws Exception {
        var admin = user("reg_admin").roles("ADMIN");

        mockMvc.perform(post("/api/manufacturers/" + manufacturer.getId() + "/invite").with(admin).with(csrf())
                        .header("Origin", "https://qms-test.kro.kr"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/manufacturers/invite/any-token").with(admin))
                .andExpect(status().isNotFound());
    }

    private ResultActions register(String username, String key, String value) throws Exception {
        Map<String, String> body = new HashMap<>(Map.of(
                "username", username,
                "password", "Test-" + java.util.UUID.randomUUID().toString().substring(0, 8) + "!1",
                "name", "가입자",
                "companyName", "가입확인제조사",
                "department", "품질",
                "phone", "010-0000-0000",
                "email", username + "@qa.invalid",
                "companyType", "MANUFACTURER"));
        body.put(key, value);
        return send("/api/auth/register", body);
    }

    private ResultActions send(String url, Map<String, String> body) throws Exception {
        return mockMvc.perform(post(url).with(csrf()).header("Origin", "https://qms-test.kro.kr")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }
}
