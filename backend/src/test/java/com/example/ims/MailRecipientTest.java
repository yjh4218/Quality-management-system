package com.example.ims;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.example.ims.service.EmailService;
import com.example.ims.service.RecipientGuard;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
@DisplayName("제조사 자료 메일의 수신자 확인")
class MailRecipientTest {

    private static final String MINE = "수신확인제조사";
    private static final String OTHERS = "다른수신제조사";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private ManufacturerRepository manufacturers;
    @Autowired private ClaimRepository claims;
    @Autowired private AnnouncementRepository announcements;
    @Autowired private MailDispatchHistoryRepository histories;
    @Autowired private MailRecipientApprovalRepository approvals;
    @MockBean private com.example.ims.service.NotificationService notificationService;
    @Autowired private RecipientGuard guard;
    @Autowired private ProductRepository products;
    @Autowired private DocumentRequirementRepository requirements;
    @Autowired private WmsInboundRepository inbounds;
    @Autowired private CoaRequestLogRepository coaLogs;
    @MockBean private EmailService emailService;
    @Autowired private com.example.ims.repository.RoleRepository roles;

    private Claim claim;
    private static int requests;

    @BeforeEach
    void setUp() {
        manufacturers.save(Manufacturer.builder().name(MINE).email("rep@mine.test").category("수신확인분류").build());
        manufacturers.save(Manufacturer.builder().name(OTHERS).email("rep@others.test").category("다른분류").build());
        account("rc_mine", "ROLE_MANUFACTURER", "(주) " + MINE, "staff@mine.test", true);
        account("rc_stopped", "ROLE_MANUFACTURER", MINE, "stopped@mine.test", false);
        account("rc_other", "ROLE_MANUFACTURER", OTHERS, "staff@others.test", true);
        account("rc_both", "ROLE_MANUFACTURER", OTHERS, "both@shared.test", true);
        account("rc_both2", "ROLE_MANUFACTURER", MINE, "both@shared.test", true);
        account("rc_quality", "ROLE_QUALITY", "더파운더즈", "quality@hq.test", true);
        claim = claims.save(Claim.builder().receiptDate(LocalDate.of(2026, 1, 2)).country("KR")
                .itemCode("RC-A").productName("RC-A").manufacturer(MINE).build());
    }

