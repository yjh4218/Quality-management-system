package com.example.ims;

import com.example.ims.service.SmsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "cors.allowed-origins=https://trusted.example.com")
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@ExtendWith(OutputCaptureExtension.class)
class PreMergeFixTest {

    @Autowired SmsService sms;
    @Autowired MockMvc mvc;
    @Autowired com.example.ims.service.MailService mail;

    @Test
    void smsDoesNotPretendToSendOrLogTheCode(CapturedOutput output) {
        assertFalse(sms.sendVerificationCode("010-0000-0000", "918273"));
        assertFalse(output.getAll().contains("918273"));
        assertFalse(output.getAll().contains("010-0000-0000"));
    }

    @Test
    void verificationMailFailsLoudlyWhenNotConfigured(CapturedOutput output) {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> mail.sendVerificationCode("x@example.com", "n", "564738"));
        assertFalse(output.getAll().contains("564738"));
    }

    @Test
    void oldFindPasswordIsGone() throws Exception {
        mvc.perform(post("/api/auth/find-password").header("Origin", "https://trusted.example.com").with(csrf()))
                .andExpect(status().isGone());
    }

    @Test
    @WithMockUser(roles = "MANUFACTURER")
    void manufacturerCannotReadDepartmentRoles() throws Exception {
        mvc.perform(get("/api/admin/departments/1/roles")).andExpect(status().isForbidden());
    }
}
