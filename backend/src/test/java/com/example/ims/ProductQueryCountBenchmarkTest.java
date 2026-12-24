package com.example.ims;

import com.example.ims.dto.ApprovalDocumentSummaryDto;
import com.example.ims.dto.DashboardStatsDTO;
import com.example.ims.dto.PackagingSpecFullDto;
import com.example.ims.dto.ProductSummaryRecord;
import com.example.ims.entity.Claim;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
public class ProductQueryCountBenchmarkTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ManufacturerService manufacturerService;

    @Autowired
    private MasterDataService masterDataService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private PackagingSpecService packagingSpecService;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private ApprovalService approvalService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    private Statistics stats;
    private Long sampleProductId;
    private String sampleItemCode;
    private User adminUser;

    @BeforeEach
    void setUp() {
        adminUser = userRepository.findByUsername("admin").orElseGet(() -> {
            User admin = User.builder()
                    .username("admin")
                    .password(passwordEncoder.encode("admin1234!"))
                    .name("관리자")
                    .role("ROLE_ADMIN,ROLE_QUALITY_TEAM,ROLE_RESPONSIBLE_SALES")
                    .department("품질관리팀")
                    .enabled(true)
                    .build();
            return userRepository.save(admin);
        });

        SessionFactory sessionFactory = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class);
        stats = sessionFactory.getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        // Find a representative product (e.g. master or first product)
        Product p = productRepository.findByItemCode("KOLMAR-MASTER-001")
                .orElseGet(() -> productRepository.findAll().stream().findFirst().orElse(null));
        if (p != null) {
            sampleProductId = p.getId();
            sampleItemCode = p.getItemCode();
        }
    }

    @Test
    @DisplayName("[1. 품목 목록] 50건 페이징 SQL 쿼리 수 계측 (목표: 3회 이내)")
    void measureProductListQueryCount() {
        stats.clear();
        Page<ProductSummaryRecord> page = productService.getProductsPaginated("admin", 0, 50);
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 1. 품목 목록 조회 쿼리 수: " + queries);
        System.out.println("   가져온 항목 수: " + page.getNumberOfElements() + " / 총 건수: " + page.getTotalElements());
        System.out.println("=================================================");

        assertThat(page).isNotNull();
        assertThat(queries).isLessThanOrEqualTo(3L);
    }

    @Test
    @DisplayName("[2. 품목 상세] 단건 상세 조회 1회차 vs 2회차(Caffeine) SQL 쿼리 수 계측 (목표: 2회차는 계정 확인 1회)")
    @Transactional
    void measureProductDetailQueryCount() {
        if (sampleProductId == null) return;

        // 1. First fetch (uncached)
        stats.clear();
        Product productFirst = productService.getProductById(sampleProductId, "admin").orElse(null);
        long queriesFirst = stats.getPrepareStatementCount();

        // 2. Second fetch (cached in Caffeine)
        stats.clear();
        Product productSecond = productService.getProductById(sampleProductId, "admin").orElse(null);
        long queriesSecond = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 2. 품목 상세 1회차(Uncached) 쿼리 수: " + queriesFirst);
        System.out.println("📊 [SQL COUNT] 2. 품목 상세 2회차(Cached) 쿼리 수: " + queriesSecond);
        System.out.println("=================================================");

        assertThat(productFirst).isNotNull();
        assertThat(productSecond).isNotNull();
        // 품목은 캐시에서 읽고, 요청자 계정 확인만 남는다.
        assertThat(queriesSecond).isLessThanOrEqualTo(1L);
    }

    @Test
    @DisplayName("[3. 기준정보] 제조사 및 부자재 마스터 2회차 SQL 0건 검증")
    void measureMasterDataCachingQueryCount() {
        manufacturerService.getAll("admin");
        masterDataService.getAllMaterials("admin");

        stats.clear();
        manufacturerService.getAll("admin");
        masterDataService.getAllMaterials("admin");
        long cachedQueries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 3. 기준정보 마스터 2회차(Cached) 쿼리 수: " + cachedQueries);
        System.out.println("=================================================");

        assertThat(cachedQueries).isEqualTo(0L);
    }

    @Test
    @DisplayName("[4. 순환참조] 상위 품목 순환 검사 경량 프로젝션 단일 쿼리 검증")
    void measureCircularParentCheckQuery() {
        if (sampleItemCode == null)
            return;

        stats.clear();
        Optional<String> parentCode = productRepository.findParentItemCodeByItemCode(sampleItemCode);
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 4. 상위 품목 단일 컬럼 프로젝션 쿼리 수: " + queries);
        System.out.println("   조회된 상위 코드: " + parentCode.orElse("없음"));
        System.out.println("=================================================");

        assertThat(queries).isLessThanOrEqualTo(1L);
    }

    @Test
    @DisplayName("[5. 대시보드] 통계 요약 조회 및 Caffeine 캐시 쿼리 수 계측 (목표: 2회차 0회)")
    void measureDashboardQueryCount() {
        // 1. Uncached fetch
        stats.clear();
        DashboardStatsDTO statsFirst = dashboardService.getDashboardStats(adminUser);
        long queriesFirst = stats.getPrepareStatementCount();

        // 2. Cached fetch
        stats.clear();
        DashboardStatsDTO statsSecond = dashboardService.getDashboardStats(adminUser);
        long queriesSecond = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 5. 대시보드 통계 1회차 쿼리 수: " + queriesFirst);
        System.out.println("📊 [SQL COUNT] 5. 대시보드 통계 2회차(Cached) 쿼리 수: " + queriesSecond);
        System.out.println("=================================================");

        assertThat(statsFirst).isNotNull();
        assertThat(statsSecond).isNotNull();
        assertThat(queriesSecond).isEqualTo(0L);
    }

    @Test
    @DisplayName("[6. 포장사양서] 단건 상세(Full Spec) 조회 SQL 쿼리 수 계측")
    @Transactional
    void measurePackagingSpecQueryCount() {
        if (sampleProductId == null) return;

        stats.clear();
        PackagingSpecFullDto specFull = packagingSpecService.getFullSpecByProductId(sampleProductId);
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 6. 포장사양서 상세 조회 쿼리 수: " + queries);
        System.out.println("=================================================");

        assertThat(specFull).isNotNull();
        assertThat(queries).isLessThanOrEqualTo(5L);
    }

    @Test
    @DisplayName("[7. 클레임 목록] 최근 1개월 클레임 목록 조회 SQL 쿼리 수 계측")
    void measureClaimListQueryCount() {
        stats.clear();
        List<Claim> claims = claimRepository.findTop50ByReceiptDateAfterOrderByReceiptDateDesc(LocalDate.now().minusMonths(1));
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 7. 클레임 목록 조회 쿼리 수: " + queries);
        System.out.println("   가져온 클레임 수: " + claims.size());
        System.out.println("=================================================");

        assertThat(claims).isNotNull();
        assertThat(queries).isLessThanOrEqualTo(1L);
    }

    @Test
    @DisplayName("[8. 결재 수신함] 결재함(PENDING) 20건 페이징 SQL 쿼리 수 계측")
    void measureApprovalInboxQueryCount() {
        stats.clear();
        Page<ApprovalDocumentSummaryDto> inbox = approvalService.getInbox("PENDING", "admin", PageRequest.of(0, 20));
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 8. 결재 수신함 조회 쿼리 수: " + queries);
        System.out.println("=================================================");

        assertThat(inbox).isNotNull();
        assertThat(queries).isLessThanOrEqualTo(3L);
    }
}
