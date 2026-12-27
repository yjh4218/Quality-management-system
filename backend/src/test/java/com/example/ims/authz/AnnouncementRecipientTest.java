package com.example.ims.authz;

import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.service.AnnouncementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 공지 수신 대상은 계정의 제조사 판정과 소속 회사를 기준으로 정한다. 메일은 보내지 않는다. */
class AnnouncementRecipientTest extends AuthzTestBase {

    private static final String A = "공지A제조";
    private static final String B = "공지B제조";
    private static final String CATEGORY = "공지수신분류";
    private static final Set<String> MAKERS_OF_A = Set.of("ar_linked", "ar_blank", "ar_named");

    @Autowired AnnouncementService announcementService;
    @Autowired ManufacturerRepository manufacturers;

    @BeforeEach
    void setUp() {
        seedRoles();
        Manufacturer a = maker(A, CATEGORY);
        Manufacturer b = maker(B, "공지다른분류");
        account("ar_linked", "ROLE_SALES", "더파운더즈", a, "영업", true);
        account("ar_blank", "ROLE_SALES", "", a, "제조사", true);
        account("ar_named", "ROLE_MANUFACTURER", A, null, "품질", true);
        account("ar_other", "ROLE_MANUFACTURER", B, b, "품질", true);
        account("ar_moved", "ROLE_MANUFACTURER", A, b, "품질", true);
        account("ar_internal", "ROLE_QUALITY", "더파운더즈", null, "품질", true);
        account("ar_admin", "ROLE_ADMIN", "더파운더즈", a, "품질", true);
        account("ar_disabled", "ROLE_MANUFACTURER", A, a, "품질", false);
    }

    private Manufacturer maker(String name, String category) {
        return manufacturers.findByName(name).orElseGet(() -> manufacturers.save(
                Manufacturer.builder().name(name).category(category).active(true).build()));
    }

    private void account(String username, String role, String company, Manufacturer maker, String department, boolean enabled) {
        User user = saveUser(username, role, company);
        user.setEmail(username + "@example.test");
        user.setManufacturer(maker);
        user.setDepartment(department);
        user.setEnabled(enabled);
        users.save(user);
    }

    private Set<String> targets(String type, String category, String manufacturer, String departments) {
        return announcementService.resolveTargetUsers(type, category, manufacturer, departments).stream()
                .map(User::getUsername).filter(n -> n.startsWith("ar_")).collect(Collectors.toSet());
    }


    @Test
    @DisplayName("업체 지정")
    void byManufacturer() {
        assertEquals(MAKERS_OF_A, targets("MANUFACTURER", null, A, null));
        assertEquals(Set.of("ar_linked"), targets("MANUFACTURER", null, A, "영업"));
    }

    @Test
    @DisplayName("분류 지정과 분류명만 있는 이전 형식")
    void byCategory() {
        assertEquals(MAKERS_OF_A, targets("CATEGORY", CATEGORY, null, null));
        assertEquals(MAKERS_OF_A, targets(CATEGORY, null, null, null));
    }

    @Test
    @DisplayName("수신자 검색의 회사 조건")
    void searchByCompany() {
        Set<String> found = announcementService.searchRecipients("ar_", A, false, "ar_quality_none").stream()
                .map(dto -> dto.getUsername()).collect(Collectors.toSet());
        assertEquals(MAKERS_OF_A, found);
        // 제조사 계정은 요청한 회사와 무관하게 자기 회사만 보고, 계정명 없이 가린 이름을 받는다
        var own = announcementService.searchRecipients("ar_", B, false, "ar_named");
        assertEquals(MAKERS_OF_A.size(), own.size());
        assertEquals(Set.of("a*******", "a********"), own.stream().map(dto -> dto.getName()).collect(Collectors.toSet()));
        assertEquals(0, own.stream().filter(dto -> dto.getUsername() != null).count());
    }
}
