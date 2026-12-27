package com.example.ims.service;

import com.example.ims.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SignaturePermissionTest {

    private static final String ALL = "CONTROLLED_DOCUMENT DOCUMENT NCR CAPA CHANGE_CONTROL INTERNAL_AUDIT RELEASE";

    private final PermissionService permissions = mock(PermissionService.class);
    private final SignaturePermission signature = new SignaturePermission(permissions);

    private static User user(String role, String department) {
        return User.builder().username("u").role(role).department(department).build();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "ROLE_QUALITY                          | " + ALL,
            "ROLE_QUALITY_TEAM                     | " + ALL,
            "ROLE_RESPONSIBLE_SALES                | " + ALL,
            "ROLE_DEVICE                           | CONTROLLED_DOCUMENT DOCUMENT CHANGE_CONTROL",
            "ROLE_ADMIN                            | ''",
            "ROLE_SALES                            | " + ALL,
            "ROLE_USER                             | " + ALL,
            "ROLE_MANUFACTURER                     | ''",
            "ROLE_ADMIN,ROLE_QUALITY               | " + ALL,
            "ROLE_QUALITY,ROLE_MANUFACTURER        | ''"
    })
    @DisplayName("전자서명 칸이 있을 때 역할별 서명 가능 문서 유형")
    void matrix(String role, String types) {
        when(permissions.cellCan(any(), anyString(), eq("EDIT"))).thenReturn(true);
        when(permissions.cellCan(any(), eq("officialRecords"), eq("SIGN"))).thenReturn(true);

        assertThat(String.join(" ", signature.signableTypes(user(role, null)))).isEqualTo(types);
    }

    @Test
    @DisplayName("디바이스 담당자는 메뉴 EDIT 권한이 없으면 서명할 수 없고, 부서명은 허용 조건이 아니다")
    void deviceNeedsEditAndDepartmentDoesNotGrant() {
        when(permissions.cellCan(any(), eq("officialRecords"), eq("SIGN"))).thenReturn(true);
        assertThat(signature.signableTypes(user("ROLE_DEVICE", null))).isEmpty();
        assertThat(signature.canSign(user("ROLE_QUALITY", null), "UNKNOWN")).isFalse();
    }

    @Test
    @DisplayName("전자서명 칸이 없으면 어떤 역할도 서명할 수 없다")
    void noSignCell() {
        when(permissions.cellCan(any(), anyString(), eq("EDIT"))).thenReturn(true);

        assertThat(signature.signableTypes(user("ROLE_QUALITY", null))).isEmpty();
        assertThat(signature.signableTypes(user("ROLE_DEVICE", null))).isEmpty();
        assertThat(signature.signableTypes(user("ROLE_USER", "Quality"))).isEmpty();
    }
}
