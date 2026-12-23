package com.example.ims.service;

import com.example.ims.entity.Role;
import com.example.ims.repository.RoleRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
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
}
