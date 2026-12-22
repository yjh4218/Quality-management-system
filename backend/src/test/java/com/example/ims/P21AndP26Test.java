package com.example.ims;

import com.example.ims.dto.ElectronicSignatureRequest;
import com.example.ims.dto.ElectronicSignatureResponse;
import com.example.ims.entity.ElectronicSignature;
import com.example.ims.entity.SignatureMeaning;
import com.example.ims.entity.SignatureReauthMethod;
import com.example.ims.entity.User;
import com.example.ims.repository.ElectronicSignatureRepository;
import com.example.ims.repository.OfficialRecordPolicyRepository;
import com.example.ims.repository.Part11AssessmentItemRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.OfficialRecordPolicyService;
import com.example.ims.service.SignatureContentResolver;
import com.example.ims.service.SystemInitializationService;
import com.example.ims.util.MigrationTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class P21AndP26Test {

    @Test
    @DisplayName("P2-1: MigrationTask 기동 시 런타임 ALTER TABLE 및 CREATE TABLE 실행이 0건이어야 함")
    void migrationTask_executesZeroRuntimeDdl() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        MigrationTask task = new MigrationTask(jdbcTemplate, encoder);
        task.run();

        verify(jdbcTemplate, never()).execute(anyString());
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
        verify(jdbcTemplate, never()).update(anyString());
    }

    @Test
    @DisplayName("P2-1: SystemInitializationService 기동 시 ALTER TABLE / 런타임 시딩이 0건이며 prod Fail-Fast는 유지")
    void systemInit_executesZeroRuntimeDdlAndKeepsProdFailFast() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        UserRepository userRepo = mock(UserRepository.class);
        when(userRepo.findByUsername("admin")).thenReturn(Optional.of(
                User.builder().username("admin").name("관리자").companyName("회사").role("ROLE_ADMIN").enabled(true).locked(false).build()
        ));
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        MockEnvironment localEnv = new MockEnvironment();
        localEnv.setActiveProfiles("local");

        TransactionTemplate txTemplate = new TransactionTemplate();
        txTemplate.setTransactionManager(new org.springframework.transaction.support.AbstractPlatformTransactionManager() {
            @Override protected Object doGetTransaction() { return new Object(); }
            @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {}
            @Override protected void doCommit(org.springframework.transaction.support.DefaultTransactionStatus status) {}
            @Override protected void doRollback(org.springframework.transaction.support.DefaultTransactionStatus status) {}
        });

        SystemInitializationService initService = new SystemInitializationService(
                jdbcTemplate, userRepo, encoder, localEnv,
                mock(com.example.ims.service.MailCategoryService.class),
                mock(com.example.ims.service.MailTemplateService.class),
                mock(com.example.ims.repository.SalesChannelRepository.class),
                mock(com.example.ims.service.DocumentRequestService.class),
                mock(com.example.ims.repository.ChannelNoteCategoryRepository.class),
                mock(com.example.ims.repository.ChannelSpecialNoteRepository.class),
                txTemplate,
                mock(OfficialRecordPolicyService.class),
                mock(com.example.ims.service.CsvValidationService.class),
                mock(com.example.ims.repository.DynamicScreenRepository.class),
                mock(com.example.ims.repository.MasterDataSourceRepository.class),
                mock(com.example.ims.repository.SearchFieldCatalogRepository.class),
                mock(com.example.ims.repository.ScreenSearchFieldRepository.class),
                mock(com.example.ims.repository.ScreenGridColumnRepository.class)
        );

        initService.seedAndRepairData("SafeAdminPass123!");

        // 기준 데이터(DML) 시딩은 허용하되, 런타임 스키마 변경(DDL)은 없어야 한다.
        org.mockito.Mockito.mockingDetails(jdbcTemplate).getInvocations().forEach(inv -> {
            Object first = inv.getArguments().length > 0 ? inv.getArguments()[0] : null;
            if (first instanceof String sql) {
                org.junit.jupiter.api.Assertions.assertFalse(
                        sql.trim().toUpperCase().matches("(?s)^(ALTER|CREATE|DROP|TRUNCATE)\\b.*"), sql);
            }
        });

        // prod Fail-Fast 유지 검증
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        SystemInitializationService prodService = new SystemInitializationService(
                jdbcTemplate, userRepo, encoder, prodEnv,
                mock(com.example.ims.service.MailCategoryService.class),
                mock(com.example.ims.service.MailTemplateService.class),
                mock(com.example.ims.repository.SalesChannelRepository.class),
                mock(com.example.ims.service.DocumentRequestService.class),
                mock(com.example.ims.repository.ChannelNoteCategoryRepository.class),
                mock(com.example.ims.repository.ChannelSpecialNoteRepository.class),
                txTemplate,
                mock(OfficialRecordPolicyService.class),
                mock(com.example.ims.service.CsvValidationService.class),
                mock(com.example.ims.repository.DynamicScreenRepository.class),
                mock(com.example.ims.repository.MasterDataSourceRepository.class),
                mock(com.example.ims.repository.SearchFieldCatalogRepository.class),
                mock(com.example.ims.repository.ScreenSearchFieldRepository.class),
                mock(com.example.ims.repository.ScreenGridColumnRepository.class)
        );
        assertThatThrownBy(() -> prodService.validateProdAdminPassword("admin"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("P2-6: 전자서명 문서 내용 해시 저장, DB 변조 탐지, 문서 수정 시 자동 무효화 검증")
    void electronicSignature_contentHashAndInvalidation() {
        ElectronicSignatureRepository sigRepo = mock(ElectronicSignatureRepository.class);
        Part11AssessmentItemRepository part11Repo = mock(Part11AssessmentItemRepository.class);
        OfficialRecordPolicyRepository policyRepo = mock(OfficialRecordPolicyRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        SignatureContentResolver resolver = mock(SignatureContentResolver.class);
        OfficialRecordPolicyService service = new OfficialRecordPolicyService(
                sigRepo, part11Repo, policyRepo, userRepo, encoder, new ObjectMapper(), resolver,
                mock(com.example.ims.service.AuditLogService.class)
        );

        User signer = User.builder()
                .id(1L).username("qa_signer").password("encoded")
                .name("품질담당").department("QA").position("팀장").role("ROLE_QUALITY_TEAM").enabled(true).build();
        when(userRepo.findByUsername("qa_signer")).thenReturn(Optional.of(signer));
        when(encoder.matches("validPw!", "encoded")).thenReturn(true);

        final ElectronicSignature[] holder = new ElectronicSignature[1];
        when(sigRepo.save(any(ElectronicSignature.class))).thenAnswer(inv -> {
            ElectronicSignature s = inv.getArgument(0);
            if (s.getId() == null) s.setId(99L);
            holder[0] = s;
            return s;
        });

        var original = new SignatureContentResolver.Snapshot("SOP-001", "원본 SOP", "원본 절차서 내용");
        var changed = new SignatureContentResolver.Snapshot("SOP-001", "원본 SOP", "변조된 내용");
        when(resolver.supports("CONTROLLED_DOCUMENT")).thenReturn(true);
        when(resolver.load("CONTROLLED_DOCUMENT", 555L)).thenReturn(Optional.of(original));
        ElectronicSignatureRequest req = ElectronicSignatureRequest.builder()
                .documentType("CONTROLLED_DOCUMENT")
                .targetId(555L)
                .targetNumber("SOP-001")
                .targetTitle("원본 SOP")
                .signatureMeaning(SignatureMeaning.APPROVER)
                .signatureReason("승인")
                .password("validPw!")
                .reauthMethod(SignatureReauthMethod.PASSWORD)
                .build();

        // 1. 서명 생성 시 contentHash 저장 & 정상 검증 통과
        ElectronicSignatureResponse created = service.createSignature(req, "qa_signer", "127.0.0.1", "JUnit");
        assertThat(created.getContentHash()).hasSize(64);
        assertThat(created.getIsIntegrityValid()).isTrue();
        assertThat(created.getRequiresResign()).isFalse();

        ElectronicSignature stored = holder[0];
        when(sigRepo.findById(99L)).thenReturn(Optional.of(stored));

        ElectronicSignatureResponse verifiedOk = service.verifySignature(99L);
        assertThat(verifiedOk.getIsIntegrityValid()).isTrue();

        // 2. 문서 본문 변경 시 검증 실패
        when(resolver.load("CONTROLLED_DOCUMENT", 555L)).thenReturn(Optional.of(changed));
        ElectronicSignatureResponse verifiedChanged = service.verifySignature(99L);
        assertThat(verifiedChanged.getIsIntegrityValid()).isFalse();
        when(resolver.load("CONTROLLED_DOCUMENT", 555L)).thenReturn(Optional.of(original));

        // 3. DB 직접 변조(예: signatureHash 훼손) 시 검증 실패
        String origHash = stored.getSignatureHash();
        stored.setSignatureHash("0".repeat(64));
        ElectronicSignatureResponse verifiedTampered = service.verifySignature(99L);
        assertThat(verifiedTampered.getIsIntegrityValid()).isFalse();
        stored.setSignatureHash(origHash);

        // 4. 서명 완료 문서 수정 시 기존 서명 자동 무효화(requiresResign=true, isRevoked=true)
        when(sigRepo.findByDocumentTypeAndTargetIdOrderBySignedAtDesc("CONTROLLED_DOCUMENT", 555L))
                .thenReturn(List.of(stored));
        int invalidated = service.invalidateSignaturesForDocument(
                "CONTROLLED_DOCUMENT", 555L, "문서 내용 수정으로 재서명 필요", "editor_user");
        assertThat(invalidated).isEqualTo(1);
        assertThat(stored.getIsRevoked()).isTrue();
        assertThat(stored.getRequiresResign()).isTrue();

        ElectronicSignatureResponse afterInvalidation = service.verifySignature(99L);
        assertThat(afterInvalidation.getIsIntegrityValid()).isFalse();
        assertThat(afterInvalidation.getRequiresResign()).isTrue();
    }
}
