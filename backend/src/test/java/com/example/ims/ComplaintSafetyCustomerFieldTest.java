package com.example.ims;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 옛 화면이 고객 이름·연락처를 보내도 저장하거나 돌려주지 않는다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ComplaintSafetyCustomerFieldTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private com.example.ims.repository.UserRepository users;

    @Test
    void oldRequestFieldsAreIgnored() throws Exception {
        String body = """
                {"title":"옛 요청","productType":"COSMETIC","itemCode":"OLD-1","productName":"립밤","isLotUnknown":true,
                 "receiptDate":"2026-01-02","evaluatorName":"평가자","evaluationDate":"2026-01-02",
                 "adverseEventCategory":"CHEILITIS","symptomDescription":"증상","investigationRequired":true,
                 "customerName":"OLD-NAME-VALUE","customerContact":"OLD-CONTACT-VALUE"}
                """;

        users.save(com.example.ims.entity.User.builder().username("field_admin").password("encoded").name("field_admin")
                .role("ROLE_ADMIN").enabled(true).build());

        var response = mockMvc.perform(post("/api/complaints/safety").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(user("field_admin").roles("ADMIN")).with(csrf()).header("Origin", "https://qms-test.kro.kr"))
                .andReturn().getResponse();

        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        assertThat(response.getContentAsString()).doesNotContain("OLD-NAME-VALUE", "OLD-CONTACT-VALUE", "customer");
        assertThat(jdbc.queryForList("select * from complaint_safety_evaluations where item_code = 'OLD-1'").toString())
                .contains("OLD-1").doesNotContain("OLD-NAME-VALUE", "OLD-CONTACT-VALUE");
    }
}
