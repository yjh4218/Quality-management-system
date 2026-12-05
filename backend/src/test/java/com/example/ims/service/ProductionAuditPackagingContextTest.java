package com.example.ims.service;

import com.example.ims.dto.ProductionAuditDTO;
import com.example.ims.entity.InboxInfo;
import com.example.ims.entity.MasterPackagingMaterial;
import com.example.ims.entity.PackagingSpecBomItem;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductionAuditHistoryRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductionAuditPackagingContextTest {

    @Mock private ProductionAuditRepository repository;
    @Mock private ProductionAuditHistoryRepository historyRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;
    @Mock private RoleService roleService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ObjectMapper objectMapper;
    @Mock private FileStorageService fileStorageService;
    @Mock private ExcelExportService excelExportService;
    @Mock private EmailService emailService;
    @Mock private ManufacturerRepository manufacturerRepository;
    @Mock private MailTemplateService mailTemplateService;
    @Mock private NotificationService notificationService;
    @Mock private MailDispatchHistoryService mailDispatchHistoryService;
    @Mock private PackagingSpecificationRepository packagingSpecificationRepository;

    @InjectMocks
    private ProductionAuditService service;

    @Test
    @DisplayName("포장사양서 BOM에 지퍼백이 있고 채널스티커·각대가 활성화된 품목은 3대 조건 플래그가 모두 true로 반환된다")
    void getPackagingContext_bomZipperBagAndStickerAndCornerPost() {
        Product product = Product.builder()
                .id(10L)
                .itemCode("ITEM-BOX-01")
                .inboxInfo(InboxInfo.builder().hasInbox(false).build())
                .build();
        MasterPackagingMaterial zipperMat = MasterPackagingMaterial.builder()
                .componentName("투명 지퍼백(소)")
                .type("포장재")
                .build();
        PackagingSpecBomItem bomItem = PackagingSpecBomItem.builder().masterMaterial(zipperMat).build();
        PackagingSpecification spec = PackagingSpecification.builder()
                .id(100L)
                .product(product)
                .inboxUseYn("미사용")
                .zipperBagSpec("-")
                .applyChannelSticker(true)
                .cornerPostUseYn("O")
                .bomItems(List.of(bomItem))
                .build();

        when(productRepository.findByItemCodeInWithDetails(anyCollection())).thenReturn(List.of(product));
        when(packagingSpecificationRepository.findByProductIdsWithBom(anyCollection())).thenReturn(List.of(spec));

        ProductionAuditService.PackagingAuditContext ctx = service.getPackagingContext("ITEM-BOX-01");

        assertTrue(ctx.hasInboxOrZipperBag());
        assertTrue(ctx.hasChannelSticker());
        assertTrue(ctx.hasCornerPost());
    }

    @Test
    @DisplayName("인박스·지퍼백·스티커·각대가 모두 미적용인 품목은 모든 조건 플래그가 false로 반환된다")
    void getPackagingContext_noneApplied() {
        Product product = Product.builder()
                .id(11L)
                .itemCode("ITEM-PLAIN-01")
                .inboxInfo(InboxInfo.builder().hasInbox(false).build())
                .build();
        PackagingSpecification spec = PackagingSpecification.builder()
                .id(101L)
                .product(product)
                .inboxUseYn("X")
                .zipperBagSpec("없음")
                .applyChannelSticker(false)
                .cornerPostUseYn("X")
                .bomItems(List.of())
                .build();

        when(productRepository.findByItemCodeInWithDetails(anyCollection())).thenReturn(List.of(product));
        when(packagingSpecificationRepository.findByProductIdsWithBom(anyCollection())).thenReturn(List.of(spec));

        ProductionAuditService.PackagingAuditContext ctx = service.getPackagingContext("ITEM-PLAIN-01");

        assertFalse(ctx.hasInboxOrZipperBag());
        assertFalse(ctx.hasChannelSticker());
        assertFalse(ctx.hasCornerPost());
    }

    @Test
    @DisplayName("기존 loadImages만 저장된 레거시 감리 데이터는 palletImages로 하위 호환 매핑된다")
    void getAllAudits_mapsLegacyLoadImagesToPalletImages() {
        User admin = User.builder().id(1L).username("admin").role("ROLE_ADMIN").build();
        ProductionAudit legacyAudit = new ProductionAudit();
        legacyAudit.setId(5L);
        legacyAudit.setItemCode("ITEM-LEG-01");
        legacyAudit.setProductName("레거시 제품");
        legacyAudit.setManufacturerName("한국콜마");
        legacyAudit.setLoadImages("/uploads/legacy-pallet.webp");
        legacyAudit.setStatus("SUBMITTED");

        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(roleService.hasPermission("ROLE_ADMIN", "AUDIT_DISCLOSE_MANAGE")).thenReturn(true);
        when(repository.findByIsDeletedFalse()).thenReturn(List.of(legacyAudit));
        when(productRepository.findByItemCodeInWithDetails(anyCollection())).thenReturn(List.of());

        List<ProductionAuditDTO> list = service.getAllAudits("admin", null);

        assertEquals(1, list.size());
        assertEquals("/uploads/legacy-pallet.webp", list.get(0).getPalletImages());
        assertEquals("/uploads/legacy-pallet.webp", list.get(0).getLoadImages());
    }
}
