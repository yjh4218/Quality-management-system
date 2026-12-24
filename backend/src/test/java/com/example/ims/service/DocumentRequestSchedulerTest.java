package com.example.ims.service;

import com.example.ims.entity.DocumentEnumType;
import com.example.ims.entity.DocumentRequestLog;
import com.example.ims.entity.DocumentRequirement;
import com.example.ims.entity.DocumentStatus;
import com.example.ims.repository.CustomDocumentTypeRepository;
import com.example.ims.repository.DocumentRequestLogRepository;
import com.example.ims.repository.DocumentRequirementRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentRequestSchedulerTest {

    @Mock private DocumentRequestService requestService;
    @Mock private DocumentRequirementRepository requirementRepository;
    @Mock private DocumentRequestLogRepository requestLogRepository;
    @Mock private CustomDocumentTypeRepository customDocumentTypeRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ManufacturerRepository manufacturerRepository;
    @Mock private UserRepository userRepository;
    @Mock private BugReportService bugReportService;
    @Mock private RecipientGuard recipientGuard;

    @InjectMocks
    private DocumentRequestScheduler scheduler;

    @Test
    @DisplayName("스케줄러는 경량 Projection 쿼리를 사용하여 발송하고 OVERDUE를 일괄 갱신한다")
    void runDocumentSchedulingTask_usesLightweightProjectionAndBulkOverdueUpdate() {
        when(productRepository.findByIsMasterTrue()).thenReturn(Collections.emptyList());
        when(customDocumentTypeRepository.findByIsActiveTrue()).thenReturn(Collections.emptyList());

        DocumentRequirementRepository.ScheduledDocumentTargetProjection validTarget = mock(DocumentRequirementRepository.ScheduledDocumentTargetProjection.class);
        when(validTarget.getId()).thenReturn(101L);
        when(validTarget.getStatus()).thenReturn(DocumentStatus.PENDING);
        when(validTarget.getManufacturerEmail()).thenReturn("qa@kolmar.co.kr");

        DocumentRequirementRepository.ScheduledDocumentTargetProjection dummyTarget = mock(DocumentRequirementRepository.ScheduledDocumentTargetProjection.class);
        when(dummyTarget.getId()).thenReturn(102L);
        when(dummyTarget.getStatus()).thenReturn(DocumentStatus.PENDING);
        when(dummyTarget.getManufacturerEmail()).thenReturn("dummy@example.com");

        when(requirementRepository.findScheduledTargetProjections(anyList(), any(LocalDate.class)))
                .thenReturn(List.of(validTarget, dummyTarget));
        when(requestLogRepository.findByRequestedAtBeforeAndReminderCount(any(), eq(0)))
                .thenReturn(Collections.emptyList());
        when(requirementRepository.markOverdueRequirements(eq(DocumentStatus.REQUESTED), eq(DocumentStatus.OVERDUE), any(LocalDate.class)))
                .thenReturn(3);

        scheduler.runDocumentSchedulingTask();

        verify(requestService, times(1)).sendEmailRequest(validTarget, "qa@kolmar.co.kr");
        verify(requestService, never()).sendEmailRequest(eq(dummyTarget), anyString());
        verify(requirementRepository, never()).findScheduledTargets(anyList(), any(LocalDate.class));
        verify(requirementRepository, times(1)).markOverdueRequirements(eq(DocumentStatus.REQUESTED), eq(DocumentStatus.OVERDUE), any(LocalDate.class));
    }

    @Test
    @DisplayName("리마인드는 허용된 주소에만 보내고 제외한 주소를 알린다")
    void reminderSendsOnlyAllowedAddresses() throws Exception {
        when(productRepository.findByIsMasterTrue()).thenReturn(Collections.emptyList());
        when(customDocumentTypeRepository.findByIsActiveTrue()).thenReturn(Collections.emptyList());
        DocumentRequirement requirement = DocumentRequirement.builder().build();
        requirement.setId(7L);
        requirement.setStatus(DocumentStatus.REQUESTED);
        DocumentRequestLog sent = DocumentRequestLog.builder().requirementId(7L).reminderCount(0)
                .emailSentTo("staff@mine.test; who@else.test").build();
        when(requestLogRepository.findByRequestedAtBeforeAndReminderCount(any(), eq(0))).thenReturn(List.of(sent));
        when(requirementRepository.findById(7L)).thenReturn(Optional.of(requirement));
        when(requestService.manufacturerNameOf(requirement)).thenReturn("제조사");
        when(recipientGuard.allowedForResend("제조사", sent.getEmailSentTo())).thenReturn(List.of("staff@mine.test"));

        scheduler.runDocumentSchedulingTask();

        verify(requestService).sendEmailRequest(requirement, "staff@mine.test");
        verify(recipientGuard).notifyExcluded(isNull(), anyString(), eq(List.of("who@else.test")));
    }
}
