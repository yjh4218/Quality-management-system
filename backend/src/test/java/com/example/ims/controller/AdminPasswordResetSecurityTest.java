package com.example.ims.controller;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.EmailSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "com.example.ims.util.SystemStartupRunner.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class AdminPasswordResetSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private EmailSender emailSender;

    private User createTargetUser(String username, String email) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(passwordEncoder.encode("OldPass123!"));
        u.setName("테스트사용자");
        u.setRole("ROLE_QUALITY");
        u.setEnabled(true);
        u.setLocked(true);
        u.setFailedAttempts(5);
        u.setEmail(email);
        return userRepository.save(u);
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void manualBypassPolicyAllowsSimplePasswordAndUnlocksUser() throws Exception {
        User target = createTargetUser("qa_reset_test1", "qa1@test.com");

        mockMvc.perform(put("/api/auth/reset-password/" + target.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"MANUAL\",\"newPassword\":\"1234\",\"bypassPolicy\":true}"))
                .andExpect(status().isOk());

        User updated = userRepository.findById(target.getId()).orElseThrow();
        assertTrue(passwordEncoder.matches("1234", updated.getPassword()));
        assertFalse(updated.isLocked());
        assertEquals(0, updated.getFailedAttempts());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void manualWithoutBypassEnforcesComplexity() throws Exception {
        User target = createTargetUser("qa_reset_test2", "qa2@test.com");

        mockMvc.perform(put("/api/auth/reset-password/" + target.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"MANUAL\",\"newPassword\":\"1234\",\"bypassPolicy\":false}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void randomEmailFailsWhenNoEmailAndSendsWhenEmailExists() throws Exception {
        User noEmailUser = createTargetUser("qa_no_email", "");
        mockMvc.perform(put("/api/auth/reset-password/" + noEmailUser.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"RANDOM_EMAIL\"}"))
                .andExpect(status().isBadRequest());

        User withEmailUser = createTargetUser("qa_with_email", "qa_reset@example.com");
        mockMvc.perform(put("/api/auth/reset-password/" + withEmailUser.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"RANDOM_EMAIL\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<String> toCap = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> bodyCap = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendSecret(toCap.capture(), anyString(), bodyCap.capture());
        assertEquals("qa_reset@example.com", toCap.getValue());
        assertFalse(bodyCap.getValue().isBlank());
    }

    @Test
    @WithMockUser(username = "qa_user", roles = {"QUALITY"})
    void nonAdminForbiddenFromResettingPassword() throws Exception {
        User target = createTargetUser("qa_reset_forbidden", "qa_f@test.com");

        mockMvc.perform(put("/api/auth/reset-password/" + target.getId()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).header("Origin", "https://qms-test.kro.kr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"MANUAL\",\"newPassword\":\"1234\",\"bypassPolicy\":true}"))
                .andExpect(status().isForbidden());
    }
}
