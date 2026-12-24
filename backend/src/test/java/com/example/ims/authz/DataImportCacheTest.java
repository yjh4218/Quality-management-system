package com.example.ims.authz;

import com.example.ims.dto.DataTransferDto;
import com.example.ims.entity.Role;
import com.example.ims.repository.RoleRepository;
import com.example.ims.service.DataTransferService;
import com.example.ims.service.PermissionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.mockito.Mockito.inOrder;

/** importData 는 모든 테이블을 비우므로 실제 DB 없이 가짜 저장소로 확인한다. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataImportCacheTest {

    @Mock jakarta.persistence.EntityManager entityManager;
    @Mock org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Mock RoleRepository roleRepository;
    @Mock PermissionService permissionService;
    @InjectMocks DataTransferService dataTransferService;

    @Test
    @DisplayName("데이터 가져오기는 역할을 저장한 뒤 권한 캐시를 비운다")
    void clearsPermissionCacheAfterSavingRoles() {
        List<Role> roles = List.of(Role.builder().roleKey("ROLE_IMPORTED").displayName("imported").build());
        DataTransferDto data = new DataTransferDto();
        data.setRoles(roles);

        dataTransferService.importData(data);

        InOrder order = inOrder(roleRepository, permissionService);
        order.verify(roleRepository).saveAll(roles);
        order.verify(permissionService).invalidateCache();
    }
}
