package com.example.ims.authz;

import com.example.ims.entity.CoaRequestLog;
import com.example.ims.entity.WmsInbound;
import com.example.ims.repository.CoaRequestLogRepository;
import com.example.ims.repository.WmsInboundRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** 입고 조회 칸의 켬/끔과 성적서 요청 이력의 받는 사람 주소 가림. */
class CoaHistoryMaskTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_COA";
    private static final String MAKER = "ROLE_PF_COA_MANUFACTURER";
    private static final String HISTORY = "/api/quality/coa-requests/history";
    private static final String STORED = "honggildong@example.com, ab@example.org;kim@example.net";

    @Autowired CoaRequestLogRepository logs;
    @Autowired WmsInboundRepository inbounds;

    private String tag;
    private Long inboundId;
    private CoaRequestLog mine;

    @BeforeEach
    void setUp() {
        seedRoles();
        tag = "CO" + UUID.randomUUID().toString().substring(0, 8);
        inboundId = inbounds.save(WmsInbound.builder().grnNumber(tag).itemCode(tag).productName(tag)
                .manufacturer(tag + "코스").inboundDate(LocalDateTime.now()).quantity(1).build()).getId();
        mine = log(tag + "코스", STORED);
        log(tag + "코스메틱", "other@example.com");
        saveRole(ROLE, "{}", "[]");
        saveRole(MAKER, "{\"quality\":[\"VIEW\"]}", "[]");
        saveUser("pf_coa", ROLE, "당사");
        saveUser(tag + "_maker", MAKER, tag + "코스");
    }

    @Test
    @DisplayName("입고 조회 5개는 조회 칸을 켜면 열리고 끄면 닫힌다")
    void readsFollowViewCell() throws Exception {
        List<String> urls = List.of("/api/quality/non-conforming-stats",
                "/api/quality/inbound/inspection-level/" + tag, "/api/quality/inbound/" + inboundId + "/label-info",
                HISTORY, "/api/space-ratio/logs");
        for (String url : urls) {
            saveRole(ROLE, "{}", "[]");
            assertThat(status("pf_coa", url)).as("끔 " + url).isEqualTo(403);
            saveRole(ROLE, "{\"quality\":[\"VIEW\"]}", "[]");
            assertThat(status("pf_coa", url)).as("켬 " + url).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("발송 권한이 없으면 주소를 가리고 저장된 값은 바꾸지 않는다")
    void recipientMasked() throws Exception {
        saveRole(ROLE, "{\"quality\":[\"VIEW\"]}", "[]");
        assertThat(body("pf_coa", HISTORY))
                .contains("hon***@example.com, a***@example.org;k***@example.net", "ot***@example.com")
                .doesNotContain("honggildong", "ab@example.org", "kim@", "other@");
        assertThat(logs.findById(mine.getId()).orElseThrow().getRecipientEmail()).isEqualTo(STORED);

        saveRole(ROLE, "{\"quality\":[\"VIEW\",\"SEND_MAIL\"]}", "[]");
        assertThat(body("pf_coa", HISTORY)).contains(STORED, "other@example.com");
    }

    @Test
    @DisplayName("제조사는 자사 이력만 보고 주소는 같은 기준으로 가린다")
    void makerSeesOwnOnly() throws Exception {
        assertThat(body(tag + "_maker", HISTORY))
                .contains("hon***@example.com").doesNotContain("honggildong", tag + "코스메틱");
    }

    private CoaRequestLog log(String manufacturer, String email) {
        return logs.save(CoaRequestLog.builder().inboundId(inboundId).grnNumber(tag).itemCode(tag).productName(tag)
                .manufacturer(manufacturer).recipientEmail(email).requestedAt(LocalDateTime.now()).build());
    }

    private int status(String username, String url) throws Exception {
        return mockMvc.perform(as(username, get(url))).andReturn().getResponse().getStatus();
    }

    private String body(String username, String url) throws Exception {
        return mockMvc.perform(as(username, get(url))).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }
}
