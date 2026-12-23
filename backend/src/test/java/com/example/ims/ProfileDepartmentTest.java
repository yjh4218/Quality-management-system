package com.example.ims;

import com.example.ims.entity.Department;
import com.example.ims.entity.User;
import com.example.ims.repository.DepartmentRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.PermissionService;
import com.example.ims.service.RoleService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "cors.allowed-origins=https://trusted.example.com")
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ProfileDepartmentTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @MockitoBean(name = "perm") private PermissionService perm;
    @MockitoBean private RoleService roleService;

    @Test
    @DisplayName("본인은 부서를 바꿀 수 없고 관리자만 바꾼다")
    void onlyAdminChangesDepartment() throws Exception {
        User me = userRepository.save(User.builder().username("dept_self").name("본인").password("x")
                .role("ROLE_QUALITY").companyName("더파운더즈").department("QA파트").enabled(true).build());

        userRepository.save(User.builder().username("boss").name("관리자").password("x")
                .role("ROLE_ADMIN").companyName("더파운더즈").enabled(true).build());

        mockMvc.perform(put("/api/auth/profile").with(user("dept_self").roles("QUALITY")).with(csrf()).header("Origin", "https://trusted.example.com")
                        .contentType("application/json").content("{\"name\":\"본인\",\"department\":\"QC파트\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/users/" + me.getId() + "/department")
                        .with(user("dept_self").roles("QUALITY")).with(csrf()).header("Origin", "https://trusted.example.com")
                        .contentType("application/json").content("{\"department\":\"QC파트\"}"))
                .andExpect(status().isForbidden());
        assertThat(userRepository.findById(me.getId()).orElseThrow().getDepartment()).isEqualTo("QA파트");

        mockMvc.perform(put("/api/admin/users/" + me.getId() + "/department")
                        .with(user("boss").roles("ADMIN")).with(csrf()).header("Origin", "https://trusted.example.com")
                        .contentType("application/json").content("{\"department\":\"QC파트\"}"))
                .andExpect(status().isOk());
        assertThat(userRepository.findById(me.getId()).orElseThrow().getDepartment()).isEqualTo("QC파트");
    }

    @Test
    @DisplayName("부서 이름은 관리자만 바꾸고, 다른 항목은 편집 권한으로 바꿀 수 있다")
    void onlyAdminRenamesDepartment() throws Exception {
        when(perm.can(any(), any())).thenReturn(true);
        userRepository.save(User.builder().username("dept_editor").name("편집자").password("x")
                .role("ROLE_QUALITY").companyName("더파운더즈").enabled(true).build());
        userRepository.save(User.builder().username("dept_boss").name("관리자").password("x")
                .role("ROLE_ADMIN").companyName("더파운더즈").enabled(true).build());
        Department dept = departmentRepository.save(
                Department.builder().companyName("더파운더즈").code("RENAME").name("이름시험팀").build());
        String path = "/api/admin/departments/" + dept.getId();
        String renamed = "{\"companyName\":\"더파운더즈\",\"code\":\"RENAME\",\"name\":\"바꾼팀\"}";

        mockMvc.perform(put(path).with(user("dept_editor").roles("QUALITY")).with(csrf())
                        .header("Origin", "https://trusted.example.com")
                        .contentType("application/json").content(renamed))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path).with(user("dept_editor").roles("QUALITY")).with(csrf())
                        .header("Origin", "https://trusted.example.com").contentType("application/json")
                        .content(renamed.replace("바꾼팀", "이름시험팀").replace("}", ",\"displayOrder\":3}")))
                .andExpect(status().isOk());
        assertThat(departmentRepository.findById(dept.getId()).orElseThrow().getName()).isEqualTo("이름시험팀");

        mockMvc.perform(put(path).with(user("dept_boss").roles("ADMIN")).with(csrf())
                        .header("Origin", "https://trusted.example.com")
                        .contentType("application/json").content(renamed))
                .andExpect(status().isOk());
        assertThat(departmentRepository.findById(dept.getId()).orElseThrow().getName()).isEqualTo("바꾼팀");
    }

    @Test
    @DisplayName("사용자 편집 권한만으로는 권한 변경·가입 승인·직책 지정을 할 수 없다")
    void onlyAdminGrantsAdminRole() throws Exception {
        when(perm.can(any(), any())).thenReturn(true);
        when(roleService.isValidRole(any())).thenReturn(true);
        User me = userRepository.save(User.builder().username("role_self").name("본인").password("x")
                .role("ROLE_RESPONSIBLE_SALES").companyName("더파운더즈").enabled(true).build());
        User other = userRepository.save(User.builder().username("role_other").name("동료").password("x")
                .role("ROLE_QUALITY").companyName("더파운더즈").enabled(true).build());

        for (String path : new String[] {"/api/admin/users/" + me.getId() + "/role",
                "/api/admin/users/" + other.getId() + "/role"}) {
            mockMvc.perform(put(path).with(user("role_self").roles("RESPONSIBLE_SALES")).with(csrf())
                            .header("Origin", "https://trusted.example.com")
                            .contentType("application/json").content("{\"role\":\"ROLE_ADMIN\"}"))
                    .andExpect(status().isForbidden());
        }
        User pending = userRepository.save(User.builder().username("role_pending").name("가입 대기").password("x")
                .role("ROLE_QUALITY").companyName("더파운더즈").enabled(false).build());
        for (String path : new String[] {"/api/admin/users/" + pending.getId() + "/approve",
                "/api/admin/users/" + pending.getId() + "/toggle-status",
                "/api/admin/departments/1/roles"}) {
            mockMvc.perform(post(path).with(user("role_self").roles("RESPONSIBLE_SALES")).with(csrf())
                            .header("Origin", "https://trusted.example.com")
                            .contentType("application/json")
                            .content("{\"roleCode\":\"DEPT_HEAD\",\"userId\":" + other.getId() + "}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(delete("/api/admin/departments/1/roles/DEPT_HEAD")
                        .with(user("role_self").roles("RESPONSIBLE_SALES")).with(csrf())
                        .header("Origin", "https://trusted.example.com"))
                .andExpect(status().isForbidden());
        assertThat(userRepository.findById(pending.getId()).orElseThrow().isEnabled()).isFalse();
        assertThat(userRepository.findById(me.getId()).orElseThrow().getRole()).isEqualTo("ROLE_RESPONSIBLE_SALES");
        assertThat(userRepository.findById(other.getId()).orElseThrow().getRole()).isEqualTo("ROLE_QUALITY");
    }
}
