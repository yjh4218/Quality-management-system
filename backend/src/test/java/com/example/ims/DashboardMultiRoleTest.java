package com.example.ims;

import com.example.ims.entity.User;
import com.example.ims.service.DashboardService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class DashboardMultiRoleTest {

    @Autowired private DashboardService dashboardService;

    @Test
    void adminRoleAmongSeveralGetsAdminDashboard() {
        User user = User.builder().username("multi_admin").role("ROLE_QUALITY,ROLE_ADMIN").build();

        assertThat(dashboardService.getDashboardData(user).getPendingUsers()).isNotNull();
    }
}
