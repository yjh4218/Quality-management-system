package com.example.ims.authz;

import com.example.ims.entity.DocumentEnumType;
import com.example.ims.entity.DocumentRequirement;
import com.example.ims.entity.DocumentStatus;
import com.example.ims.entity.MailDispatchHistory;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductType;
import com.example.ims.entity.SalesChannel;
import com.example.ims.repository.DocumentRequirementRepository;
import com.example.ims.repository.MailDispatchHistoryRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.SalesChannelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 제조사 메일 주소는 제조사 정보를 고치거나 제조사로 메일을 보내는 계정에만 그대로 보낸다. */
class ManufacturerEmailMaskTest extends AuthzTestBase {

    private static final String ROLE = "ROLE_PF_MAKERMAIL";
    private static final String MAKER = "ROLE_PF_MANUFACTURER_MM";
    private static final String BASE = "\"manufacturers\":[\"VIEW\"],\"products\":[\"VIEW\"]";

    @Autowired ManufacturerRepository manufacturers;
    @Autowired ProductRepository products;
    @Autowired SalesChannelRepository channels;
    @Autowired DocumentRequirementRepository requirements;
    @Autowired MailDispatchHistoryRepository histories;

    private String tag;
    private String email;
    private String hidden;
    private String staffEmail;
    private Manufacturer mine;
    private Product product;

    @BeforeEach
    void setUp() {
        seedRoles();
        tag = "MM" + UUID.randomUUID().toString().substring(0, 8);
        String domain = "@" + tag.toLowerCase() + ".example";
        email = "honggildong" + domain;
        hidden = "hon***" + domain;
        staffEmail = "kimcheolsu" + domain;
        mine = manufacturers.save(Manufacturer.builder().name(tag + "코스").email(email)
                .contactPerson("홍길동").phoneNumber("02-000-0000").build());
        manufacturers.save(Manufacturer.builder().name(tag + "랩").email("other" + domain).build());
        product = products.save(Product.builder().itemCode(tag).productName(tag).productType(ProductType.TUBE)
                .manufacturer(mine.getName()).manufacturerInfo(mine)
                .channels(new java.util.ArrayList<>(List.of(channels.save(SalesChannel.builder().name(tag + "-C").build()))))
                .active(true).deleted(false).build());
        saveRole(ROLE, "{" + BASE + "}", "[]");
        saveRole(MAKER, "{" + BASE + "}", "[]");
        saveUser(tag + "_staff", ROLE, "더파운더즈");
        saveUser(tag + "_maker", MAKER, mine.getName());
        var contact = saveUser(tag + "_contact", MAKER, mine.getName());
        contact.setEmail(staffEmail);
        contact.setDepartment("품질");
        users.save(contact);
    }

    @Test
    @DisplayName("제조사 수정 칸과 메일 발송 칸이 있으면 주소를 그대로 보내고 없으면 가린다")
    void cellsDecide() throws Exception {
        for (String cell : List.of("manufacturers:VIEW,EDIT", "claims:SEND_MAIL", "qualityPhotoAudit:SEND_MAIL",
                "quality:SEND_MAIL", "mailTemplates:SEND_MAIL")) {
            saveRole(ROLE, "{" + BASE + "}", "[]");
            assertHidden("/api/manufacturers", "끔 " + cell);
            String menu = cell.split(":")[0];
            String actions = "\"" + cell.split(":")[1].replace(",", "\",\"") + "\"";
            String base = menu.equals("manufacturers") ? "\"products\":[\"VIEW\"]" : BASE;
            saveRole(ROLE, "{" + base + ",\"" + menu + "\":[" + actions + "]}", "[]");
            assertShown("/api/manufacturers", "켬 " + cell);
        }
    }

    @Test
    @DisplayName("제품 안의 제조사 정보와 부서별 주소도 같은 기준이고 이름과 연락처는 그대로다")
    void nestedAndDepartments() throws Exception {
        String productBody = body(tag + "_staff", "/api/products/" + product.getId());
        assertThat(productBody).contains(hidden, mine.getName(), "02-000-0000").doesNotContain(email);
        String departments = "/api/manufacturers/departments?companyName=" + mine.getName();
        assertThat(body(tag + "_staff", departments)).contains("kim***@", "품질").doesNotContain(staffEmail);

        saveRole(ROLE, "{" + BASE + ",\"claims\":[\"SEND_MAIL\"]}", "[]");
        assertThat(body(tag + "_staff", "/api/products/" + product.getId())).contains(email);
        assertThat(body(tag + "_staff", departments)).contains(staffEmail);
    }

    @Test
    @DisplayName("제조사 계정은 자사 주소를 그대로 받고 타사는 받지 않는다")
    void makerSeesOwn() throws Exception {
        assertThat(body(tag + "_maker", "/api/manufacturers")).contains(email).doesNotContain("other@", "oth***@");
        assertThat(body(tag + "_maker", "/api/manufacturers/departments?companyName=" + mine.getName()))
                .contains(staffEmail);
        assertThat(status(tag + "_maker", "/api/manufacturers/departments?companyName=" + tag + "랩")).isEqualTo(403);
    }

