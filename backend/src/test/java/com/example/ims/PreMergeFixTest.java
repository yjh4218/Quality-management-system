package com.example.ims;

import com.example.ims.service.SmsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@ExtendWith(OutputCaptureExtension.class)
class PreMergeFixTest {

    @Autowired SmsService sms;
    @Autowired MockMvc mvc;
    @Autowired com.example.ims.service.MailService mail;
    @Autowired com.example.ims.service.AuditLogService audit;
    @Autowired com.example.ims.repository.UserRepository users;
    @Autowired com.example.ims.repository.DepartmentRepository departments;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired com.example.ims.repository.AuditLogRepository auditRows;
    @Autowired com.example.ims.service.PasswordResetService passwordReset;

    @Test
    void smsDoesNotPretendToSendOrLogTheCode(CapturedOutput output) {
        assertFalse(sms.sendVerificationCode("010-0000-0000", "918273"));
        assertFalse(output.getAll().contains("918273"));
        assertFalse(output.getAll().contains("010-0000-0000"));
    }

    @Test
    void verificationMailFailsLoudlyWhenNotConfigured(CapturedOutput output) {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> mail.sendVerificationCode("x@example.com", "n", "564738"));
        assertFalse(output.getAll().contains("564738"));
    }

    @Test
    void auditChainStaysValidWhenOuterTransactionsCommitLate() throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        var template = new org.springframework.transaction.support.TransactionTemplate(transactions);
        var jobs = new java.util.ArrayList<java.util.concurrent.Future<?>>();
        for (int i = 0; i < 12; i++) {
            jobs.add(pool.submit(() -> template.executeWithoutResult(status -> {
                audit.logAction("tester", "CHAIN_TEST", "d", "c");
                try {
                    Thread.sleep(30);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            })));
        }
        for (var job : jobs) job.get();
        pool.shutdown();

        var result = audit.verifyChain();
        org.junit.jupiter.api.Assertions.assertEquals(Boolean.TRUE, result.get("valid"), result.toString());
    }

    @Test
    void manufacturerCannotReadMasterData() throws Exception {
        for (String url : new String[]{"/api/mail-categories", "/api/admin/master-data/materials",
                "/api/admin/master-data/stickers", "/api/admin/master-data/bom-categories/active",
                "/api/admin/bom-categories/active"}) {
            mvc.perform(get(url).with(org.springframework.security.test.web.servlet.request
                    .SecurityMockMvcRequestPostProcessors.user("m").roles("MANUFACTURER")))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void userManagerCannotReadAnotherCompanysDepartment() throws Exception {
        users.save(com.example.ims.entity.User.builder().username("pm-sales").password("x").name("s")
                .role("ROLE_RESPONSIBLE_SALES").companyName("A사").enabled(true).locked(false).build());
        var other = departments.save(com.example.ims.entity.Department.builder()
                .companyName("B사").name("품질").code("PM-B").build());
        var caller = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user("pm-sales").authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"));

        mvc.perform(get("/api/admin/departments/" + other.getId()).with(caller)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/departments/" + other.getId() + "/roles").with(caller)).andExpect(status().isForbidden());
    }

    @Test
    void auditEntryIsDroppedWhenTheBusinessTransactionRollsBack() {
        long before = auditRows.count();
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(status -> {
            audit.logAction("tester", "ROLLBACK_TEST", "d", "c");
            status.setRollbackOnly();
        });
        org.junit.jupiter.api.Assertions.assertEquals(before, auditRows.count());
    }

    @Test
    void auditEntryIsNotWrittenWhenTheChangeFailsAtCommitTime() {
        users.save(com.example.ims.entity.User.builder().username("dup-a").password("x").name("a")
                .role("ROLE_USER").enabled(true).locked(false).build());
        Long second = users.save(com.example.ims.entity.User.builder().username("dup-b").password("x").name("b")
                .role("ROLE_USER").enabled(true).locked(false).build()).getId();
        long before = auditRows.count();
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> tx.executeWithoutResult(status -> {
            audit.logAction("tester", "FLUSH_FAIL_TEST", "d", "c");
            users.findById(second).orElseThrow().setUsername("dup-a");
        }));
        org.junit.jupiter.api.Assertions.assertEquals(before, auditRows.count());
    }

    @Test
    void scheduledVerificationAlertsAdminsWhenTheChainIsBroken() {
        var service = org.mockito.Mockito.mock(com.example.ims.service.AuditLogService.class);
        var notifications = org.mockito.Mockito.mock(com.example.ims.service.NotificationService.class);
        org.mockito.Mockito.when(service.verifyChain())
                .thenReturn(java.util.Map.of("valid", true, "totalChecked", 0, "legacySkipped", 0))
                .thenReturn(java.util.Map.of("valid", false, "brokenAtId", 7L, "reason", "RECORD_HASH_MISMATCH"));
        var scheduler = new com.example.ims.scheduler.AuditChainVerifyScheduler(service, notifications);
        scheduler.verifyAuditChain();
        org.mockito.Mockito.verifyNoInteractions(notifications);
        scheduler.verifyAuditChain();
        org.mockito.Mockito.verify(notifications).createNotification(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.contains("7"), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq("ROLE_ADMIN"),
                org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.isNull());
    }

    @Test
    void resetLinkEndpointDoesNotRevealWhetherTheAccountExists() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/auth/password-reset/request-link")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"name\":\"n\",\"email\":\"n@example.com\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/auth/password-reset/token-confirm")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"nope\",\"newPassword\":\"New!ValidPass99\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    void manufacturerCannotListBrandsOrSalesChannelsButOtherRolesCan() throws Exception {
        for (String path : new String[]{"/api/brands", "/api/admin/master-data/sales-channels",
                "/api/admin/master-data/sales-channels/active"}) {
            // 다른 역할이 먼저 읽어 캐시가 채워진 뒤에도 제조사는 막혀야 한다.
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
                            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("q").roles("QUALITY")))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
                            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("m").roles("MANUFACTURER")))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        }
    }

    @Autowired com.example.ims.repository.SalesChannelRepository salesChannels;

    @Test
    void manufacturerCanReadChannelNotesButOnlyNamesOfChannels() throws Exception {
        var channel = new com.example.ims.entity.SalesChannel();
        channel.setName("NOTE-CH");
        channel.setSpecialNotes("pallet rule");
        Long id = salesChannels.save(channel).getId();
        var mfr = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user("m").roles("MANUFACTURER");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/sales-channels/names").with(mfr))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$[?(@.name=='NOTE-CH')]").isNotEmpty())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$[0].specialNotes").doesNotExist());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/sales-channels/" + id + "/special-notes").with(mfr))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.legacySpecialNotes").value("pallet rule"));
    }

    @Test
    void manufacturerCanOpenOnlyStickerFilesAttachedToChannelNotes() {
        var userRepo = org.mockito.Mockito.mock(com.example.ims.repository.UserRepository.class);
        var mfrRepo = org.mockito.Mockito.mock(com.example.ims.repository.ManufacturerRepository.class);
        var files = org.mockito.Mockito.mock(com.example.ims.repository.StoredFileRepository.class);
        var notes = org.mockito.Mockito.mock(com.example.ims.repository.ChannelSpecialNoteRepository.class);
        var manufacturer = new com.example.ims.entity.Manufacturer();
        manufacturer.setId(1L);
        manufacturer.setName("mfr");
        org.mockito.Mockito.when(userRepo.findByUsername("m")).thenReturn(java.util.Optional.of(
                com.example.ims.entity.User.builder().username("m").password("x").name("m").role("ROLE_MANUFACTURER")
                        .manufacturer(manufacturer).build()));
        org.mockito.Mockito.when(notes.existsByFileUrl("/uploads/channel_stickers/a.png")).thenReturn(true);
        var controller = new com.example.ims.controller.FileServingController(null, userRepo, mfrRepo, null, null, files, notes,
                org.mockito.Mockito.mock(com.example.ims.service.PlanningSetSharing.class));
        org.junit.jupiter.api.Assertions.assertTrue((Boolean) org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(controller, "canManufacturerAccessFile", "m", "channel_stickers/a.png"));
        org.junit.jupiter.api.Assertions.assertFalse((Boolean) org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(controller, "canManufacturerAccessFile", "m", "channel_stickers/other.png"));
    }

    @Test
    void codeSendingIsCappedPerHour() {
        users.save(com.example.ims.entity.User.builder().username("pm-reset").password("x").name("r")
                .role("ROLE_USER").email("pm-reset@example.com").phone("010-0000-0001")
                .enabled(true).locked(false).build());
        // SMS 미연동이라 발송은 실패하고 코드는 남지 않는다. 시간당 횟수 제한은 적용된다.
        for (int i = 0; i < 5; i++) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> passwordReset.sendVerificationCode("pm-reset", "PHONE"));
        }
        var sixth = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> passwordReset.sendVerificationCode("pm-reset", "PHONE"));
        org.junit.jupiter.api.Assertions.assertTrue(sixth.getMessage().contains("1시간"));
    }

    @Test
    void oldFindPasswordIsGone() throws Exception {
        mvc.perform(post("/api/auth/find-password").header("Origin", "https://trusted.example.com").with(csrf()))
                .andExpect(status().isGone());
    }

    @Test
    @WithMockUser(roles = "MANUFACTURER")
    void manufacturerCannotReadDepartmentRoles() throws Exception {
        mvc.perform(get("/api/admin/departments/1/roles")).andExpect(status().isForbidden());
    }
}
