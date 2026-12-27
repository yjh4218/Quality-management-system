package com.example.ims.authz;

import com.example.ims.entity.Announcement;
import com.example.ims.entity.Notification;
import com.example.ims.event.NotificationEvent;
import com.example.ims.service.AnnouncementService;
import com.example.ims.service.NotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 알림은 지정한 계정, 지정한 역할(회사 지정 시 그 회사), 지정한 회사에게만 보이고 처리된다. */
@RecordApplicationEvents
class NotificationRecipientTest extends AuthzTestBase {

    private static final String MARK = "nt-";
    private static final String A = "알림A제조";
    private static final String B = "알림B제조";

    @Autowired NotificationService notificationService;
    @Autowired AnnouncementService announcementService;
    @Autowired com.example.ims.repository.ManufacturerRepository manufacturers;
    @Autowired ApplicationEvents events;
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, Long> ids = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        seedRoles();
        jdbc.execute("CREATE SEQUENCE IF NOT EXISTS announcement_number_seq");
        // H2 테스트 DB 에는 Flyway 로 만드는 번호 시퀀스가 없다
        jdbc.execute("CREATE SEQUENCE IF NOT EXISTS notification_number_seq");
        jdbc.update("DELETE FROM notifications");
        saveUser("nt_maker_a", "ROLE_MANUFACTURER", "(주) " + A);
        saveUser("nt_maker_b", "ROLE_MANUFACTURER", B);
        saveUser("nt_maker_none", "ROLE_MANUFACTURER", "");
        saveUser("nt_quality", "ROLE_QUALITY", "더파운더즈");
        linkedTo("nt_linked", A);
        saveUser("nt_admin", "ROLE_ADMIN", "더파운더즈");

