package com.example.ims.authz;

import com.example.ims.entity.Role;
import com.example.ims.entity.User;
import com.example.ims.service.CustomUserDetailsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.Cookie;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 세션 로그인 요청의 계정 상태 확인과 기존 로그인 동작. */
class SessionAuthorityRefreshTest extends AuthzTestBase {

    @SpyBean
    private CustomUserDetailsService userDetails;
    @Autowired
    private EntityManagerFactory emf;

    @Autowired
    private ObjectMapper objectMapper;

    private User user;

    @BeforeEach
    void setUp() {
        seedRoles();
        user = saveUser("sr_" + UUID.randomUUID().toString().substring(0, 8), "ROLE_QUALITY", "더파운더즈");
    }

    private Cookie login(String password) throws Exception {
        var response = mockMvc.perform(as(null, post("/api/auth/login")
                .param("username", user.getUsername()).param("password", password))).andReturn().getResponse();
        assertEquals(200, response.getStatus(), "로그인");
        return response.getCookie("QMS_SESSION_V2");
    }

    private MockHttpServletResponse me(Cookie session) throws Exception {
        return mockMvc.perform(get("/api/auth/me").cookie(session)).andReturn().getResponse();
    }

    private boolean loggedIn(Cookie session) throws Exception {
        var response = me(session);
        return response.getStatus() == 200 && response.getContentAsString().contains(user.getUsername());
    }

    @Test
    @DisplayName("로그인 직후 통과하고 로그아웃 후 거부한다")
    void loginAndLogout() throws Exception {
        Cookie session = login(PASSWORD);
        assertTrue(loggedIn(session));
        mockMvc.perform(post("/api/auth/logout").cookie(session).header("Origin", ORIGIN).with(csrf()));
        assertEquals(401, me(session).getStatus());
    }

    @Test
    @DisplayName("계정이 잠겨도 기존 세션은 유지하고 새 로그인은 막는다")
    void lockedAccount() throws Exception {
        Cookie session = login(PASSWORD);
        jdbc.update("UPDATE users SET locked = TRUE WHERE id = ?", user.getId());
        assertTrue(loggedIn(session));
        var response = mockMvc.perform(as(null, post("/api/auth/login")
                .param("username", user.getUsername()).param("password", PASSWORD))).andReturn().getResponse();
        assertEquals(401, response.getStatus(), "새 로그인");
    }

    @Test
    @DisplayName("역할 화면에서 저장하면 같은 세션의 다음 요청에 반영된다")
    void savedRoleAppliesThroughCaches() throws Exception {
        assertRoleChangeApplies(role -> {
            User admin = saveUser("sr_admin_" + role.getId(), "ROLE_ADMIN", "더파운더즈");
            var response = mockMvc.perform(as(admin.getUsername(), put("/api/admin/roles/{id}", role.getId())
                    .contentType("application/json").content(objectMapper.writeValueAsString(role))))
                    .andReturn().getResponse();
            assertEquals(200, response.getStatus(), response.getContentAsString());
        });
    }

    private interface RoleSave {
        void save(Role role) throws Exception;
    }

    /** INGREDIENT_SAFETY_VIEW 는 hasAuthority, supplierManagement 는 @perm.can 으로 확인하는 API 다. */
    private void assertRoleChangeApplies(RoleSave save) throws Exception {
        String key = "ROLE_SR_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Role role = saveRole(key, "{\"supplierManagement\":[\"VIEW\"]}", "[\"INGREDIENT_SAFETY_VIEW\"]");
        user.setRole(key);
        users.save(user);
        Cookie session = login(PASSWORD);
        for (int i = 0; i < 2; i++) {
            assertNotEquals(403, scanStatus(session));
            assertEquals(200, status(session, "/api/quality/suppliers/qualifications"));
        }

        role.setAllowedMenus("{}");
        role.setAllowedPermissions("[]");
        save.save(role);

        assertEquals(403, scanStatus(session));
        assertEquals(403, status(session, "/api/quality/suppliers/qualifications"));
    }

    private int scanStatus(Cookie session) throws Exception {
        return mockMvc.perform(post("/api/compliance/evaluate-precautions").cookie(session).header("Origin", ORIGIN)
                .with(csrf()).contentType("application/json").content("{}")).andReturn().getResponse().getStatus();
    }

    private int status(Cookie session, String path) throws Exception {
        return mockMvc.perform(get(path).cookie(session)).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("삭제된 계정의 세션은 끝난다")
    void deletedAccount() throws Exception {
        Cookie session = login(PASSWORD);
        jdbc.update("DELETE FROM users WHERE id = ?", user.getId());
        assertEquals(401, me(session).getStatus());
    }

    @Test
    @DisplayName("계정 조회에 실패하면 요청을 처리하지 않는다")
    void lookupFailure() throws Exception {
        Cookie session = login(PASSWORD);
        doThrow(new org.springframework.dao.QueryTimeoutException("test")).when(userDetails).loadUserByUsername(anyString());
        assertEquals(503, me(session).getStatus());
        org.mockito.Mockito.reset(userDetails);
        assertTrue(loggedIn(session), "조회가 복구되면 같은 세션을 쓴다");
    }

    @Test
    @DisplayName("비밀번호를 바꿔도 현재 세션은 유지된다")
    void changePassword() throws Exception {
        Cookie session = login(PASSWORD);
        String next = PASSWORD + "-next";
        var response = mockMvc.perform(post("/api/auth/change-password").cookie(session).header("Origin", ORIGIN)
                        .with(csrf()).contentType("application/json")
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"" + next + "\"}"))
                .andReturn().getResponse();
        assertEquals(200, response.getStatus(), response.getContentAsString());
        assertTrue(loggedIn(session));
        assertTrue(loggedIn(login(next)));
    }

    @Test
    @DisplayName("동시 세션은 5개까지 유지된다")
    void concurrentSessions() throws Exception {
        List<Cookie> sessions = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sessions.add(login(PASSWORD));
            Thread.sleep(20);
        }
        assertEquals(false, loggedIn(sessions.get(0)), "가장 오래된 세션");
        for (Cookie session : sessions.subList(1, 6)) {
            assertTrue(loggedIn(session));
        }
    }

    @Test
    @DisplayName("요청당 계정 재조회 쿼리 수")
    void queriesPerRequest() throws InterruptedException {
        // 통계는 전체 스레드를 세므로, 기동 때 도는 파일 백업 스레드가 끝난 뒤에 센다.
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().equals("FileStorageSyncThread")) {
                thread.join();
            }
        }
        var statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        userDetails.loadUserByUsername(user.getUsername());
        long count = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        System.out.println("[authz] queriesPerRefresh=" + count);
        assertTrue(count <= 3, "쿼리 수 " + count);
    }
}
