package com.example.ims.controller;

import com.example.ims.entity.BugReport;
import com.example.ims.repository.BugReportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class BugReportFeedbackSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BugReportRepository bugReportRepository;

    @Autowired
    private com.example.ims.repository.UserRepository userRepository;

    @Test
    @WithMockUser(username = "qa_user", roles = {"QUALITY"})
    void nonAdminCannotReadOrDeleteFeedback() throws Exception {
        BugReport saved = bugReportRepository.save(BugReport.builder()
                .reporterUsername("qa_user")
                .reporterName("QA")
                .screenName("테스트 화면")
                .description("개선 요청 테스트")
                .reportType("FEEDBACK")
                .environment("LOCAL")
                .build());

        mockMvc.perform(get("/api/bug-reports").param("reportType", "FEEDBACK"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/bug-reports/" + saved.getId()))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/bug-reports/" + saved.getId())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .header("Origin", "https://trusted.example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "mfg_user", roles = {"MANUFACTURER"})
    void manufacturerCannotReadFeedback() throws Exception {
        mockMvc.perform(get("/api/bug-reports").param("reportType", "FEEDBACK"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanReadFeedbackAndLocalBugReports() throws Exception {
        if (userRepository.findByUsername("admin").isEmpty()) {
            userRepository.save(com.example.ims.entity.User.builder().username("admin").password("encoded")
                    .name("admin").role("ROLE_ADMIN").enabled(true).build());
        }
        bugReportRepository.save(BugReport.builder()
                .reporterUsername("qa_user")
                .reporterName("QA")
                .screenName("입고 품질 관리")
                .description("로컬 개선 제안")
                .reportType("FEEDBACK")
                .environment("LOCAL")
                .build());

        mockMvc.perform(get("/api/bug-reports").param("reportType", "FEEDBACK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reportType", is("FEEDBACK")))
                .andExpect(jsonPath("$[0].environment", is("LOCAL")));
    }

    @Test
    @WithMockUser(username = "qa_user", roles = {"QUALITY"})
    void authenticatedUserCanSubmitFeedbackAndLocalBugReport() throws Exception {
        MockMultipartFile screenshot = new MockMultipartFile(
                "file", "capture.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D}
        );
        // CSRF 토큰 없는 피드백 제출은 거부
        mockMvc.perform(multipart("/api/bug-reports/feedback")
                        .file(screenshot)
                        .param("description", "no token")
                        .header("Origin", "https://trusted.example.com"))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/bug-reports/feedback")
                        .file(screenshot)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .header("Origin", "https://trusted.example.com")
                        .param("screenName", "클레임 조회")
                        .param("url", "http://localhost:5173/claims")
                        .param("description", "버튼 위치 개선 요청")
                        .param("severity", "MEDIUM")
                        .param("environment", "LOCAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportType", is("FEEDBACK")))
                .andExpect(jsonPath("$.environment", is("LOCAL")));

        mockMvc.perform(post("/api/bug-reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"screenName\":\"Global\",\"description\":\"Local JS Error\",\"environment\":\"LOCAL\",\"errorCategory\":\"RUNTIME\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportType", is("BUG")))
                .andExpect(jsonPath("$.environment", is("LOCAL")));
    }

    @Test
    void unauthenticatedAndNonAdminCannotAccessOpenCount() throws Exception {
        mockMvc.perform(get("/api/bug-reports/open-count"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(username = "qa_user", roles = {"QUALITY"})
    void nonAdminCannotAccessOpenCountAndBlockedScreenshotRejected() throws Exception {
        mockMvc.perform(get("/api/bug-reports/open-count"))
                .andExpect(status().isForbidden());

        MockMultipartFile svgFile = new MockMultipartFile(
                "file", "xss.svg", "image/svg+xml", "<svg></svg>".getBytes()
        );
        mockMvc.perform(multipart("/api/bug-reports/feedback")
                        .file(svgFile)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .header("Origin", "https://trusted.example.com")
                        .param("description", "SVG 차단 테스트"))
                .andExpect(status().isBadRequest());
    }
}
