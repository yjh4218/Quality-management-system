package com.example.ims.authz;

import com.example.ims.ReferenceRoleSeed;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.repository.RoleRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.CustomUserDetailsService;
import com.example.ims.service.PermissionService;
import com.example.ims.service.RegulatoryCrawlerService;
import com.example.ims.service.SmtpEmailSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/** 권한 테스트 공통: 서버 하나를 함께 쓰고, 메일·외부 호출은 모의 객체로 바꾼다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
abstract class AuthzTestBase {

    static final String ORIGIN = "https://qms-test.kro.kr";
    static final String PASSWORD = "Authz-test-only-1!";
    private static final AtomicInteger IP = new AtomicInteger();

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired CustomUserDetailsService userDetailsService;
    @Autowired PermissionService permissionService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PlatformTransactionManager transactionManager;

    @MockBean SmtpEmailSender smtpEmailSender;
    @MockBean RegulatoryCrawlerService regulatoryCrawlerService;

    void seedRoles() {
        if (roles.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            ReferenceRoleSeed.apply(jdbc);
            // V194 와 같은 기본값
            jdbc.update("UPDATE roles SET allowed_permissions = '[\"AUDIT_DISCLOSE_MANAGE\",' || SUBSTRING(allowed_permissions, 2) "
                    + "WHERE role_key = 'ROLE_RESPONSIBLE_SALES' AND allowed_permissions NOT LIKE '%AUDIT_DISCLOSE_MANAGE%'");
        }
        permissionService.invalidateCache();
    }

    Role saveRole(String key, String menusJson, String permsJson) {
        Role role = roles.findByRoleKey(key).orElseGet(() -> Role.builder().roleKey(key).displayName(key).build());
        role.setAllowedMenus(menusJson);
        role.setAllowedPermissions(permsJson);
        Role saved = roles.save(role);
        permissionService.invalidateCache();
        return saved;
    }

    User saveUser(String username, String roleKey, String company) {
        return users.findByUsername(username).orElseGet(() -> users.save(User.builder()
                .username(username)
                .password(passwordEncoder.encode(PASSWORD))
                .name(username)
                .companyName(company)
                .role(roleKey)
                .enabled(true)
                .build()));
    }

    /** 역할은 사내 역할이고 부서가 "제조사"인 계정. */
    User saveDepartmentMaker(String username, String roleKey, String company, Manufacturer manufacturer) {
        User user = saveUser(username, roleKey, company);
        user.setDepartment("제조사");
        user.setManufacturer(manufacturer);
        return users.save(user);
    }

    /** 실제 로그인과 같은 권한 목록으로 요청한다. username 이 null 이면 비로그인. */
    MockHttpServletRequestBuilder as(String username, MockHttpServletRequestBuilder builder) {
        int n = IP.incrementAndGet();
        builder.header("Origin", ORIGIN).with(csrf()).with(request -> {
            // 요청 횟수 제한에 걸리지 않도록 요청마다 다른 주소를 쓴다
            request.setRemoteAddr("10." + (n >> 16 & 255) + "." + (n >> 8 & 255) + "." + (n & 255));
            return request;
        });
        if (username != null) {
            builder.with(user(userDetailsService.loadUserByUsername(username)));
        }
        return builder;
    }

    /** 요청이 남긴 변경을 모두 되돌린다. */
    <T> T rolledBack(ThrowingSupplier<T> action) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            status.setRollbackOnly();
            try {
                return action.get();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** 권한 거부 응답인지 본다. 일부 확인은 403 이 아니라 안내 문구가 담긴 400 으로 거부한다. */
    static boolean denied(MvcResult result) throws Exception {
        int status = result.getResponse().getStatus();
        if (status == 401 || status == 403) {
            return true;
        }
        Exception resolved = result.getResolvedException();
        if (status != 400 || resolved == null || resolved.getClass() != RuntimeException.class) {
            return false;
        }
        String message = String.valueOf(resolved.getMessage());
        return message.contains("권한이 없습니다") || message.contains("권한이 필요");
    }

    interface ThrowingSupplier<T> {
        T get() throws Exception;
    }
}
