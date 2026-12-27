package com.example.ims.service;

import com.example.ims.entity.CapaCategory;
import com.example.ims.entity.CapaRecord;
import com.example.ims.entity.CapaRiskLevel;
import com.example.ims.entity.CapaSourceType;
import com.example.ims.entity.CapaStatus;
import com.example.ims.entity.Claim;
import com.example.ims.entity.NonConformanceReport;
import com.example.ims.repository.CapaRecordRepository;
import com.example.ims.repository.ChangeRequestRepository;
import com.example.ims.repository.ComplaintSafetyEvaluationRepository;
import com.example.ims.repository.NonConformanceReportRepository;
import com.example.ims.repository.ProductRecallRepository;
import com.example.ims.repository.QualityAgreementRepository;
import com.example.ims.repository.RiskAssessmentRepository;
import com.example.ims.repository.SupplierQualificationRepository;
import com.example.ims.repository.TrainingRecordRepository;
import com.example.ims.repository.VigilanceReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 문서 번호 생성 규칙 고정. 날짜는 실제 시각 대신 고정한 날짜를 쓴다.
 * 생성 함수만 부르려고 서비스는 저장소 하나만 채운 객체로 만든다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class DocumentNumberPinTest {

    private static final LocalDate MARCH = LocalDate.of(2031, 3, 15);
    private static final LocalDate APRIL = LocalDate.of(2031, 4, 1);
    private static final LocalDate NEXT_JANUARY = LocalDate.of(2032, 1, 1);

    @Autowired private CapaRecordRepository capaRecords;
    @Autowired private NonConformanceReportRepository ncrReports;
    @Autowired private ClaimService claimService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        // H2 검사 DB에는 채번 시퀀스가 없다. DDL 은 트랜잭션을 확정하므로 자료를 넣기 전에 만든다.
        jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS claim_number_seq");
    }

    /** 지정한 날짜를 오늘로 두고 번호 생성 함수를 부른다. */
    private static String generate(LocalDate today, Class<?> serviceType, String field, Object repository, String method) {
        Object service = mock(serviceType, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service, field, repository);
        return on(today, () -> ReflectionTestUtils.invokeMethod(service, method));
    }

    private static String on(LocalDate today, Supplier<String> call) {
        YearMonth month = YearMonth.from(today);
        try (MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS);
             MockedStatic<YearMonth> months = mockStatic(YearMonth.class, CALLS_REAL_METHODS)) {
            dates.when(LocalDate::now).thenReturn(today);
            months.when(YearMonth::now).thenReturn(month);
            return call.get();
        }
    }

    private String capa(LocalDate today) {
        return generate(today, CapaService.class, "capaRepository", capaRecords, "generateCapaNumber");
    }

    private String ncr(LocalDate today) {
        return generate(today, NonConformanceService.class, "ncrRepository", ncrReports, "generateNcrNumber");
    }

    private void storeCapa(String number) {
        capaRecords.saveAndFlush(CapaRecord.builder().capaNumber(number).title("번호 시험")
                .sourceType(CapaSourceType.values()[0]).category(CapaCategory.values()[0])
                .riskLevel(CapaRiskLevel.values()[0]).status(CapaStatus.values()[0])
                .problemDescription("번호 시험").assignedTo("담당").createdBy("작성").updatedBy("작성")
                .targetCompletionDate(MARCH).build());
    }

    private void storeNcr(String number) {
        ncrReports.saveAndFlush(NonConformanceReport.builder().ncrNumber(number).title("번호 시험")
                .itemCode("PIN").productName("번호 시험").supplierName("공급사").occurredDate(MARCH)
                .defectType("기타").defectDescription("번호 시험").createdBy("작성").updatedBy("작성").build());
    }

    @Test
    @DisplayName("CAPA·NCR: 월별 첫 번호는 001, 다음 번호는 마지막 번호 + 1, 달과 해가 바뀌면 001부터")
    void monthlyNumbers() {
        assertThat(capa(MARCH)).isEqualTo("CAPA-203103-001");
        assertThat(ncr(MARCH)).isEqualTo("NCR-203103-001");

        storeCapa("CAPA-203103-007");
        storeNcr("NCR-203103-007");
        assertThat(capa(MARCH)).isEqualTo("CAPA-203103-008");
        assertThat(ncr(MARCH)).isEqualTo("NCR-203103-008");

        assertThat(capa(APRIL)).isEqualTo("CAPA-203104-001");
        assertThat(ncr(NEXT_JANUARY)).isEqualTo("NCR-203201-001");
    }

    @Test
    @DisplayName("CAPA·NCR: 999 다음은 1000, 1001 로 이어진다")
    void continuesAfterThousand() {
        storeCapa("CAPA-203103-999");
        storeNcr("NCR-203103-999");
        assertThat(capa(MARCH)).isEqualTo("CAPA-203103-1000");
        assertThat(ncr(MARCH)).isEqualTo("NCR-203103-1000");

        storeCapa("CAPA-203103-1000");
        storeNcr("NCR-203103-1000");
        assertThat(capa(MARCH)).isEqualTo("CAPA-203103-1001");
        assertThat(ncr(MARCH)).isEqualTo("NCR-203103-1001");
    }

    @Test
    @DisplayName("삭제 처리한 자료의 번호도 다시 쓰지 않는다")
    void deletedNumbersAreNotReused() {
        storeNcr("NCR-203103-005");
        jdbcTemplate.update("UPDATE ncr_reports SET is_deleted = true WHERE ncr_number = 'NCR-203103-005'");

        assertThat(ncr(MARCH)).isEqualTo("NCR-203103-006");
    }

    @Test
    @DisplayName("CAPA·NCR: 읽지 못하는 번호는 건너뛰고 가장 큰 번호 다음을 쓴다")
    void unreadableNumbersAreSkipped() {
        storeCapa("CAPA-203103-001");
        storeNcr("NCR-203103-001");
        storeCapa("CAPA-203103-A01");
        storeNcr("NCR-203103-A01");

        assertThat(capa(MARCH)).isEqualTo("CAPA-203103-002");
        assertThat(ncr(MARCH)).isEqualTo("NCR-203103-002");
    }

    @Test
    @DisplayName("위해 보고·회수: 월별로 이어지고, 읽지 못하는 번호는 건너뛴다")
    void vigilanceAndRecall() {
        VigilanceReportRepository reports = mock(VigilanceReportRepository.class);
        ProductRecallRepository recalls = mock(ProductRecallRepository.class);

        assertThat(generate(MARCH, VigilanceRecallService.class, "vigilanceRepository", reports,
                "generateVigilanceNumber")).isEqualTo("VIG-203103-001");
        assertThat(generate(APRIL, VigilanceRecallService.class, "recallRepository", recalls,
                "generateRecallNumber")).isEqualTo("RCL-203104-001");

        when(reports.findUsedReportNumbers("VIG-203103-"))
                .thenReturn(List.of("VIG-203103-A01", "VIG-203103-004"));
        assertThat(generate(MARCH, VigilanceRecallService.class, "vigilanceRepository", reports,
                "generateVigilanceNumber")).isEqualTo("VIG-203103-005");
    }

    @Test
    @DisplayName("변경요청·교육·위험평가: 뒷번호는 달이 바뀌어도 이어지고, 가장 큰 순번의 다음이다")
    void sequencesContinueAcrossMonths() {
        ChangeRequestRepository changes = mock(ChangeRequestRepository.class);
        when(changes.findUsedChangeNumbers("CR-")).thenReturn(List.of("CR-203103-005", "CR-203101-002"));
        assertThat(generate(APRIL, ChangeControlService.class, "changeRequestRepository", changes,
                "generateNextChangeNumber")).isEqualTo("CR-203104-006");

        TrainingRecordRepository trainings = mock(TrainingRecordRepository.class);
        when(trainings.findUsedRecordNos("TRR-")).thenReturn(List.of("TRR-203103-004"));
        assertThat(generate(NEXT_JANUARY, TrainingService.class, "recordRepository", trainings, "generateRecordNo"))
                .isEqualTo("TRR-203201-005");

        RiskAssessmentRepository risks = mock(RiskAssessmentRepository.class);
        when(risks.findUsedAssessmentNos("RSK-")).thenReturn(List.of("RSK-203103-004"));
        assertThat(generate(NEXT_JANUARY, RiskAssessmentService.class, "assessmentRepository", risks,
                "generateAssessmentNo")).isEqualTo("RSK-203201-005");
    }

    @Test
    @DisplayName("안전성 평가: 그 달의 가장 큰 번호 다음을 쓴다")
    void safetyEvaluationUsesNextAfterMaximum() {
        ComplaintSafetyEvaluationRepository evaluations = mock(ComplaintSafetyEvaluationRepository.class);
        when(evaluations.findUsedEvaluationNumbers("SAFE-203103-"))
                .thenReturn(List.of("SAFE-203103-001", "SAFE-203103-003"));

        assertThat(generate(MARCH, ComplaintSafetyService.class, "evaluationRepository", evaluations,
                "generateEvaluationNumber")).isEqualTo("SAFE-203103-004");
    }

    @Test
    @DisplayName("공급업체·품질협약: 이번 달 번호 가운데 가장 큰 순번의 다음이다")
    void supplierNumbersUseCurrentMonth() {
        SupplierQualificationRepository suppliers = mock(SupplierQualificationRepository.class);
        QualityAgreementRepository agreements = mock(QualityAgreementRepository.class);
        when(suppliers.findUsedSupplierCodes("SUP-203103-")).thenReturn(List.of("SUP-203103-004"));
        when(agreements.findUsedAgreementNumbers("QAA-203103-")).thenReturn(List.of("QAA-203103-004"));

        assertThat(generate(MARCH, SupplierManagementService.class, "qualificationRepository", suppliers,
                "generateNextSupplierCode")).isEqualTo("SUP-203103-005");
        assertThat(generate(MARCH, SupplierManagementService.class, "agreementRepository", agreements,
                "generateNextAgreementNumber")).isEqualTo("QAA-203103-005");
        assertThat(generate(APRIL, SupplierManagementService.class, "qualificationRepository", suppliers,
                "generateNextSupplierCode")).isEqualTo("SUP-203104-001");
    }

    @Test
    @DisplayName("클레임: 접수일 날짜에 시퀀스 번호를 붙이고, 달이 바뀌어도 시퀀스는 이어진다")
    void claimNumbersUseReceiptDate() {
        String march = claimNumber(MARCH);
        String april = claimNumber(APRIL);

        assertThat(march).matches("CLM-20310315-\\d{3,}");
        assertThat(april).matches("CLM-20310401-\\d{3,}");
        assertThat(sequenceOf(april)).isEqualTo(sequenceOf(march) + 1);
    }

    private String claimNumber(LocalDate receiptDate) {
        Claim claim = new Claim();
        claim.setProductName("번호 시험");
        claim.setItemCode("PIN-NUM");
        claim.setManufacturer("제조사");
        claim.setLotNumber("LOT");
        claim.setCountry("KR");
        claim.setClaimContent("번호 시험");
        claim.setPrimaryCategory("품질");
        claim.setReceiptDate(receiptDate);
        return claimService.saveClaim(claim).getClaimNumber();
    }

    private static long sequenceOf(String number) {
        return Long.parseLong(number.substring(number.lastIndexOf('-') + 1));
    }
}
