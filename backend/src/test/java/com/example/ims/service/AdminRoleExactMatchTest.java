package com.example.ims.service;

import com.example.ims.controller.QualityReportController;
import com.example.ims.entity.*;
import com.example.ims.repository.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 관리자 판정은 역할 목록에서 ROLE_ADMIN 을 정확히 비교해야 한다 (부분 일치 금지).
 * Spring 서버를 띄우지 않는다. RoleService 는 목(mock)이므로 세부 권한은 모두 없는 것으로 본다.
 */
class AdminRoleExactMatchTest {

    private static final String ADMIN = "ROLE_ADMIN";
    private static final String MULTI = "ROLE_QUALITY,ROLE_ADMIN";
    private static final String BARE = "ADMIN";
    private static final String LOOKALIKE = "ROLE_ADMIN_VIEWER";

    private final UserRepository users = mock(UserRepository.class);

    /** 생성자 인자를 주어진 객체로 채우고, 나머지는 mock 으로 채운다. */
    private static <T> T build(Class<T> type, Object... provided) {
        Constructor<?> c = type.getDeclaredConstructors()[0];
        Object[] args = Arrays.stream(c.getParameterTypes())
                .map(p -> Arrays.stream(provided).filter(p::isInstance).findFirst().orElseGet(() -> mock(p)))
                .toArray();
        try {
            return type.cast(c.newInstance(args));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private User user(String role) {
        User u = User.builder().username("someone").role(role).build();
        u.setId(1L);
        when(users.findByUsername("someone")).thenReturn(Optional.of(u));
        return u;
    }

    private static boolean isAllowed(String role) {
        return ADMIN.equals(role) || MULTI.equals(role) || BARE.equals(role);
    }

    private static UserDetails principal() {
        UserDetails d = mock(UserDetails.class);
        when(d.getUsername()).thenReturn("someone");
        return d;
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("품질검사 수정·일괄수정·권한검사")
    void qualityReportController(String role) {
        user(role);
        QualityReportService service = mock(QualityReportService.class);
        QualityReportController controller = build(QualityReportController.class, users, service);
        boolean qualityToo = MULTI.equals(role); // ROLE_QUALITY 는 관리자가 아니어도 통과한다

        Throwable single = catchThrowable(() -> controller.updateInbound(1L, new WmsInbound(), principal()));
        Throwable batch = catchThrowable(() -> controller.updateInboundBatch(List.of(), principal()));
        Throwable check = catchThrowable(() ->
                ReflectionTestUtils.invokeMethod(controller, "checkQualityAuthority", principal()));

        if (isAllowed(role) || qualityToo) {
            assertThat(single).isNull();
            assertThat(batch).isNull();
            assertThat(check).isNull();
            verify(service).updateInbound(eq(1L), any(), any(), eq(true));
            verify(service).updateInboundBatch(anyList(), any(), eq(true));
        } else {
            assertThat(single).hasMessageContaining("권한이 없습니다");
            assertThat(batch).hasMessageContaining("권한이 없습니다");
            assertThat(check).hasMessageContaining("권한이 없습니다");
            verifyNoInteractions(service);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("공지사항 전체 열람")
    void announcements(String role) {
        user(role);
        AnnouncementRepository repository = mock(AnnouncementRepository.class);
        Announcement hidden = Announcement.builder().targetType("CATEGORY").build();
        when(repository.findByIsDeletedFalseOrderByCreatedAtDescAnnouncementNumberDesc()).thenReturn(List.of(hidden));
        AnnouncementService service = build(AnnouncementService.class, repository, users);

        assertThat(service.getActiveAnnouncementsForUser("someone")).hasSize(isAllowed(role) ? 1 : 0);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("제조사 완전 삭제")
    void manufacturerHardDelete(String role) {
        user(role);
        ManufacturerRepository repository = mock(ManufacturerRepository.class);
        when(repository.findById(1L)).thenReturn(Optional.of(new Manufacturer()));
        ManufacturerService service = build(ManufacturerService.class, repository, users);

        Throwable thrown = catchThrowable(() -> service.hardDelete(1L, "someone"));

        if (isAllowed(role)) {
            assertThat(thrown).isNull();
            verify(repository).delete(any());
        } else {
            assertThat(thrown).hasMessageContaining("완전 삭제 권한이 없습니다");
            verify(repository, never()).delete(any());
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("제품 완전 삭제")
    void productHardDelete(String role) {
        user(role);
        ProductService service = build(ProductService.class, users);

        // 관리자는 권한 검사를 지나 제품 조회까지 간다
        assertThat(catchThrowable(() -> service.hardDeleteProduct(1L, "someone")))
                .hasMessageContaining(isAllowed(role) ? "Product not found" : "완전 삭제 권한이 없습니다");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("결재 문서 열람")
    void approvalDocumentDetail(String role) {
        user(role);
        ApprovalDocumentRepository documents = mock(ApprovalDocumentRepository.class);
        ApprovalDocument doc = new ApprovalDocument();
        doc.setId(1L);
        when(documents.findDetailById(1L)).thenReturn(Optional.of(doc));
        ApprovalService service = build(ApprovalService.class, documents, users);

        Throwable thrown = catchThrowable(() -> service.getDocumentDetail(1L, "someone"));

        if (isAllowed(role)) {
            assertThat(thrown).isNull();
        } else {
            assertThat(thrown).hasMessageContaining("열람 권한이 없습니다");
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("생산감리 목록·단건·미진행 조회")
    void productionAuditReads(String role) {
        User account = user(role);
        if (!isAllowed(role)) {
            account.setManufacturer(com.example.ims.entity.Manufacturer.builder().name("내회사").build());
        }
        ProductionAuditRepository repository = mock(ProductionAuditRepository.class);
        ProductionAudit audit = new ProductionAudit();
        audit.setId(1L);
        audit.setItemCode("ITEM-1"); // 품목코드가 없으면 단건 조회가 NPE (기존 동작, 이 테스트의 대상 아님)
        audit.setManufacturerName("다른회사");
        when(repository.findById(1L)).thenReturn(Optional.of(audit));
        ProductionAuditService service = build(ProductionAuditService.class, repository, users);

        service.getAllAudits("someone", null);
        service.getPendingAudits("someone", null);
        Throwable single = catchThrowable(() -> service.getAuditById(1L, "someone"));

        if (isAllowed(role)) {
            verify(repository).findByIsDeletedFalse();
            verify(repository).findPendingProducts();
            assertThat(single).isNull();
        } else {
            verify(repository, never()).findByIsDeletedFalse();
            verify(repository, never()).findPendingProducts();
            assertThat(single).hasMessageContaining("접근할 수 없습니다");
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ADMIN, MULTI, BARE, LOOKALIKE})
    @DisplayName("승인 완료된 생산감리 삭제 잠금")
    void approvedProductionAuditLock(String role) {
        User u = user(role);
        ProductionAuditService service = build(ProductionAuditService.class, users);

        assertThat((Boolean) ReflectionTestUtils.invokeMethod(service, "canEditApproved", u))
                .isEqualTo(isAllowed(role));
    }
}
