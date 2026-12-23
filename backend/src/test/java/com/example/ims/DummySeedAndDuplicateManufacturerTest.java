package com.example.ims;

import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.service.SystemInitializationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** 빈 DB 에 더미 데이터를 켜고 기동해도 시드가 실패하지 않고, 동명 제조사가 있어도 조회가 되는지 확인한다. */
@SpringBootTest(properties = {"app.init.seed-dummy-data=true", "SEED_TEST_USER_PASSWORD=Dummy-Test-Only-1!",
        "ADMIN_INITIAL_PASSWORD=Boot-Test-Only-1!"})
@ActiveProfiles("local")
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dummy_seed_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        // PG17 전체 테스트의 SPRING_DATASOURCE_* 환경변수가 섞이지 않게 H2 접속 정보를 함께 고정한다.
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        // 시드가 만드는 관리자 계정을 전제하므로, 기동 러너를 끄는 환경변수도 덮어쓴다.
        "com.example.ims.util.SystemStartupRunner.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class DummySeedAndDuplicateManufacturerTest {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private SystemInitializationService initializationService;
    @Autowired private ManufacturerRepository manufacturerRepository;
    @org.springframework.boot.test.mock.mockito.MockBean
    private com.example.ims.service.RegulatoryCrawlerService regulatoryCrawlerService;

    @Test
    @DisplayName("더미 시드는 경고 없이 끝나고 두 번 실행해도 포장사양이 남는다")
    void dummySeedSucceeds(CapturedOutput output) {
        initializationService.seedAndRepairData(null);

        assertThat(output.getAll().lines()
                .filter(l -> l.contains("[SYSTEM INIT]") && (l.contains(" WARN ") || l.contains(" ERROR "))))
                .isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM packaging_specifications s JOIN products p "
                + "ON p.id = s.product_id WHERE p.item_code IN ('PARENT-001', 'KOLMAR-MASTER-001')", Integer.class))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("같은 이름의 제조사가 둘이면 삭제되지 않은 활성 행을 고른다")
    void duplicateManufacturerNameDoesNotThrow() {
        jdbc.update("INSERT INTO manufacturers (name, category, active, is_deleted) VALUES ('동명제조', '삭제', TRUE, TRUE)");
        jdbc.update("INSERT INTO manufacturers (name, category, active, is_deleted) VALUES ('동명제조', '사용', TRUE, FALSE)");

        assertThat(manufacturerRepository.findByName("동명제조")).get()
                .extracting(com.example.ims.entity.Manufacturer::getCategory).isEqualTo("사용");
    }
}