    @Test
    @DisplayName("가린 주소를 되돌려 보내 저장해도 저장된 주소는 남는다")
    void savingKeepsStoredEmail() throws Exception {
        saveRole(ROLE, "{\"manufacturers\":[\"VIEW\",\"EDIT\"],\"products\":[\"VIEW\",\"EDIT\"]}", "[]");
        String manufacturer = "{\"id\":" + mine.getId() + ",\"name\":\"" + mine.getName() + "\",\"email\":\"" + hidden + "\"}";
        ok(put("/api/manufacturers/" + mine.getId()), manufacturer);
        assertThat(manufacturers.findById(mine.getId()).orElseThrow().getEmail()).isEqualTo(email);

        ok(put("/api/products/" + product.getId()), "{\"itemCode\":\"" + tag + "\",\"productName\":\"" + tag
                + "\",\"productType\":\"TUBE\",\"manufacturerInfo\":" + manufacturer + "}");
        assertThat(manufacturers.findById(mine.getId()).orElseThrow().getEmail()).isEqualTo(email);
    }

    @Test
    @DisplayName("메일 창의 받는 사람 검색과 공지 수신자는 발송 칸에 따라 그대로 보낸다")
    void mailWindows() throws Exception {
        String search = "/api/announcements/search-recipients?keyword=" + tag.toLowerCase();
        saveRole(ROLE, "{\"claims\":[\"VIEW\"]}", "[]");
        assertThat(body(tag + "_staff", search)).contains(hidden, "kim***@").doesNotContain(email, staffEmail);
        saveRole(ROLE, "{\"claims\":[\"VIEW\",\"SEND_MAIL\"]}", "[]");
        assertThat(body(tag + "_staff", search)).contains(email, staffEmail);
        saveRole(ROLE, "{\"announcements\":[\"VIEW\"]}", "[]");
        assertThat(body(tag + "_staff", search)).contains(hidden).doesNotContain(email);
        saveRole(ROLE, "{\"announcements\":[\"VIEW\",\"EDIT\"]}", "[]");
        assertThat(body(tag + "_staff", search)).contains(email, staffEmail);
    }

    @Test
    @DisplayName("서류 요청 화면은 편집 칸이 있으면 그대로, 메일 이력은 발송 칸이 있어야 그대로 보낸다")
    void documentsAndHistory() throws Exception {
        requirements.save(DocumentRequirement.builder().manufacturerId(mine.getId())
                .documentEnumType(DocumentEnumType.values()[0]).status(DocumentStatus.PENDING).build());
        histories.save(MailDispatchHistory.builder().domain("CLAIM").sourceId(1L).sourceNumber(tag)
                .manufacturer(mine.getName()).recipientEmail(email).subject(tag).sentAt(java.time.LocalDateTime.now()).build());
        String documents = "/api/document-requests?manufacturer=" + mine.getName();
        String history = "/api/mail-histories/all";

        saveRole(ROLE, "{\"documentRequests\":[\"VIEW\"],\"mailTemplates\":[\"VIEW\"]}", "[]");
        assertHidden(documents, "서류 조회");
        assertHidden(history, "이력 조회");
        saveRole(ROLE, "{\"documentRequests\":[\"VIEW\",\"EDIT\"],\"mailTemplates\":[\"VIEW\"]}", "[]");
        assertShown(documents, "서류 편집");
        assertHidden(history, "서류 편집 칸은 이력에 해당 없음");
        saveRole(ROLE, "{\"mailTemplates\":[\"VIEW\",\"SEND_MAIL\"]}", "[]");
        assertShown(history, "발송 칸");
        assertThat(histories.findAll()).extracting(MailDispatchHistory::getRecipientEmail).contains(email);
    }

    private void assertHidden(String url, String when) throws Exception {
        assertThat(body(tag + "_staff", url)).as(when).contains(hidden).doesNotContain(email);
    }

    private void assertShown(String url, String when) throws Exception {
        assertThat(body(tag + "_staff", url)).as(when).contains(email).doesNotContain(hidden);
    }

    private void ok(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String json)
            throws Exception {
        MvcResult result = mockMvc.perform(as(tag + "_staff",
                request.contentType(MediaType.APPLICATION_JSON).content(json))).andReturn();
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).isEqualTo(200);
    }

    private int status(String username, String url) throws Exception {
        return mockMvc.perform(as(username, get(url))).andReturn().getResponse().getStatus();
    }

    private String body(String username, String url) throws Exception {
        MvcResult result = mockMvc.perform(as(username, get(url))).andReturn();
        assertThat(result.getResponse().getStatus()).as(username + " " + url).isEqualTo(200);
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
