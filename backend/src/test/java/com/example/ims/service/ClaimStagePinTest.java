package com.example.ims.service;

import com.example.ims.entity.Claim;
import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** 클레임 품질 상태·제조사 상태 판정의 현재 동작 고정. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
class ClaimStagePinTest {

    private static final LocalDate DAY = LocalDate.of(2026, 3, 2);

    @Autowired private ClaimService claimService;
    @Autowired private UserRepository users;
    @Autowired private EntityManager entityManager;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private User actor;

    @BeforeEach
    void setUp() {
        // H2 검사 DB에는 채번 시퀀스가 없다. DDL 은 트랜잭션을 확정하므로 자료를 넣기 전에 만든다.
        jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS claim_number_seq");
        actor = users.save(User.builder().username("pin_claim_admin").name("pin_claim_admin").password("x")
                .role("ROLE_ADMIN").companyName("더파운더즈").enabled(true).build());
    }

    private Claim create(Consumer<Claim> fill) {
        Claim claim = new Claim();
        claim.setProductName("핀 클레임 품목");
        claim.setReceiptDate(DAY);
        claim.setItemCode("PIN-CLM");
        claim.setManufacturer("핀제조사");
        claim.setLotNumber("PIN-LOT");
        claim.setCountry("KR");
        claim.setClaimContent("핀 클레임 내용");
        claim.setPrimaryCategory("품질");
        fill.accept(claim);
        Claim saved = claimService.saveClaim(claim);
        entityManager.flush();
        return saved;
    }

    /** 상태를 보내지 않고 바꿀 항목만 담은 수정 요청. 저장된 값을 덮는 기본값은 비운다. */
    private Claim update(Claim saved, Consumer<Claim> fill) {
        Claim change = new Claim();
        change.setVersion(saved.getVersion());
        change.setQualityStatus(null);
        change.setMfrStatus(null);
        change.setQualityReceivedReturnedProduct(null);
        change.setMfrRecallStatus(null);
        fill.accept(change);
        Claim updated = claimService.updateClaim(saved.getId(), change, actor);
        entityManager.flush();
        return updated;
    }

    private String qualityOf(Consumer<Claim> fill) {
        return create(fill).getQualityStatus();
    }

    @Test
    @DisplayName("등록: 입력한 항목에 따라 품질 상태 5단계가 정해진다")
    void qualityStatusByFilledFields() {
        assertThat(qualityOf(c -> { })).isEqualTo("0. 접수");
        assertThat(qualityOf(c -> {
            c.setQualityReceivedReturnedProduct("수령");
            c.setQualityReceivedDate(DAY);
        })).isEqualTo("1. 클레임 접수");
        assertThat(qualityOf(c -> c.setRootCauseAnalysis("원인"))).isEqualTo("2. 원인분석/개선방안");
        assertThat(qualityOf(c -> c.setPreventativeAction("대책"))).isEqualTo("3. 재발방지 수립/적용");
        assertThat(qualityOf(c -> c.setTerminationDate(DAY))).isEqualTo("4. 클레임 종결");
    }

    @Test
    @DisplayName("등록: 회수품은 '수령'과 수령일이 모두 있어야 1단계다")
    void receiptStageNeedsBothFlagAndDate() {
        assertThat(qualityOf(c -> c.setQualityReceivedReturnedProduct("수령"))).isEqualTo("0. 접수");
        assertThat(qualityOf(c -> c.setQualityReceivedDate(DAY))).isEqualTo("0. 접수");
    }

    @Test
    @DisplayName("여러 조건이 겹치면 종결일, 재발방지 대책, 원인분석, 회수품 수령 순으로 앞선다")
    void laterStageWins() {
        Consumer<Claim> received = c -> {
            c.setQualityReceivedReturnedProduct("수령");
            c.setQualityReceivedDate(DAY);
        };
        assertThat(qualityOf(received.andThen(c -> c.setRootCauseAnalysis("원인")))).isEqualTo("2. 원인분석/개선방안");
        assertThat(qualityOf(received.andThen(c -> {
            c.setRootCauseAnalysis("원인");
            c.setPreventativeAction("대책");
        }))).isEqualTo("3. 재발방지 수립/적용");
        assertThat(qualityOf(c -> {
            c.setPreventativeAction("대책");
            c.setTerminationDate(DAY);
        })).isEqualTo("4. 클레임 종결");
    }