        create("toA", null, "ROLE_MANUFACTURER", A);
        create("toB", null, "ROLE_MANUFACTURER", B);
        create("allMakers", null, "ROLE_MANUFACTURER", null, "ANNOUNCEMENT");
        create("noCompany", null, "ROLE_MANUFACTURER", null);
        create("companyA", null, null, A + " 주식회사");
        create("blankCompany", null, "ROLE_MANUFACTURER", "");
        create("account", "nt_maker_a", "ROLE_MANUFACTURER", A);
        create("quality", null, "ROLE_QUALITY", null);
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM notifications WHERE title LIKE '" + MARK + "%'");
    }

    /** 사내 역할·영업 부서지만 제조사에 연결된 계정 */
    private void linkedTo(String username, String maker) {
        var manufacturer = manufacturers.findByName(maker).orElseGet(() -> manufacturers.save(
                com.example.ims.entity.Manufacturer.builder().name(maker).active(true).build()));
        var user = saveUser(username, "ROLE_SALES", "더파운더즈");
        user.setDepartment("영업");
        user.setManufacturer(manufacturer);
        users.save(user);
    }

    private void create(String key, String username, String role, String company) {
        create(key, username, role, company, "GENERAL");
    }

    private void create(String key, String username, String role, String company, String type) {
        Notification saved = notificationService.createNotification(MARK + key, "m", type, username, role, company, null);
        ids.put(key, saved.getId());
    }

    private String body(String username, MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(as(username, builder)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private Set<String> listed(String username, String query) throws Exception {
        List<String> titles = new ArrayList<>();
        json.readTree(body(username, get("/api/notifications" + query))).get("data")
                .forEach(n -> titles.add(n.get("title").asText()));
        return titles.stream().filter(t -> t.startsWith(MARK)).map(t -> t.substring(MARK.length())).collect(Collectors.toSet());
    }

    private long unread(String username) throws Exception {
        return json.readTree(body(username, get("/api/notifications/unread-count"))).get("data").get("unreadCount").asLong();
    }

    private boolean flag(String column, String key) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT " + column + " FROM notifications WHERE id = ?", Boolean.class, ids.get(key)));
    }

    @Test
    @DisplayName("목록·기간 조회·미읽음 수는 받는 사람 기준이다")
    void listAndCount() throws Exception {
        Map<String, Set<String>> expected = Map.of(
                "nt_maker_a", Set.of("toA", "allMakers", "companyA", "account"),
                "nt_maker_b", Set.of("toB", "allMakers"),
                "nt_maker_none", Set.of("allMakers"),
                "nt_linked", Set.of("toA", "allMakers", "companyA"),
                "nt_quality", Set.of("quality"));
        for (var entry : expected.entrySet()) {
            assertEquals(entry.getValue(), listed(entry.getKey(), ""), entry.getKey());
            assertEquals(entry.getValue(), listed(entry.getKey(), "?all=true"), entry.getKey());
            assertEquals(entry.getValue().size(), unread(entry.getKey()), entry.getKey());
        }
        assertFalse(listed("nt_admin", "?all=true").contains("account"));
    }

    @Test
    @DisplayName("받는 사람이 아니면 읽음·삭제가 반영되지 않는다")
    void othersCannotChange() throws Exception {
        List<String> notMine = List.of("toA", "companyA", "account", "quality");
        List<Long> target = notMine.stream().map(ids::get).toList();
        String payload = json.writeValueAsString(Map.of("ids", target));

        for (String key : notMine) {
            assertEquals(403, mockMvc.perform(as("nt_maker_b", post("/api/notifications/{id}/read", ids.get(key))))
                    .andReturn().getResponse().getStatus(), key);
            assertEquals(403, mockMvc.perform(as("nt_maker_b", delete("/api/notifications/{id}", ids.get(key))))
                    .andReturn().getResponse().getStatus(), key);
        }
        body("nt_maker_b", post("/api/notifications/read-batch").contentType(MediaType.APPLICATION_JSON).content(payload));
        body("nt_maker_b", post("/api/notifications/delete-batch").contentType(MediaType.APPLICATION_JSON).content(payload));
        body("nt_maker_b", post("/api/notifications/read-all"));

        for (String key : notMine) {
            assertFalse(flag("is_read", key), key);
            assertFalse(flag("is_deleted", key), key);
        }
    }

    @Test
    @DisplayName("공지 알림은 전체 공지면 회사 없이, 업체 대상이면 그 업체명으로 만든다")
    void announcementTargets() {
        for (String type : List.of("ALL", "MANUFACTURER")) {
            announcementService.createAnnouncement(Announcement.builder().title(MARK + type).content("c")
                    .targetType(type).targetManufacturer("MANUFACTURER".equals(type) ? A : null).build(), "nt_admin");
        }
        var published = events.stream(NotificationEvent.class).filter(e -> "ANNOUNCEMENT".equals(e.getSourceDomain())).toList();
        assertEquals(2, published.size());
        assertTrue(published.get(0).isAllManufacturers());
        assertFalse(published.get(1).isAllManufacturers());
        assertEquals(List.of(A), published.get(1).getManufacturerNames());
    }

    @Test
    @DisplayName("받는 사람과 관리자는 읽음·삭제할 수 있다")
    void recipientAndAdminCanChange() throws Exception {
        body("nt_maker_a", post("/api/notifications/{id}/read", ids.get("toA")));
        body("nt_maker_a", post("/api/notifications/read-batch").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("ids", List.of(ids.get("account"))))));
        body("nt_maker_a", post("/api/notifications/read-all"));
        for (String key : List.of("toA", "account", "companyA", "allMakers")) {
            assertTrue(flag("is_read", key), key);
        }
        body("nt_maker_a", delete("/api/notifications/{id}", ids.get("companyA")));
        body("nt_admin", delete("/api/notifications/{id}", ids.get("toB")));
        body("nt_admin", post("/api/notifications/delete-batch").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("ids", List.of(ids.get("quality"))))));
        for (String key : List.of("companyA", "toB", "quality")) {
            assertTrue(flag("is_deleted", key), key);
        }
    }
}
