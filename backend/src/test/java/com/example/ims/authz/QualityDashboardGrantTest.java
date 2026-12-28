package com.example.ims.authz;

import com.example.ims.ReferenceRoleSeed;
import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.entity.UserPermissionOverride;
import com.example.ims.repository.UserPermissionOverrideRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** V205: 품질 담당자 역할의 입고 품질 검사 대시보드 조회 칸. */
class QualityDashboardGrantTest extends AuthzTestBase {

    private static final String CELL = "\"qualityDashboard\":[\"VIEW\"";

    @Autowired UserPermissionOverrideRepository overrides;

    private String menusOf(String roleKey) {
        return jdbc.queryForObject("SELECT allowed_menus FROM roles WHERE role_key = ?", String.class, roleKey);
    }

    @Test
    @DisplayName("빈 값·키 없음·빈 목록에 조회 칸을 한 번만 넣고 다른 역할은 두며, 끄거나 계정에서 빼면 닫힌다")
    void grant() {
        seedRoles();
        Role quality = roles.findByRoleKey("ROLE_QUALITY").orElseThrow();
        String menus = quality.getAllowedMenus();
        String permissions = quality.getAllowedPermissions();
        String others = menusOf("ROLE_SALES");
        try {
            for (String before : new String[] {null, "{}", "{\"quality\":[\"VIEW\"]}",
                    "{\"qualityDashboard\":[]}", "{\"qualityDashboard\":[\"EXPORT\"]}"}) {
                saveRole("ROLE_QUALITY", before, permissions);
                ReferenceRoleSeed.apply(jdbc);
                ReferenceRoleSeed.apply(jdbc);
                assertThat(menusOf("ROLE_QUALITY")).as(String.valueOf(before)).containsOnlyOnce(CELL);
            }
            assertThat(menusOf("ROLE_SALES")).isEqualTo(others);

            User user = saveUser("qd_quality", "ROLE_QUALITY", "더파운더즈");
            permissionService.invalidateCache();
            assertThat(permissionService.userCan(user, "qualityDashboard", "VIEW")).isTrue();

            UserPermissionOverride deny = new UserPermissionOverride();
            deny.setUserId(user.getId());
            deny.setMenuKey("qualityDashboard");
            deny.setAction("VIEW");
            deny.setEffect(UserPermissionOverride.DENY);
            deny.setReason("시험");
            deny.setCreatedBy("test");
            deny.setCreatedAt(java.time.LocalDateTime.now());
            overrides.save(deny);
            permissionService.forgetOverrides(user.getId());
            assertThat(permissionService.userCan(user, "qualityDashboard", "VIEW")).isFalse();
            overrides.delete(deny);
            permissionService.forgetOverrides(user.getId());

            saveRole("ROLE_QUALITY", "{\"quality\":[\"VIEW\"]}", permissions);
            assertThat(permissionService.userCan(user, "qualityDashboard", "VIEW")).isFalse();
        } finally {
            saveRole("ROLE_QUALITY", menus, permissions);
        }
    }
}
