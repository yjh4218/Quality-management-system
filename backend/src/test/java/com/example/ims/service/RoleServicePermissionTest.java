package com.example.ims.service;

import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.RoleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** {@link RoleService#hasPermission} 의 관리자 판정과 세부 권한 비교. Spring 서버를 띄우지 않는다. */
class RoleServicePermissionTest {

    private final RoleRepository roles = mock(RoleRepository.class);
    private final RoleService service = new RoleService(roles, mock(ApplicationEventPublisher.class),
            mock(AuditLogService.class), mock(PermissionService.class));

    private void role(String roleKey, String permissions) {
        when(roles.findByRoleKey(roleKey))
                .thenReturn(Optional.of(Role.builder().roleKey(roleKey).allowedPermissions(permissions).build()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "ADMIN", "ROLE_QUALITY,ROLE_ADMIN", "ROLE_QUALITY, ADMIN"})
    @DisplayName("관리자 역할은 모든 세부 권한을 가진다")
    void adminHasEveryPermission(String roleValue) {
        assertThat(service.hasPermission(roleValue, "AUDIT_EDIT_APPROVED")).isTrue();
    }

    @Test
    @DisplayName("이름에 ADMIN 이 든 다른 역할은 그 역할에 설정한 세부 권한만 가진다")
    void lookalikeRoleGetsOnlyItsOwnPermissions() {
        role("ROLE_ADMIN_VIEWER", "[\"DASHBOARD_SALES_VIEW\"]");

        assertThat(service.hasPermission("ROLE_ADMIN_VIEWER", "DASHBOARD_SALES_VIEW")).isTrue();
        assertThat(service.hasPermission("ROLE_ADMIN_VIEWER", "AUDIT_EDIT_APPROVED")).isFalse();
    }

    private static final List<String> KEYS = List.of("AUDIT_DISCLOSE_MANAGE", "AUDIT_EDIT_APPROVED",
            "PRODUCT_MASTER_MANAGE", "DASHBOARD_QUALITY_VIEW", "DASHBOARD_SALES_VIEW", "ANNOUNCEMENT_ALL_VIEW");

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ROLE_QUALITY           | AUDIT_DISCLOSE_MANAGE,PRODUCT_MASTER_MANAGE,DASHBOARD_QUALITY_VIEW,ANNOUNCEMENT_ALL_VIEW",
            "ROLE_RESPONSIBLE_SALES | AUDIT_DISCLOSE_MANAGE,PRODUCT_MASTER_MANAGE,DASHBOARD_SALES_VIEW,ANNOUNCEMENT_ALL_VIEW",
            "ROLE_DEVICE            | DASHBOARD_QUALITY_VIEW,ANNOUNCEMENT_ALL_VIEW",
            "ROLE_SALES             | DASHBOARD_SALES_VIEW",
            "ROLE_MANUFACTURER      | ''",
    })
    @DisplayName("V180 기본값에 V194 적용: 설정된 세부 권한만 허용")
    void seededRolesGetExactlyTheirPermissions(String roleKey, String allowed) throws Exception {
        role(roleKey, V194.apply(roleKey, seededPermissions(roleKey)));
        List<String> expected = Arrays.asList(allowed.split(","));

        for (String key : KEYS) {
            assertThat(service.hasPermission(roleKey, key)).as(key).isEqualTo(expected.contains(key));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"[\"ALL\"]", "ALL", "[\"X\",\"ALL\"]"})
    @DisplayName("값 전체 또는 배열 항목이 ALL 이면 전체 권한")
    void allGrantsEverything(String permissions) {
        role("ROLE_X", permissions);

        assertThat(service.hasPermission("ROLE_X", "AUDIT_EDIT_APPROVED")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[\"ANNOUNCEMENT_ALL_VIEW\"]",       // 이름에 ALL 이 든 다른 권한
            "[\"AUDIT_EDIT_APPROVED_EXTRA\"]",   // 찾는 키를 포함하는 다른 권한
            "[\"AUDIT_EDIT_APPROVED\"",          // 깨진 JSON
            "[\"AUDIT_EDIT_APPROVED\"] x",       // 뒤에 다른 글자
            "{\"AUDIT_EDIT_APPROVED\":true}",    // 배열이 아님
            "AUDIT_EDIT_APPROVED",               // 배열이 아님
            "",
    })
    @DisplayName("정확히 같은 항목이 없거나 읽을 수 없으면 거부")
    void deniesPartialOrUnreadableValues(String permissions) {
        role("ROLE_X", permissions);

        assertThat(service.hasPermission("ROLE_X", "AUDIT_EDIT_APPROVED")).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    @DisplayName("품질 담당자의 승인된 생산감리 수정·삭제: 권한을 체크해야만 허용")
    void approvedAuditEditNeedsCheckedPermission(boolean checked) throws Exception {
        String seeded = seededPermissions("ROLE_QUALITY");
        role("ROLE_QUALITY", checked ? seeded.replace("[", "[\"AUDIT_EDIT_APPROVED\",") : seeded);
        User quality = User.builder().username("qa").role("ROLE_QUALITY").build();
        ProductionAuditService audits = mock(ProductionAuditService.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(audits, "roleService", service);
        PermissionService accountItems = mock(PermissionService.class);
        when(accountItems.featureOverride(quality, "AUDIT_EDIT_APPROVED")).thenReturn(null);
        ReflectionTestUtils.setField(audits, "permissionService", accountItems);

        assertThat((Boolean) ReflectionTestUtils.invokeMethod(audits, "canEditApproved", quality)).isEqualTo(checked);
    }

    /** V180 이 빈 값에 채우는 역할별 allowed_permissions */
    static String seededPermissions(String roleKey) throws Exception {
        String sql = new ClassPathResource("db/migration/V180__seed_reference_data.sql")
                .getContentAsString(StandardCharsets.UTF_8).replace("\r", "");
        Matcher m = Pattern.compile("NULLIF\\(allowed_permissions, ''\\), '(\\[[^']*])'\\)\\nWHERE role_key = '"
                + roleKey + "'").matcher(sql);
        assertThat(m.find()).as(roleKey + " 시드").isTrue();
        return m.group(1);
    }
}
