package com.example.ims;

import com.example.ims.dto.ElectronicSignatureRequest;
import com.example.ims.dto.ElectronicSignatureResponse;
import com.example.ims.entity.*;
import com.example.ims.repository.*;
import com.example.ims.service.OfficialRecordPolicyService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 2-6: 서명은 서버가 DB에서 읽은 문서 내용에 결속되고, 서명 후 변경은 탐지된다. */
@SpringBootTest
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class SignatureContentBindingTest {

    private static final String PASSWORD = "Signer-Test-9!x";

    @Autowired private OfficialRecordPolicyService service;
    @Autowired private ControlledDocumentRepository documentRepository;
    @Autowired private CapaRecordRepository capaRepository;
    @Autowired private NonConformanceReportRepository ncrRepository;
    @Autowired private ElectronicSignatureRepository signatureRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EntityManager entityManager;
    @Autowired private org.springframework.test.web.servlet.MockMvc mockMvc;

    @Autowired private com.example.ims.repository.RoleRepository seedRoleRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate seedJdbc;
    @Autowired private com.example.ims.service.PermissionService seedPermissionService;

    @org.junit.jupiter.api.BeforeEach
    void seedRoleCells() {
        if (seedRoleRepository.findByRoleKey("ROLE_ADMIN").isEmpty()) {
            com.example.ims.ReferenceRoleSeed.apply(seedJdbc);
        }
        seedPermissionService.invalidateCache();
    }

    @BeforeEach
    void setUp() {
        userRepository.save(User.builder().username("sig_binding_user").name("서명자")
                .password(passwordEncoder.encode(PASSWORD)).role("ROLE_QUALITY").companyName("본사")
                .enabled(true).build());
    }

    private ElectronicSignatureResponse sign(String type, Long id) {
        flushAndClear();
        return service.createSignature(ElectronicSignatureRequest.builder()
                .documentType(type).targetId(id).targetNumber("CLIENT-NO").targetTitle("클라이언트 제목")
                .signatureMeaning(SignatureMeaning.APPROVER).password(PASSWORD).build(),
                "sig_binding_user", "127.0.0.1", "JUnit");
    }

    private SignatureIntegrityStatus statusOf(Long signatureId) {
        flushAndClear();
        return service.getSignatureById(signatureId).getIntegrityStatus();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private ControlledDocument newDocument() {
        return documentRepository.save(ControlledDocument.builder().docNo("SIG-BIND-001").title("서명 결속 시험")
                .docType(ControlledDocType.SOP).content("원본 본문").build());
    }

    @Test
    @DisplayName("통제문서: 서버 내용으로 결속되고 본문 변경은 CONTENT_CHANGED, 상태 변경만이면 VALID")
    void controlledDocument() {
        Long documentId = newDocument().getId();

        ElectronicSignatureResponse signed = sign("CONTROLLED_DOCUMENT", documentId);
        assertThat(signed.getTargetNumber()).isEqualTo("SIG-BIND-001");
        assertThat(signed.getTargetTitle()).isEqualTo("서명 결속 시험");
        assertThat(statusOf(signed.getId())).isEqualTo(SignatureIntegrityStatus.VALID);

        ControlledDocument document = documentRepository.findById(documentId).orElseThrow();
        document.setStatus(ControlledDocStatus.EFFECTIVE);
        assertThat(statusOf(signed.getId())).isEqualTo(SignatureIntegrityStatus.VALID);

        documentRepository.findById(documentId).orElseThrow().setContent("바뀐 본문");
        assertThat(statusOf(signed.getId())).isEqualTo(SignatureIntegrityStatus.CONTENT_CHANGED);
        ElectronicSignatureResponse changed = service.verifySignature(signed.getId());
        assertThat(changed.getIsIntegrityValid()).isFalse();
        assertThat(changed.getRequiresResign()).isTrue();
    }

    @Test
    @DisplayName("NCR·CAPA: 내용 변경 탐지")
    void ncrAndCapa() {
        Long ncrId = ncrRepository.save(NonConformanceReport.builder().ncrNumber("NCR-SIG-001").title("부적합")
                .itemCode("ITEM").productName("제품").occurredDate(LocalDate.now()).defectDescription("원본").build()).getId();
        Long capaId = capaRepository.save(CapaRecord.builder().capaNumber("CAPA-SIG-001").title("시정조치")
                .sourceType(CapaSourceType.values()[0]).category(CapaCategory.values()[0])
                .riskLevel(CapaRiskLevel.values()[0]).status(CapaStatus.INITIATED).problemDescription("원본")
                .assignedTo("담당").targetCompletionDate(LocalDate.now()).createdBy("a").updatedBy("a").build()).getId();

        Long ncrSignature = sign("NCR", ncrId).getId();
        Long capaSignature = sign("CAPA", capaId).getId();
        assertThat(statusOf(ncrSignature)).isEqualTo(SignatureIntegrityStatus.VALID);
        assertThat(statusOf(capaSignature)).isEqualTo(SignatureIntegrityStatus.VALID);

        ncrRepository.findById(ncrId).orElseThrow().setDefectDescription("변경");
        capaRepository.findById(capaId).orElseThrow().setRootCauseAnalysis("추가");
        assertThat(statusOf(ncrSignature)).isEqualTo(SignatureIntegrityStatus.CONTENT_CHANGED);
        assertThat(statusOf(capaSignature)).isEqualTo(SignatureIntegrityStatus.CONTENT_CHANGED);
    }

    @Test
    @DisplayName("이전 방식 서명은 LEGACY(변조 아님), 해시 훼손은 TAMPERED")
    void legacyAndTampered() {
        Long id = sign("CONTROLLED_DOCUMENT", newDocument().getId()).getId();

        signatureRepository.findById(id).orElseThrow().setSignatureHash("0".repeat(64));
        assertThat(statusOf(id)).isEqualTo(SignatureIntegrityStatus.TAMPERED);

        // 방식 값만 지운 새 서명은 이전 서명으로 가장할 수 없다.
        signatureRepository.findById(id).orElseThrow().setContentHashScheme(null);
        assertThat(statusOf(id)).isEqualTo(SignatureIntegrityStatus.TAMPERED);

        ElectronicSignature legacy = signatureRepository.findById(id).orElseThrow();
        legacy.setContentHash(null);
        legacy.setManifestJson("{}");
        assertThat(statusOf(id)).isEqualTo(SignatureIntegrityStatus.LEGACY);
        assertThat(service.getSignatureById(id).getIsIntegrityValid()).isNull();
    }

    @Test
    @DisplayName("서명자 정보를 바꾸면 TAMPERED")
    void signerFieldsAreBound() {
        Long id = sign("CONTROLLED_DOCUMENT", newDocument().getId()).getId();
        assertThat(statusOf(id)).isEqualTo(SignatureIntegrityStatus.VALID);
        signatureRepository.findById(id).orElseThrow().setSignerFullName("다른 사람");
        assertThat(statusOf(id)).isEqualTo(SignatureIntegrityStatus.TAMPERED);
    }

    @Test
    @DisplayName("제조사 계정은 전자서명을 만들 수 없다")
    void manufacturerCannotSign() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/official-records/signatures")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("maker").roles("MANUFACTURER"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json")
                        .content("{\"documentType\":\"NCR\",\"targetId\":1,\"signatureMeaning\":\"APPROVER\",\"password\":\"x\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    @DisplayName("없는 대상과 지원하지 않는 유형은 서명 거부")
    void rejectsUnknownTarget() {
        assertThatThrownBy(() -> sign("CONTROLLED_DOCUMENT", 999_999L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> sign("UNKNOWN", 1L))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test
    @DisplayName("관리자는 비밀번호 확인 전에 서명이 거부된다")
    void adminCannotSign() throws Exception {
        userRepository.save(User.builder().username("sig_admin").name("관리자").password("x")
                .role("ROLE_ADMIN").companyName("본사").enabled(true).build());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/official-records/signatures")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("sig_admin").roles("ADMIN"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .header("Origin", "https://qms-test.kro.kr")
                        .contentType("application/json")
                        .content("{\"documentType\":\"NCR\",\"targetId\":1,\"signatureMeaning\":\"APPROVER\",\"password\":\"x\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }
}
