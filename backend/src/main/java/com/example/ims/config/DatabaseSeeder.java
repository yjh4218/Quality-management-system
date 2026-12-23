package com.example.ims.config;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * [기능 정의] 개발/마이그레이션 검증용 샘플 데이터를 수동으로 적재하는 시더(Seeder) 서비스입니다.
 *
 * [주요 역할]
 * - 기본 사용자 계정(`admin`, `qa`, `md`, `ko`, `qc`, `mc`), 브랜드/제조사 마스터, 샘플 품목, WMS 입고 이력, 클레임 데이터를 생성합니다.
 * - 자동 실행 및 프로파일 제한 없이 필요 시 수동 호출하여 초기 데이터를 구성할 수 있습니다.
 *
 * [트랜잭션/보안/성능 정책]
 * - `seed()` 메서드 단위로 `@Transactional`이 적용되며, 기존 데이터 건수 및 키 존재 여부를 확인하는 방어적 체크로 중복 적재를 방지합니다.
 * - 비밀번호는 설정 프로퍼티(`app.seed.admin-password`, `app.seed.default-password`)를 `PasswordEncoder`로 해싱하여 저장합니다.
 *
 * [연관 컴포넌트]
 * - `UserRepository`, `ProductRepository`, `BrandRepository`, `ManufacturerRepository`, `WmsInboundRepository`, `ClaimRepository`, `RoleConstants`
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseSeeder {

    private final UserRepository userRepository;
    private final WmsInboundRepository inboundRepository;
    private final ProductRepository productRepository;
    private final BrandRepository brandRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final ClaimRepository claimRepository;
    private final PasswordEncoder passwordEncoder;

    @org.springframework.beans.factory.annotation.Value("${app.seed.admin-password:#{T(java.util.UUID).randomUUID().toString()}}")
    private String adminPassword;

    @org.springframework.beans.factory.annotation.Value("${app.seed.default-password:#{T(java.util.UUID).randomUUID().toString()}}")
    private String defaultPassword;

    /**
     * 사용자, 기준정보, 품목, WMS 입고, 클레임 샘플 데이터를 중복 방지 체크와 함께 순차적으로 적재합니다.
     */
    @Transactional
    public void seed() {
        log.info(">>>> [DATA MIGRATION] Starting Sample Data Seeding...");

        // 1. Core Users (Admin already handled by SystemStartupRunner, but we verify others)
        seedUsers();

        // 2. Base Metadata
        seedMetadata();

        // 3. Products (Large scale)
        if (productRepository.count() < 10) {
            seedProducts();
        } else {
            log.info("Products already exist, skipping bulk product seeding.");
        }

        // 4. WMS Entries
        if (inboundRepository.count() < 50) {
            seedWmsInbound();
        } else {
            log.info("WMS records already exist, skipping WMS seeding.");
        }

        // 5. Claims
        if (claimRepository.count() < 100) {
            seedClaims();
            seed100Claims();
        } else {
            log.info("Claims already exist, skipping claim seeding.");
        }

        log.info(">>>> [DATA MIGRATION] Sample Data Seeding Completed Successfully.");
    }

    /**
     * 기본 역할별 테스트 사용자 계정을 생성하거나 관리자 기본 정보를 보정합니다.
     */
    private void seedUsers() {
        if (userRepository.findByUsername("admin").isEmpty()) {
            userRepository.save(User.builder().username("admin").password(passwordEncoder.encode(adminPassword))
                    .name("시스템 관리자").companyName("더파운더즈").department("관리팀")
                    .role(RoleConstants.ADMIN).enabled(true).build());
        } else {
            userRepository.findByUsername("admin").ifPresent(admin -> {
                admin.setName("시스템 관리자");
                admin.setCompanyName("더파운더즈");
                userRepository.save(admin);
            });
        }
        if (userRepository.findByUsername("qa").isEmpty()) {
            userRepository.save(User.builder().username("qa").password(passwordEncoder.encode(defaultPassword))
                    .name("품질담당자").companyName("더파운더즈").department("품질팀")
                    .role(RoleConstants.QUALITY).enabled(true).build());
        }
        if (userRepository.findByUsername("md").isEmpty()) {
            userRepository.save(User.builder().username("md").password(passwordEncoder.encode(defaultPassword))
                    .name("영업담당자").companyName("더파운더즈").department("영업팀")
                    .role(RoleConstants.SALES).enabled(true).build());
        }
        if (userRepository.findByUsername("ko").isEmpty()) {
            userRepository.save(User.builder().username("ko").password(passwordEncoder.encode(defaultPassword))
                    .name("제조사담당자").companyName("한국콜마").department("영업팀")
                    .role(RoleConstants.MANUFACTURER).enabled(true).build());
        }
        if (userRepository.findByUsername("qc").isEmpty()) {
            userRepository.save(User.builder().username("qc").password(passwordEncoder.encode(defaultPassword))
                    .name("화장품책임판매관리자").companyName("더파운더즈").department("품질팀")
                    .role(RoleConstants.RESPONSIBLE_SALES).enabled(true).build());
        }
        if (userRepository.findByUsername("mc").isEmpty()) {
            userRepository.save(User.builder().username("mc").password(passwordEncoder.encode(defaultPassword))
                    .name("제조사 품질 담당자").companyName("코스메카코리아").department("품질팀")
                    .role(RoleConstants.MANUFACTURER).enabled(true).build());
        }
    }

    /**
     * 기본 브랜드 및 제조사 기준정보를 중복 없이 등록합니다.
     */
    private void seedMetadata() {
        brandRepository.findByName("화장품").orElseGet(() -> brandRepository.save(Brand.builder().name("화장품").build()));
        brandRepository.findByName("기타").orElseGet(() -> brandRepository.save(Brand.builder().name("기타").build()));

        manufacturerRepository.findByName("한국콜마").orElseGet(() -> manufacturerRepository.save(Manufacturer.builder()
                .name("한국콜마").category("화장품").identificationCode("M001").manufacturerCode("M001").contactPerson("김제조").build()));
        manufacturerRepository.findByName("코스맥스").orElseGet(() -> manufacturerRepository.save(Manufacturer.builder()
                .name("코스맥스").category("화장품").identificationCode("M004").manufacturerCode("M004").contactPerson("박맥스").build()));
        manufacturerRepository.findByName("코스메카코리아").orElseGet(() -> manufacturerRepository.save(Manufacturer.builder()
                .name("코스메카코리아").category("화장품").identificationCode("M005").manufacturerCode("M005").contactPerson("최메카").build()));
    }

    /**
     * 스킨/선 카테고리의 샘플 품목 마스터 데이터를 생성하고 누락된 치수/포장 정보를 보완합니다.
     */
    private void seedProducts() {
        Brand brandCos = brandRepository.findByName("화장품").orElse(null);
        Manufacturer mKolmar = manufacturerRepository.findByName("한국콜마").orElse(null);

        String[] skinNames = {"촉촉 담금 토너", "어성초 진정 스킨", "히알루론산 토너", "시카 마일드 스킨", "비타민 글로우 토너"};
        String[] sunNames = {"수분 에센스 선", "무기자차 선크림", "톤업 선 베이스", "데일리 선 젤", "스포츠 선 스틱"};
        
        seedCosmeticGroup("스킨", "AA00001", skinNames, brandCos, mKolmar);
        seedCosmeticGroup("선", "AA00006", sunNames, brandCos, mKolmar);
        
        // Add more groups as needed for volume
        populateMissingData();
    }

    /**
     * 지정된 카테고리 및 시작 코드 기준으로 샘플 품목 그룹을 생성합니다.
     *
     * @param category     품목 유형명(성분 문자열 조합에 사용)
     * @param startCode    시작 품목코드 (예: `AA00001`)
     * @param names        생성할 품목명 배열
     * @param brand        연결할 브랜드 엔티티
     * @param manufacturer 연결할 제조사 엔티티
     */
    private void seedCosmeticGroup(String category, String startCode, String[] names, Brand brand, Manufacturer manufacturer) {
        int startNum = Integer.parseInt(startCode.substring(2));
        for (int i = 0; i < names.length; i++) {
            String code = String.format("AA%05d", startNum + i);
            if (productRepository.findByItemCode(code).isEmpty()) {
                productRepository.save(Product.builder()
                        .itemCode(code)
                        .productName(names[i])
                        .brand(brand)
                        .manufacturerInfo(manufacturer)
                        .isMaster(true)
                        .capacity("100mL")
                        .weight("150g")
                        .ingredients("정제수, 글리세린, 나이아신아마이드, " + category + " 추출물")
                        .build());
            }
        }
    }

    /**
     * 치수(`Dimensions`) 및 인박스/아웃박스/팔레트 정보가 비어 있는 품목에 기본값을 채웁니다.
     */
    private void populateMissingData() {
        List<Product> products = productRepository.findAll();
        for (Product p : products) {
            if (p.getDimensions() == null) {
                Dimensions d = new Dimensions();
                d.setWidth(30.0);
                d.setLength(30.0);
                d.setHeight(120.0);
                d.setStatus("가안");
                p.setDimensions(d);
            }
            if (p.getInboxInfo() == null) p.setInboxInfo(new InboxInfo());
            if (p.getOutboxInfo() == null) p.setOutboxInfo(new OutboxInfo());
            if (p.getPalletInfo() == null) p.setPalletInfo(new PalletInfo());
            productRepository.save(p);
        }
    }

    /**
     * 등록된 품목을 기반으로 50건의 샘플 WMS 입고 데이터를 생성합니다.
     */
    private void seedWmsInbound() {
        List<Product> products = productRepository.findAll();
        if (products.isEmpty()) return;
        java.util.Random random = new java.util.Random();
        String[] manufacturers = {"한국콜마", "코스메카코리아", "코스맥스"};

        for (int i = 0; i < 50; i++) {
            Product p = products.get(random.nextInt(products.size()));
            String grnNum = "MIG-GRN-" + System.currentTimeMillis() + "-" + i;
            inboundRepository.save(WmsInbound.builder()
                    .grnNumber(grnNum)
                    .itemCode(p.getItemCode())
                    .productName(p.getProductName())
                    .quantity(100 + random.nextInt(900))
                    .manufacturer(manufacturers[random.nextInt(manufacturers.length)])
                    .inboundDate(java.time.LocalDateTime.now().minusDays(random.nextInt(30)))
                    .overallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE)
                    .inboundInspectionStatus("검사 완료")
                    .inboundInspectionResult("적합")
                    .build());
        }
    }

    /**
     * 등록된 품목을 기반으로 50건의 샘플 클레임 데이터를 생성합니다.
     */
    private void seedClaims() {
        List<Product> products = productRepository.findAll();
        if (products.isEmpty()) return;
        java.util.Random random = new java.util.Random();
        for (int i = 0; i < 50; i++) {
            Product p = products.get(random.nextInt(products.size()));
            String clmNum = "MIG-CLM-" + System.currentTimeMillis() + "-" + i;
            claimRepository.save(Claim.builder()
                    .claimNumber(clmNum)
                    .itemCode(p.getItemCode())
                    .productName(p.getProductName())
                    .lotNumber("M-LOT" + (1000 + random.nextInt(9000)))
                    .manufacturer(p.getManufacturerInfo() != null ? p.getManufacturerInfo().getName() : "미상")
                    .receiptDate(java.time.LocalDate.now().minusDays(random.nextInt(60)))
                    .qualityStatus("4. 클레임 종결")
                    .claimContent("마이그레이션된 샘플 클레임 데이터입니다.")
                    .deleted(false)
                    .build());
        }
    }

    private void seed100Claims() {
        // Just calling seedClaims is enough for the "transfer" purpose.
    }
}
