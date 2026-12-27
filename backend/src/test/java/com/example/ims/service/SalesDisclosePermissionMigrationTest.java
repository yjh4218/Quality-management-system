package com.example.ims.service;

import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.RoleRepository;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEFAULTS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/** V194: ROLE_RESPONSIBLE_SALES 에 AUDIT_DISCLOSE_MANAGE 만 더한다. Spring 서버를 띄우지 않는다. */
class SalesDisclosePermissionMigrationTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "ROLE_RESPONSIBLE_SALES | [\"PRODUCT_MASTER_MANAGE\",\"DASHBOARD_SALES_VIEW\"] | [\"AUDIT_DISCLOSE_MANAGE\",\"PRODUCT_MASTER_MANAGE\",\"DASHBOARD_SALES_VIEW\"]",
            "ROLE_RESPONSIBLE_SALES | []                               | [\"AUDIT_DISCLOSE_MANAGE\"]",
            "ROLE_RESPONSIBLE_SALES | [ ]                              | [\"AUDIT_DISCLOSE_MANAGE\"]",
            "ROLE_RESPONSIBLE_SALES | [\"X\",\"AUDIT_DISCLOSE_MANAGE\"] | [\"X\",\"AUDIT_DISCLOSE_MANAGE\"]",
            "ROLE_RESPONSIBLE_SALES | [\"ALL\"]                        | [\"ALL\"]",
            "ROLE_RESPONSIBLE_SALES | ALL                              | ALL",
            "ROLE_RESPONSIBLE_SALES | {\"a\":1}                        | {\"a\":1}",
            "ROLE_RESPONSIBLE_SALES | [\"X\"                           | [\"X\"",
            "ROLE_RESPONSIBLE_SALES | ``                               | ``",
            "ROLE_DEVICE            | [\"DASHBOARD_QUALITY_VIEW\"]     | [\"DASHBOARD_QUALITY_VIEW\"]",
            "ROLE_SALES             | []                               | []",
    })
    @DisplayName("V194 적용 결과")
    void migrationResult(String roleKey, String before, String after) throws Exception {
        assertThat(V194.apply(roleKey, before)).isEqualTo(after);
    }

    private final UserRepository users = mock(UserRepository.class);
    private final ProductionAuditRepository audits = mock(ProductionAuditRepository.class);

    /** 책임판매관리자 시드값에 V194 를 적용한 권한을 가진 실제 RoleService 를 쓰는 생산감리 서비스 */
    private ProductionAuditService auditService(String roleKey) throws Exception {
        RoleRepository roles = mock(RoleRepository.class);
        String permissions = V194.apply(roleKey, RoleServicePermissionTest.seededPermissions(roleKey));
        when(roles.findByRoleKey(roleKey))
                .thenReturn(Optional.of(Role.builder().roleKey(roleKey).allowedPermissions(permissions).build()));
        ProductionAuditService service = mock(ProductionAuditService.class,
                withSettings().defaultAnswer(org.mockito.Mockito.CALLS_REAL_METHODS));
        ReflectionTestUtils.setField(service, "roleService", new RoleService(roles,
                mock(ApplicationEventPublisher.class), mock(AuditLogService.class), mock(PermissionService.class)));
        ReflectionTestUtils.setField(service, "userRepository", users);
        com.example.ims.service.PermissionService accountPermissions = mock(com.example.ims.service.PermissionService.class);
        // 계정별 설정 없음: 역할 권한을 그대로 쓴다
        when(accountPermissions.featureOverride(any(), any())).thenReturn(null);
        ReflectionTestUtils.setField(service, "permissionService", accountPermissions);
        ReflectionTestUtils.setField(service, "repository", audits);
        ReflectionTestUtils.setField(service, "productRepository", mock(ProductRepository.class, RETURNS_DEFAULTS));
        ReflectionTestUtils.setField(service, "packagingSpecificationRepository",
                mock(com.example.ims.repository.PackagingSpecificationRepository.class));
        com.example.ims.repository.ManufacturerRepository manufacturers =
                mock(com.example.ims.repository.ManufacturerRepository.class);
        when(manufacturers.findAll()).thenReturn(List.of(
                com.example.ims.entity.Manufacturer.builder().name("제조사A").build()));
        ReflectionTestUtils.setField(service, "manufacturerRepository", manufacturers);
        ReflectionTestUtils.setField(service, "channelStickerImageRepository",
                mock(com.example.ims.repository.ChannelStickerImageRepository.class));
        return service;
    }

    private void user(String roleKey, String company) {
        when(users.findByUsername("u")).thenReturn(Optional.of(
                User.builder().username("u").role(roleKey).companyName(company).build()));
    }

    private void audit(long id, String manufacturer, boolean disclosed) {
        ProductionAudit audit = new ProductionAudit();
        audit.setId(id);
        audit.setItemCode("I-" + id);
        audit.setManufacturerName(manufacturer);
        audit.setDisclosed(disclosed);
        audit.setIsDeleted(false);
        when(audits.findById(id)).thenReturn(Optional.of(audit));
    }

    @Test
    @DisplayName("책임판매관리자: 목록·단건·미진행을 전부 조회하고 승인된 감리는 수정할 수 없다")
    void responsibleSalesSeesAllButCannotEditApproved() throws Exception {
        ProductionAuditService service = auditService("ROLE_RESPONSIBLE_SALES");
        user("ROLE_RESPONSIBLE_SALES", "본사");
        audit(1, "제조사A", false);

        service.getAllAudits("u", null);
        assertThat(service.getAuditById(1L, "u")).isNotNull();
        service.getPendingAudits("u", null);

        verify(audits).findByIsDeletedFalse();
        verify(audits).findPendingProducts();
        User sales = users.findByUsername("u").orElseThrow();
        assertThat((Boolean) ReflectionTestUtils.invokeMethod(service, "canEditApproved", sales)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"ROLE_DEVICE", "ROLE_MANUFACTURER"})
    @DisplayName("장치 담당·제조사: 자기 업체의 공개된 감리만 조회한다")
    void othersSeeOnlyOwnDisclosed(String roleKey) throws Exception {
        ProductionAuditService service = auditService(roleKey);
        user(roleKey, "제조사A");
        audit(1, "제조사A", true);
        audit(2, "제조사A", false);
        audit(3, "제조사B", true);

        service.getAllAudits("u", null);
        service.getPendingAudits("u", null);

        verify(audits).findByManufacturerNameAndIsDisclosedTrueAndIsDeletedFalse(any());
        verify(audits).findPendingProductsByManufacturerAndIsDisclosedTrue(any());
        assertThat(service.getAuditById(1L, "u")).isNotNull();
        for (long id : List.of(2L, 3L)) {
            assertThatThrownBy(() -> service.getAuditById(id, "u"))
                    .isInstanceOf("ROLE_MANUFACTURER".equals(roleKey) && id == 3L
                            ? jakarta.persistence.EntityNotFoundException.class : AccessDeniedException.class);
        }
    }
}