    @Test
    @DisplayName("등록: 제조사 상태는 판정하지 않고 엔티티 기본값이 저장된다")
    void createKeepsDefaultMfrStatus() {
        Claim saved = create(c -> c.setMfrPreventativeAction("제조사 대책"));

        assertThat(saved.getMfrStatus()).isEqualTo("0단계 (접수 대기)");
    }

    @Test
    @DisplayName("수정: 내용을 빈 문자열로 지우면 이전 단계로 돌아가고, 종결일은 null 로 지워지지 않는다")
    void clearingValuesGoesBack() {
        Claim claim = create(c -> {
            c.setRootCauseAnalysis("원인");
            c.setPreventativeAction("대책");
        });

        claim = update(claim, c -> c.setPreventativeAction(""));
        assertThat(claim.getQualityStatus()).isEqualTo("2. 원인분석/개선방안");

        claim = update(claim, c -> c.setRootCauseAnalysis(""));
        assertThat(claim.getQualityStatus()).isEqualTo("0. 접수");

        claim = update(claim, c -> c.setTerminationDate(DAY));
        assertThat(claim.getQualityStatus()).isEqualTo("4. 클레임 종결");

        claim = update(claim, c -> c.setTerminationDate(null));
        assertThat(claim.getTerminationDate()).isEqualTo(DAY);
        assertThat(claim.getQualityStatus()).isEqualTo("4. 클레임 종결");
    }

    @Test
    @DisplayName("수정: 상태 값을 보내면 판정 조건과 달라도 그대로 저장된다")
    void requestedStatusOverridesRules() {
        Claim claim = create(c -> { });

        claim = update(claim, c -> {
            c.setQualityStatus("4. 클레임 종결");
            c.setMfrStatus("3. 대책수립");
        });
        assertThat(claim.getQualityStatus()).isEqualTo("4. 클레임 종결");
        assertThat(claim.getTerminationDate()).isNull();
        assertThat(claim.getMfrStatus()).isEqualTo("3. 대책수립");

        claim = update(claim, c -> c.setRootCauseAnalysis("원인"));
        assertThat(claim.getQualityStatus()).isEqualTo("2. 원인분석/개선방안");
    }

    @Test
    @DisplayName("수정: 상태를 비우지 않은 새 객체를 넘기면 '0단계 (접수 대기)'가 저장된다")
    void untouchedDefaultsAreStoredAsStatus() {
        Claim claim = create(c -> c.setRootCauseAnalysis("원인"));
        Claim change = new Claim();
        change.setVersion(claim.getVersion());

        Claim updated = claimService.updateClaim(claim.getId(), change, actor);

        assertThat(updated.getQualityStatus()).isEqualTo("0단계 (접수 대기)");
        assertThat(updated.getMfrStatus()).isEqualTo("0단계 (접수 대기)");
    }

    @Test
    @DisplayName("수정: 제조사 상태는 종결일, 대책, 원인분석 순으로 정해지고 지우면 돌아간다")
    void mfrStatusByFilledFields() {
        Claim claim = create(c -> { });

        claim = update(claim, c -> {
            c.setMfrRecallStatus("회수");
            c.setMfrRecallDate(DAY);
        });
        assertThat(claim.getMfrStatus()).isEqualTo("1. 접수");

        claim = update(claim, c -> c.setMfrRootCauseAnalysis("제조사 원인"));
        assertThat(claim.getMfrStatus()).isEqualTo("2. 원인분석");

        claim = update(claim, c -> c.setMfrPreventativeAction("제조사 대책"));
        assertThat(claim.getMfrStatus()).isEqualTo("3. 대책수립");

        claim = update(claim, c -> c.setMfrPreventativeAction(""));
        assertThat(claim.getMfrStatus()).isEqualTo("2. 원인분석");

        claim = update(claim, c -> c.setMfrTerminationDate(DAY));
        assertThat(claim.getMfrStatus()).isEqualTo("4. 클레임 종결");
        assertThat(claim.getQualityStatus()).isEqualTo("0. 접수");
    }
}
