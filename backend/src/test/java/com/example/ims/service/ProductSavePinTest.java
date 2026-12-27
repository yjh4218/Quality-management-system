package com.example.ims.service;

import com.example.ims.entity.Brand;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductComponent;
import com.example.ims.entity.ProductIngredient;
import com.example.ims.entity.SalesChannel;
import com.example.ims.entity.User;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.BrandRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.SalesChannelRepository;
import com.example.ims.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** 제품 저장의 현재 동작 고정. 감사 로그는 커밋할 때 기록되므로 여기서는 기록 요청(이벤트)까지 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
@Transactional
@RecordApplicationEvents
class ProductSavePinTest {

    private static final String ACTOR = "pin_product_admin";

    @Autowired private com.example.ims.repository.AuditLogRepository auditLogs;
    @Autowired private ProductService productService;
    @Autowired private ProductRepository products;
    @Autowired private UserRepository users;
    @Autowired private BrandRepository brands;
    @Autowired private ManufacturerRepository manufacturers;
    @Autowired private SalesChannelRepository channels;
    @Autowired private ProductionAuditRepository productionAudits;
    @Autowired private ApplicationEvents events;
    @Autowired private CacheManager cacheManager;
    @Autowired private EntityManager entityManager;

    private Brand brand;
    private Manufacturer maker;
    private SalesChannel channelA;
    private SalesChannel channelB;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        users.save(User.builder().username(ACTOR).name(ACTOR).password("x").role("ROLE_ADMIN")
                .companyName("더파운더즈").enabled(true).build());
        brand = brands.save(Brand.builder().name("핀브랜드").build());
        maker = manufacturers.save(Manufacturer.builder().name("핀제조사").active(true).build());
        channelA = channels.save(SalesChannel.builder().name("핀채널A").channelCode("PA").active(true).build());
        channelB = channels.save(SalesChannel.builder().name("핀채널B").channelCode("PB").active(true).build());
    }

    private Product draft(String itemCode) {
        Product product = new Product();
        product.setItemCode(itemCode);
        product.setProductName("핀 토너_GENERAL");
        product.setBrand(brand);
        product.setManufacturerInfo(maker);
        product.setChannels(new ArrayList<>(List.of(channelA)));
        return product;
    }

    private List<EntityChangeEvent> productChanges(Long id) {
        return events.stream(EntityChangeEvent.class)
                .filter(e -> "PRODUCT".equals(e.getEntityType()) && id.equals(e.getEntityId())).toList();
    }

    private static ProductIngredient ingredient(Long id, String name) {
        ProductIngredient ingredient = new ProductIngredient();
        ingredient.setId(id);
        ingredient.setKorName(name);
        return ingredient;
    }

    private static ProductComponent component(Long id, String itemCode, int quantity) {
        ProductComponent component = new ProductComponent();
        component.setId(id);
        component.setItemCode(itemCode);
        component.setQuantity(quantity);
        return component;
    }

    private Product reload(Long id) {
        entityManager.flush();
        entityManager.clear();
        return products.findById(id).orElseThrow();
    }

    @Test
    @DisplayName("등록: 빈 문자열은 빈 문자열, 없는 값은 null 로 남고 상품명의 _GENERAL 접미사만 지워진다")
    void createKeepsBlankAndNull() {
        Product product = draft("PIN-C1");
        product.setEnglishProductName("");
        product.setCapacity(null);
        product.setPhotoAuditDisclosed(true);

        Product saved = reload(productService.createProduct(product, ACTOR).getId());

        assertThat(saved.getProductName()).isEqualTo("핀 토너");
        assertThat(saved.getEnglishProductName()).isEmpty();
        assertThat(saved.getCapacity()).isNull();
        assertThat(saved.isPhotoAuditDisclosed()).isFalse();
        assertThat(saved.getChannels()).extracting(SalesChannel::getName).containsExactly("핀채널A");
        assertThat(productionAudits.findByItemCode("PIN-C1")).get()
                .extracting("status", "disclosed").containsExactly("1. 감리대기", false);
        assertThat(productChanges(saved.getId())).extracting(EntityChangeEvent::getAction).containsExactly("CREATE");
    }

    @Test
    @DisplayName("등록: 유통 채널이 없으면 저장하지 않는다")
    void createRequiresChannel() {
        Product product = draft("PIN-C2");
        product.setChannels(new ArrayList<>());

        assertThatThrownBy(() -> productService.createProduct(product, ACTOR)).hasMessageContaining("유통 채널");
        assertThat(products.findByItemCode("PIN-C2")).isEmpty();
    }

    @Test
    @DisplayName("수정: 보내지 않은 일반 항목은 지워지고, 보내지 않은 인증 파일 경로는 남는다")
    void updateOverwritesPlainFieldsButKeepsCertificatePath() {
        Product product = draft("PIN-U1");
        product.setEnglishProductName("Pin Toner");
        product.setCapacity("150ml");
        product.setCertStandard("pin/standard.pdf");
        Long id = productService.createProduct(product, ACTOR).getId();
        entityManager.flush();
        entityManager.clear();

        Product change = draft("PIN-U1");
        change.setCapacity("");
        productService.updateProduct(id, change, ACTOR);
        Product saved = reload(id);

        assertThat(saved.getEnglishProductName()).isNull();
        assertThat(saved.getCapacity()).isEmpty();
        assertThat(saved.getCertStandard()).isEqualTo("pin/standard.pdf");
    }

    @Test
    @DisplayName("수정: 성분·구성품·채널·이미지는 보낸 목록으로 바뀌고, 번호를 실은 행은 번호가 유지된다")
    void updateReplacesChildLists() {
        Product product = draft("PIN-L1");
        product.setProductIngredients(new ArrayList<>(List.of(ingredient(null, "정제수"), ingredient(null, "글리세린"))));
        product.setComponents(new ArrayList<>(List.of(component(null, "PIN-P1", 1), component(null, "PIN-P2", 2))));
        product.setImagePaths(new ArrayList<>(List.of("pin/a.png", "pin/b.png")));
        Long id = productService.createProduct(product, ACTOR).getId();
        Product created = reload(id);
        Long waterId = created.getProductIngredients().stream()
                .filter(i -> "정제수".equals(i.getKorName())).findFirst().orElseThrow().getId();
        Long firstComponentId = created.getComponents().stream()
                .filter(c -> "PIN-P1".equals(c.getItemCode())).findFirst().orElseThrow().getId();
        assertThat(created.isPlanningSet()).isTrue();
        entityManager.clear();

        Product change = draft("PIN-L1");
        change.setPlanningSet(true);
        change.setProductIngredients(new ArrayList<>(List.of(ingredient(waterId, "정제수(변경)"), ingredient(null, "판테놀"))));
        change.setComponents(new ArrayList<>(List.of(component(firstComponentId, "PIN-P1", 5), component(null, "PIN-P3", 3))));
        change.setChannels(new ArrayList<>(List.of(channelB)));
        change.setImagePaths(new ArrayList<>(List.of("pin/b.png", "pin/c.png")));
        productService.updateProduct(id, change, ACTOR);
        Product saved = reload(id);

        assertThat(saved.getProductIngredients()).extracting(ProductIngredient::getKorName)
                .containsExactlyInAnyOrder("정제수(변경)", "판테놀");
        assertThat(saved.getProductIngredients()).extracting(ProductIngredient::getId).contains(waterId);
        assertThat(saved.getComponents()).extracting(ProductComponent::getItemCode, ProductComponent::getQuantity)
                .containsExactlyInAnyOrder(tuple("PIN-P1", 5), tuple("PIN-P3", 3));
        assertThat(saved.getComponents()).extracting(ProductComponent::getId).contains(firstComponentId);
        assertThat(saved.getChannels()).extracting(SalesChannel::getName).containsExactly("핀채널B");
        assertThat(saved.getImagePaths()).containsExactly("pin/b.png", "pin/c.png");
        assertThat(saved.getImagePath()).isEqualTo("pin/b.png");
    }

    @Test
    @DisplayName("수정: 유통 채널을 빈 목록으로 보내면 오류 없이 저장된 채널이 모두 지워진다")
    void updateWithEmptyChannelListClearsChannels() {
        Long id = productService.createProduct(draft("PIN-E1"), ACTOR).getId();
        entityManager.flush();
        entityManager.clear();

        Product change = draft("PIN-E1");
        change.setChannels(new ArrayList<>());
        productService.updateProduct(id, change, ACTOR);

        assertThat(reload(id).getChannels()).isEmpty();
    }

    @Test
    @DisplayName("수정 이력: 감사 기록 요청은 나가고 제품 변경 이력 테이블에는 남지 않는다")
    void updateIsAuditedButNotInProductHistory() {
        Long id = productService.createProduct(draft("PIN-H1"), ACTOR).getId();
        entityManager.flush();
        entityManager.clear();

        Product change = draft("PIN-H1");
        change.setCapacity("200ml");
        productService.updateProduct(id, change, ACTOR);
        entityManager.flush();

        assertThat(productChanges(id)).extracting(EntityChangeEvent::getAction).containsExactly("CREATE", "UPDATE");
        assertThat(String.valueOf(productChanges(id).get(1).getNewEntity())).contains("200ml");
        assertThat(productService.getHistory(id)).isEmpty();
    }

    @Test
    @DisplayName("수정 이력: 감사 기록의 변경 항목은 제품 값을 모두 볼 수 있는 계정의 조회에만 보인다")
    void auditedChangesAreShownOnlyToFullViewers() {
        users.save(User.builder().username("pin_history_maker").name("maker").password("x")
                .role("ROLE_MANUFACTURER").companyName("핀제조사").enabled(true).build());
        auditLogs.save(com.example.ims.entity.AuditLog.builder()
                .entityType("PRODUCT").entityId(987654L).action("UPDATE").modifier(ACTOR)
                .modifiedAt(java.time.LocalDateTime.of(2026, 3, 2, 9, 0))
                .oldValue("{\"productName\":\"전\",\"capacity\":null,\"brand\":{\"name\":\"브랜드\"},\"version\":1}")
                .newValue("{\"productName\":\"후\",\"capacity\":\"\",\"brand\":{\"name\":\"브랜드\"},\"version\":2}")
                .build());

        signIn(ACTOR, "ROLE_ADMIN");
        try {
            assertThat(productService.getHistory(987654L, ACTOR))
                    .extracting(h -> h.getFieldName() + ":" + h.getOldValue() + ">" + h.getNewValue())
                    .containsExactly("제품명(한글):전>후");

            // 포장 정보 조회 권한이 없는 계정에는 보이지 않는다
            users.save(User.builder().username("pin_history_viewer").name("viewer").password("x")
                    .role("ROLE_USER").companyName("더파운더즈").enabled(true).build());
            signIn("pin_history_viewer", "ROLE_USER");
            assertThat(productService.getHistory(987654L, "pin_history_viewer")).isEmpty();

            signIn("pin_history_maker", "ROLE_MANUFACTURER");
            assertThatThrownBy(() -> productService.getHistory(987654L, "pin_history_maker"))
                    .isInstanceOf(jakarta.persistence.EntityNotFoundException.class);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    private static void signIn(String username, String role) {
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(username, "x",
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority(role))));
    }

}
