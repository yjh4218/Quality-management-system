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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 클레임 품질 상태·제조사 상태 판정 규칙 고정. */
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
    @DisplayName("등록: 제조사 상태는 판정하지 않고 '1. 접수'로 저장된다")
    void createKeepsDefaultMfrStatus() {
        Claim saved = create(c -> c.setMfrPreventativeAction("제조사 대책"));

        assertThat(saved.getMfrStatus()).isEqualTo("1. 접수");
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
    @DisplayName("수정: 저장된 값과 다른 상태를 보내면 직접 고른 값이 저장되고, 항목이 다시 바뀔 때까지 유지된다")
    void requestedStatusOverridesRules() {
        Claim claim = create(c -> { });

        claim = update(claim, c -> {
            c.setQualityStatus("4. 클레임 종결");
            c.setMfrStatus("3. 대책수립");
        });
        assertThat(claim.getQualityStatus()).isEqualTo("4. 클레임 종결");
        assertThat(claim.getTerminationDate()).isNull();
        assertThat(claim.getMfrStatus()).isEqualTo("3. 대책수립");

        // 화면처럼 저장된 상태를 그대로 함께 보내고 판정과 무관한 항목만 바꾼다
        claim = update(claim, c -> {
            c.setQualityStatus("4. 클레임 종결");
            c.setMfrStatus("3. 대책수립");
            c.setQualityRemarks("비고");
        });
        assertThat(claim.getQualityStatus()).isEqualTo("4. 클레임 종결");
        assertThat(claim.getMfrStatus()).isEqualTo("3. 대책수립");

        // 상태를 그대로 보내도 항목이 바뀌면 자동 판정
        claim = update(claim, c -> {
            c.setQualityStatus("4. 클레임 종결");
            c.setRootCauseAnalysis("원인");
        });
        assertThat(claim.getQualityStatus()).isEqualTo("2. 원인분석/개선방안");

        // 항목과 상태를 함께 바꾸면 직접 고른 값
        claim = update(claim, c -> {
            c.setQualityStatus("1. 클레임 접수");
            c.setPreventativeAction("대책");
        });
        assertThat(claim.getQualityStatus()).isEqualTo("1. 클레임 접수");
    }

    @Test
    @DisplayName("수정: 목록에 없는 상태는 거부한다")
    void unknownStatusIsRejected() {
        Claim claim = create(c -> { });

        assertThatThrownBy(() -> update(claim, c -> c.setMfrStatus("임의 상태")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("수정: 종결 취소는 사유가 있어야 하고, 취소하면 다시 판정하며 이력에 남는다")
    void terminationCancel() {
        Claim claim = create(c -> {
            c.setPreventativeAction("대책");
            c.setTerminationDate(DAY);
        });
        Claim target = claim;

        assertThatThrownBy(() -> update(target, c -> c.setCancelTermination(true)))
                .isInstanceOf(IllegalArgumentException.class);

        claim = update(claim, c -> {
            c.setQualityStatus(target.getQualityStatus());
            c.setCancelTermination(true);
            c.setTerminationCancelReason("재조사");
        });
        assertThat(claim.getTerminationDate()).isNull();
        assertThat(claim.getQualityStatus()).isEqualTo("3. 재발방지 수립/적용");
        assertThat(claimService.getClaimHistory(claim.getId()))
                .extracting(h -> h.getFieldName() + "=" + h.getNewValue())
                .contains("TerminationCancelReason=재조사", "QualityStatus=3. 재발방지 수립/적용");
    }

    @Test
    @DisplayName("수정: 제조사 계정은 제조사 종결만 취소할 수 있다")
    void manufacturerCannotCancelQualityTermination() {
        User maker = users.save(User.builder().username("pin_claim_maker").name("pin_claim_maker").password("x")
                .role("ROLE_MANUFACTURER").companyName("핀제조사").enabled(true).build());
        Claim claim = create(c -> {
            c.setTerminationDate(DAY);
            c.setSharedWithManufacturer(true);
        });
        claim = update(claim, c -> {
            c.setSharedWithManufacturer(true);
            c.setMfrTerminationDate(DAY);
        });

        Claim change = new Claim();
        change.setVersion(claim.getVersion());
        change.setCancelTermination(true);
        change.setTerminationCancelReason("사유");
        change.setCancelMfrTermination(true);
        change.setMfrTerminationCancelReason("사유");
        Claim updated = claimService.updateClaim(claim.getId(), change, maker);

        assertThat(updated.getTerminationDate()).isEqualTo(DAY);
        assertThat(updated.getMfrTerminationDate()).isNull();
        assertThat(updated.getMfrStatus()).isEqualTo("1. 접수");
    }

    @Test
    @DisplayName("수정: 화면에서 비운 날짜는 지워지고 이력에 남으며 상태가 이전 단계로 돌아간다")
    void clearedDatesAreRemoved() {
        Claim claim = create(c -> {
            c.setQualityReceivedReturnedProduct("수령");
            c.setQualityReceivedDate(DAY);
            c.setExpectedRetrievalDate(DAY);
            c.setRecallDate(DAY);
            c.setMfrRecallDate(DAY);
        });
        assertThat(claim.getQualityStatus()).isEqualTo("1. 클레임 접수");

        claim = update(claim, c -> c.setClearedDates(java.util.List.of(
                "qualityReceivedDate", "expectedRetrievalDate", "recallDate", "mfrRecallDate", "receiptDate")));

        assertThat(claim.getQualityReceivedDate()).isNull();
        assertThat(claim.getExpectedRetrievalDate()).isNull();
        assertThat(claim.getRecallDate()).isNull();
        assertThat(claim.getMfrRecallDate()).isNull();
        assertThat(claim.getReceiptDate()).isEqualTo(DAY);
        assertThat(claim.getQualityStatus()).isEqualTo("0. 접수");
        assertThat(claimService.getClaimHistory(claim.getId()))
                .extracting(h -> h.getFieldName() + "=" + h.getNewValue())
                .contains("QualityReceivedDate=", "ExpectedRetrievalDate=", "RecallDate=",
                        "MfrRecallDate=", "QualityStatus=0. 접수");
    }

    @Test
    @DisplayName("수정: 날짜 항목이 없는 요청은 저장된 날짜를 남긴다")
    void absentDatesAreKept() {
        Claim claim = create(c -> {
            c.setQualityReceivedReturnedProduct("수령");
            c.setQualityReceivedDate(DAY);
            c.setMfrRecallDate(DAY);
        });

        claim = update(claim, c -> c.setQualityRemarks("비고"));

        assertThat(claim.getQualityReceivedDate()).isEqualTo(DAY);
        assertThat(claim.getMfrRecallDate()).isEqualTo(DAY);
        assertThat(claim.getQualityStatus()).isEqualTo("1. 클레임 접수");
    }

    @Test
    @DisplayName("수정: 제조사 계정은 제조사 날짜만 지울 수 있다")
    void manufacturerClearsOnlyOwnDates() {
        User maker = users.save(User.builder().username("pin_claim_maker2").name("pin_claim_maker2").password("x")
                .role("ROLE_MANUFACTURER").companyName("핀제조사").enabled(true).build());
        Claim claim = create(c -> {
            c.setSharedWithManufacturer(true);
            c.setQualityReceivedDate(DAY);
            c.setRecallDate(DAY);
            c.setMfrRecallDate(DAY);
        });

        Claim change = new Claim();
        change.setVersion(claim.getVersion());
        change.setClearedDates(java.util.List.of("qualityReceivedDate", "recallDate", "mfrRecallDate"));
        Claim updated = claimService.updateClaim(claim.getId(), change, maker);

        assertThat(updated.getMfrRecallDate()).isNull();
        assertThat(updated.getQualityReceivedDate()).isEqualTo(DAY);
        assertThat(updated.getRecallDate()).isEqualTo(DAY);
    }

    @Test
    @DisplayName("수정: 종결일은 비운 날짜 목록으로 지워지지 않는다")
    void terminationDatesNeedCancel() {
        Claim claim = create(c -> c.setTerminationDate(DAY));
        claim = update(claim, c -> c.setMfrTerminationDate(DAY));

        claim = update(claim, c -> c.setClearedDates(java.util.List.of("terminationDate", "mfrTerminationDate")));

        assertThat(claim.getTerminationDate()).isEqualTo(DAY);
        assertThat(claim.getMfrTerminationDate()).isEqualTo(DAY);
    }

    @Test
    @DisplayName("수정: 상태를 생략한 요청(엔티티 기본값)은 상태를 바꾸지 않는다")
    void untouchedDefaultsAreStoredAsStatus() {
        Claim claim = create(c -> c.setRootCauseAnalysis("원인"));
        Claim change = new Claim();
        change.setVersion(claim.getVersion());

        Claim updated = claimService.updateClaim(claim.getId(), change, actor);

        assertThat(updated.getQualityStatus()).isEqualTo("2. 원인분석/개선방안");
        assertThat(updated.getMfrStatus()).isEqualTo("1. 접수");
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
