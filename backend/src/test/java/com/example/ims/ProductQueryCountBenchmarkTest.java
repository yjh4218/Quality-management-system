package com.example.ims;

import com.example.ims.dto.ProductSummaryRecord;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.service.ManufacturerService;
import com.example.ims.service.MasterDataService;
import com.example.ims.service.ProductService;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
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
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    private Statistics stats;
    private Long sampleProductId;
    private String sampleItemCode;

    @BeforeEach
    void setUp() {
        if (userRepository.findByUsername("admin").isEmpty()) {
            User admin = User.builder()
                    .username("admin")
                    .password(passwordEncoder.encode("admin1234!"))
                    .name("관리자")
                    .role("ROLE_ADMIN,ROLE_QUALITY_TEAM,ROLE_RESPONSIBLE_SALES")
                    .department("품질관리팀")
                    .enabled(true)
                    .build();
            userRepository.save(admin);
        }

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
    @DisplayName("[Baseline] 품목 목록 조회 (50건 페이징) SQL 쿼리 수 계측")
    void measureProductListQueryCount() {
        stats.clear();
        Page<ProductSummaryRecord> page = productService.getProductsPaginated("admin", 0, 50);
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 품목 목록 조회 쿼리 수: " + queries);
        System.out.println("   가져온 항목 수: " + page.getNumberOfElements() + " / 총 건수: " + page.getTotalElements());
        System.out.println("=================================================");

        assertThat(page).isNotNull();
        assertThat(queries).isLessThanOrEqualTo(3); // List query + Count query
    }

    @Test
    @DisplayName("[Baseline] 품목 단건 상세 조회 (첫 조회 vs 캐시 재조회) SQL 쿼리 수 계측")
    @Transactional
    void measureProductDetailQueryCount() {
        if (sampleProductId == null)
            return;

        // 1. First fetch (uncached)
        stats.clear();
        Product productFirst = productService.getProductById(sampleProductId, "admin").orElse(null);
        long queriesFirst = stats.getPrepareStatementCount();

        // 2. Second fetch (cached in Caffeine)
        stats.clear();
        Product productSecond = productService.getProductById(sampleProductId, "admin").orElse(null);
        long queriesSecond = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 품목 단건 상세 1회차(Uncached) 쿼리 수: " + queriesFirst);
        System.out.println("📊 [SQL COUNT] 품목 단건 상세 2회차(Cached) 쿼리 수: " + queriesSecond);
        System.out.println("=================================================");

        assertThat(productFirst).isNotNull();
        assertThat(productSecond).isNotNull();
        assertThat(queriesSecond).isEqualTo(0L); // Caffeine Cache must return with 0 queries
    }

    @Test
    @DisplayName("[Baseline] 기준정보(제조사, 포장자재) 캐싱에 의한 2회차 SQL 0건 검증")
    void measureMasterDataCachingQueryCount() {
        // 1. First fetch
        manufacturerService.getAll("admin");
        masterDataService.getAllMaterials("admin");

        // 2. Second fetch (Cached)
        stats.clear();
        manufacturerService.getAll("admin");
        masterDataService.getAllMaterials("admin");
        long cachedQueries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 기준정보 마스터 2회차(Cached) 쿼리 수: " + cachedQueries);
        System.out.println("=================================================");

        assertThat(cachedQueries).isEqualTo(0L);
    }

    @Test
    @DisplayName("[Optimization] 상위 품목 순환 참조 검사 경량 프로젝션 단일 쿼리 검증")
    void measureCircularParentCheckQuery() {
        if (sampleItemCode == null) return;

        stats.clear();
        Optional<String> parentCode = productRepository.findParentItemCodeByItemCode(sampleItemCode);
        long queries = stats.getPrepareStatementCount();

        System.out.println("=================================================");
        System.out.println("📊 [SQL COUNT] 상위 품목 단일 컬럼 프로젝션 쿼리 수: " + queries);
        System.out.println("   조회된 상위 코드: " + parentCode.orElse("없음"));
        System.out.println("=================================================");

        assertThat(queries).isLessThanOrEqualTo(1L);
    }
}
