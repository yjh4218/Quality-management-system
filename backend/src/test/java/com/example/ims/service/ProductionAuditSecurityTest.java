package com.example.ims.service;

import com.example.ims.dto.ProductionAuditDTO;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.User;
import com.example.ims.repository.ManufacturerRepository;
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
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductionAuditSecurityTest {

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

    @Mock private PermissionService permissionService;

    @InjectMocks
    private ProductionAuditService service;

    @org.junit.jupiter.api.BeforeEach
    void noAccountOverride() {
        lenient().when(permissionService.featureOverride(any(), any())).thenReturn(null);
    }

    @Test
    @DisplayName("승인됨(APPROVED) 생산감리는 일반 사용자(ROLE_QUALITY)가 수정/삭제할 수 없다 (403)")
    void approvedAudit_blockedForNonAdmin() {
        User qaUser = User.builder().id(10L).username("qa").name("QA").role("ROLE_QUALITY").build();
        ProductionAudit approvedAudit = new ProductionAudit();
        approvedAudit.setId(1L);
        approvedAudit.setStatus("APPROVED");
        approvedAudit.setManufacturerName("한국콜마");

        when(userRepository.findByUsername("qa")).thenReturn(Optional.of(qaUser));
        when(repository.findById(1L)).thenReturn(Optional.of(approvedAudit));
        when(roleService.hasPermission("ROLE_QUALITY", "AUDIT_EDIT_APPROVED")).thenReturn(false);

        ProductionAuditDTO dto = new ProductionAuditDTO();
        dto.setStatus("SUBMITTED");

        ResponseStatusException updateEx = assertThrows(ResponseStatusException.class,
                () -> service.updateAudit(1L, dto, "qa"));
        assertEquals(HttpStatus.FORBIDDEN, updateEx.getStatusCode());

        ResponseStatusException deleteEx = assertThrows(ResponseStatusException.class,
                () -> service.deleteAudit(1L, "qa"));
        assertEquals(HttpStatus.FORBIDDEN, deleteEx.getStatusCode());
    }

    @Test
    @DisplayName("승인됨(APPROVED) 생산감리는 관리자(ROLE_ADMIN)만 수정할 수 있다")
    void approvedAudit_allowedForAdmin() {
        User admin = User.builder().id(1L).username("admin").name("Admin").companyName("더파운더즈").role("ROLE_ADMIN").build();
        ProductionAudit approvedAudit = new ProductionAudit();
        approvedAudit.setId(1L);
        approvedAudit.setItemCode("ITEM-001");
        approvedAudit.setProductName("테스트");
        approvedAudit.setStatus("APPROVED");
        approvedAudit.setManufacturerName("한국콜마");

        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(repository.findById(1L)).thenReturn(Optional.of(approvedAudit));
        when(repository.save(any(ProductionAudit.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productRepository.findByItemCode("ITEM-001")).thenReturn(Optional.empty());

        ProductionAuditDTO dto = new ProductionAuditDTO();
        dto.setRejectionReason("관리자 예외 수정");

        ProductionAuditDTO result = service.updateAudit(1L, dto, "admin");
        assertEquals("관리자 예외 수정", result.getRejectionReason());
    }

    @Test
    @DisplayName("제조사 계정은 타 제조사의 생산감리를 수정하거나 삭제할 수 없다 (403)")
    void manufacturer_blockedFromOtherManufacturerAudit() {
        User mfrUser = User.builder().id(20L).username("ko").name("콜마").companyName("한국콜마").role("ROLE_MANUFACTURER").build();
        ProductionAudit otherAudit = new ProductionAudit();
        otherAudit.setId(2L);
        otherAudit.setStatus("SUBMITTED");
        otherAudit.setManufacturerName("코스맥스");

        when(userRepository.findByUsername("ko")).thenReturn(Optional.of(mfrUser));
        when(repository.findById(2L)).thenReturn(Optional.of(otherAudit));

        ProductionAuditDTO dto = new ProductionAuditDTO();
        ResponseStatusException updateEx = assertThrows(ResponseStatusException.class,
                () -> service.updateAudit(2L, dto, "ko"));
        assertEquals(HttpStatus.FORBIDDEN, updateEx.getStatusCode());

        ResponseStatusException deleteEx = assertThrows(ResponseStatusException.class,
                () -> service.deleteAudit(2L, "ko"));
        assertEquals(HttpStatus.FORBIDDEN, deleteEx.getStatusCode());
    }
}