    private void account(String username, String role, String company, String email, boolean enabled) {
        users.save(User.builder().username(username).password("encoded").name(username)
                .companyName(company).role(role).email(email).enabled(enabled).build());
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, Object body, String reason,
                                         String... confirmed) throws Exception {
        request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body))
                .with(user("rc_quality").roles("QUALITY", "ADMIN")).with(csrf()).header("Origin", "https://qms-test.kro.kr");
        // 발송 횟수 제한(IP 당 분당 10회)은 이 테스트의 대상이 아니다.
        String address = "10.0.0." + (++requests);
        request.with(servlet -> { servlet.setRemoteAddr(address); return servlet; });
        if (reason != null) {
            String json = objectMapper.writeValueAsString(Map.of("reason", reason, "emails", List.of(confirmed)));
            request.header(RecipientGuard.CONFIRM_HEADER,
                    URLEncoder.encode(json, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletResponse claimMail(String to, String reason, String... confirmed) throws Exception {
        return send(post("/api/claims/{id}/send-email", claim.getId()),
                Map.of("toEmail", to, "subject", "제목", "body", "본문"), reason, confirmed);
    }

    @Test
    @DisplayName("주소를 네 가지로 분류하고, 여러 회사에 걸친 주소는 대상에 해당하면 허용한다")
    void classification() {
        var kinds = guard.classify(List.of(MINE), List.of(" STAFF@mine.test ", "rep@mine.test", "both@shared.test",
                "quality@hq.test", "staff@others.test", "rep@others.test", "stopped@mine.test", "who@else.test"));

        assertThat(kinds.get("staff@mine.test")).isEqualTo(RecipientGuard.Kind.REGISTERED);
        assertThat(kinds.get("rep@mine.test")).isEqualTo(RecipientGuard.Kind.REGISTERED);
        assertThat(kinds.get("both@shared.test")).isEqualTo(RecipientGuard.Kind.REGISTERED);
        assertThat(kinds.get("quality@hq.test")).isEqualTo(RecipientGuard.Kind.INTERNAL);
        assertThat(kinds.get("staff@others.test")).isEqualTo(RecipientGuard.Kind.OTHER_MANUFACTURER);
        assertThat(kinds.get("rep@others.test")).isEqualTo(RecipientGuard.Kind.OTHER_MANUFACTURER);
        assertThat(kinds.get("stopped@mine.test")).isEqualTo(RecipientGuard.Kind.UNREGISTERED);
        assertThat(kinds.get("who@else.test")).isEqualTo(RecipientGuard.Kind.UNREGISTERED);
    }

    @Test
    @DisplayName("미등록 주소가 섞이면 한 통도 보내지 않고 상태를 바꾸지 않으며, 사유가 있으면 보내고 기록한다")
    void unregisteredNeedsReason() throws Exception {
        var blocked = claimMail("staff@mine.test, who@else.test", null);

        assertThat(blocked.getStatus()).isEqualTo(409);
        assertThat(objectMapper.readTree(blocked.getContentAsString()).get("emails").toString())
                .isEqualTo("[\"who@else.test\"]");
        verify(emailService, never()).sendCustomEmail(anyString(), anyString(), anyString());
        assertThat(claims.findById(claim.getId()).orElseThrow().isSharedWithManufacturer()).isFalse();
        assertThat(histories.findAll()).noneMatch(h -> claim.getId().equals(h.getSourceId()));
        assertThat(claimMail("who@else.test", " ", "who@else.test").getStatus()).isEqualTo(409);
        assertThat(claimMail("who@else.test", "담당자 변경", "typo@else.test").getStatus()).isEqualTo(409);
        assertThat(send(post("/api/claims/{id}/recipient-check", claim.getId()),
                Map.of("toEmail", "who@else.test"), null).getStatus()).isEqualTo(409);
        assertThat(approvals.findAll()).isEmpty();

        var sent = claimMail("staff@mine.test, who@else.test", "담당자 변경", "who@else.test");

        assertThat(sent.getStatus()).isEqualTo(200);
        verify(emailService).sendCustomEmail(eq("who@else.test"), anyString(), anyString());
        assertThat(approvals.findAll()).singleElement().satisfies(row -> {
            assertThat(row.getEmail()).isEqualTo("who@else.test");
            assertThat(row.getReason()).isEqualTo("담당자 변경");
            assertThat(row.getManufacturer()).isEqualTo(MINE);
            assertThat(row.getApprovedBy()).isEqualTo("rc_quality");
        });
    }

    @Test
    @DisplayName("주소를 세미콜론으로 이어도 판정한 주소 하나하나에 보낸다")
    void semicolonSeparatedAddresses() throws Exception {
        assertThat(claimMail("staff@mine.test; Rep@mine.test", null).getStatus()).isEqualTo(200);

        verify(emailService).sendCustomEmail(eq("staff@mine.test"), anyString(), anyString());
        verify(emailService).sendCustomEmail(eq("rep@mine.test"), anyString(), anyString());
    }

    @Test
    @DisplayName("다른 제조사의 주소는 사유가 있어도 보내지 않는다")
    void otherManufacturerRejected() throws Exception {
        var response = claimMail("staff@others.test", "사유", "staff@others.test");

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("RECIPIENT_REJECTED");
        verify(emailService, never()).sendCustomEmail(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("재발송은 등록·사내·승인된 주소만 보내고 나머지는 발송자에게 알린다")
    void resendExcludes() throws Exception {
        approvals.save(MailRecipientApproval.builder().manufacturer(MINE).email("ok@else.test").reason("r")
                .approvedBy("rc_quality").approvedAt(LocalDateTime.now()).businessType("CLAIM").build());
        MailDispatchHistory origin = histories.save(MailDispatchHistory.builder().domain("CLAIM").sourceId(claim.getId())
                .sourceNumber("RC-1").manufacturer(MINE).subject("s").body("b").sentBy("rc_quality")
                .sentAt(LocalDateTime.now()).status("PENDING")
                .recipientEmail("staff@mine.test, ok@else.test, who@else.test, staff@others.test").build());

        var response = send(post("/api/mail-histories/{id}/send-reminder", origin.getId()), Map.of(), null);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(emailService).sendCustomEmail(eq("staff@mine.test"), anyString(), anyString());
        verify(emailService).sendCustomEmail(eq("ok@else.test"), anyString(), anyString());
        verify(emailService, never()).sendCustomEmail(eq("who@else.test"), anyString(), anyString());
        verify(emailService, never()).sendCustomEmail(eq("staff@others.test"), anyString(), anyString());
        var message = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(notificationService).createNotification(anyString(), message.capture(), anyString(), eq("rc_quality"),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull());
        assertThat(message.getValue()).contains("who@else.test", "staff@others.test");
    }

    private Long notice(String targetType, String manufacturer, String category) {
        return announcements.save(Announcement.builder().announcementNumber("RC-" + targetType).title("공지").content("내용")
                .targetType(targetType).targetManufacturer(manufacturer).targetCategory(category)
                .createdByUsername("rc_quality").build()).getId();
    }

    private MockHttpServletResponse noticeMail(Long id, String to) throws Exception {
        return send(post("/api/announcements/{id}/send-email", id), Map.of("recipientEmails", List.of(to)), null);
    }

    @Test
    @DisplayName("공지: 전체 대상은 확인 없이 보내고, 제조사·분류 대상은 저장된 대상으로 확인한다")
    void announcementTargets() throws Exception {
        assertThat(noticeMail(notice("ALL", null, null), "who@else.test").getStatus()).isEqualTo(200);
        for (Long id : List.of(notice("MANUFACTURER", MINE, null), notice("CATEGORY", null, "수신확인분류"))) {
            assertThat(noticeMail(id, "staff@mine.test").getStatus()).isEqualTo(200);
            assertThat(noticeMail(id, "who@else.test").getStatus()).isEqualTo(409);
            assertThat(noticeMail(id, "staff@others.test").getStatus()).isEqualTo(400);
        }
    }

    @Test
    @DisplayName("감리·서류 제출 요청·COA 요청도 확인 전에는 보내지도 남기지도 않는다")
    void otherSendPathsAreChecked() throws Exception {
        Manufacturer mine = manufacturers.findAll().stream().filter(m -> MINE.equals(m.getName())).findFirst().orElseThrow();
        // 비공개 감리 메일은 공개 관리 권한이 있어야 받는 사람 확인 단계까지 간다
        com.example.ims.entity.Role quality = roles.findByRoleKey("ROLE_QUALITY").orElseGet(() ->
                com.example.ims.entity.Role.builder().roleKey("ROLE_QUALITY").displayName("ROLE_QUALITY").build());
        quality.setAllowedPermissions("[\"AUDIT_DISCLOSE_MANAGE\"]");
        roles.save(quality);
        products.save(Product.builder().itemCode("RC-P").productName("RC-P").manufacturer(MINE).active(true).build());
        DocumentRequirement requirement = requirements.save(DocumentRequirement.builder()
                .manufacturerId(mine.getId()).documentEnumType(DocumentEnumType.values()[0]).build());
        inbounds.save(WmsInbound.builder().grnNumber("RC-G").itemCode("RC-P").productName("RC-P").manufacturer(MINE)
                .inboundDate(LocalDateTime.of(2026, 3, 3, 9, 0)).quantity(1).build());

        assertThat(send(post("/api/production-audits/{id}/send-email", "RC-P"),
                Map.of("toEmail", "who@else.test", "subject", "s", "body", "b"), null).getStatus()).isEqualTo(409);
        assertThat(send(post("/api/document-requests/{id}/re-request", requirement.getId()),
                Map.of("recipientEmail", "who@else.test"), null).getStatus()).isEqualTo(409);
        assertThat(send(post("/api/document-requests/batch-re-request"),
                Map.of("requirementIds", List.of(requirement.getId()), "recipientEmail", "staff@others.test"), null)
                .getStatus()).isEqualTo(400);
        assertThat(send(post("/api/quality/request-coa"), Map.of("startDate", "2026-03-01", "endDate", "2026-03-31",
                "customEmails", Map.of(MINE, "who@else.test")), null).getStatus()).isEqualTo(409);

        assertThat(requirements.findById(requirement.getId()).orElseThrow().getStatus()).isEqualTo(DocumentStatus.PENDING);
        assertThat(products.findByItemCode("RC-P").orElseThrow().isPhotoAuditDisclosed()).isFalse();
        assertThat(coaLogs.findAll()).noneMatch(log -> "RC-G".equals(log.getGrnNumber()));
        org.mockito.Mockito.verifyNoInteractions(emailService);
    }
}
