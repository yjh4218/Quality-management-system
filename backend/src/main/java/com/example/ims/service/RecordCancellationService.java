package com.example.ims.service;

import com.example.ims.entity.RecordCancellationRequest;
import com.example.ims.entity.RecordCancellationRequest.Status;
import com.example.ims.repository.RecordCancellationRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * NCR·CAPA 의 취소 요청 이력과 직무 분리 규칙. (4-5)
 * 본 건의 상태 전환은 각 서비스가 하며, 감사로그는 같은 트랜잭션에서 기록된다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RecordCancellationService {

    private final RecordCancellationRequestRepository repository;
    private final AuditLogService auditLogService;
    private final com.example.ims.repository.UserRepository userRepository;
    private final DepartmentPositionService positions;

    @Transactional(readOnly = true)
    public List<RecordCancellationRequest> history(String type, Long recordId) {
        return repository.findByRecordTypeAndRecordIdOrderByIdDesc(type, recordId);
    }

    public void requireNoPending(String type, Long recordId) {
        if (repository.existsByRecordTypeAndRecordIdAndStatus(type, recordId, Status.PENDING)) {
            throw new IllegalStateException("승인 대기 중인 취소 요청이 있습니다. 먼저 승인하거나 반려하십시오.");
        }
    }

    /** 작성자는 본인 건을 종결·취소 승인할 수 없다. ADMIN 도 예외가 아니다. */
    public void requireNotAuthor(String createdBy, String actor, String action) {
        if (createdBy != null && createdBy.equalsIgnoreCase(actor)) {
            throw new AccessDeniedException("본인이 작성한 건은 " + action + "할 수 없습니다. 다른 담당자가 처리해야 합니다.");
        }
    }

    public RecordCancellationRequest request(String type, Long recordId, String previousStatus, String reason,
            String actor) {
        String cleaned = requireText(reason, "취소 사유");
        requireNoPending(type, recordId);
        RecordCancellationRequest saved = repository.save(RecordCancellationRequest.builder()
                .recordType(type).recordId(recordId).status(Status.PENDING).previousStatus(previousStatus)
                .reason(cleaned).requestedBy(actor).requestedAt(LocalDateTime.now())
                .pendingKey(type + ":" + recordId).build());
        audit(type, recordId, "CANCEL_REQUEST", actor, "취소 요청 #" + saved.getId(), previousStatus, cleaned);
        return saved;
    }

    public RecordCancellationRequest approve(String type, Long recordId, Long requestId, String createdBy,
            String comment, String actor) {
        RecordCancellationRequest pending = pending(type, recordId, requestId);
        if (pending.getRequestedBy().equalsIgnoreCase(actor)) {
            throw new AccessDeniedException("취소를 요청한 본인은 승인할 수 없습니다.");
        }
        requireNotAuthor(createdBy, actor, "취소 승인");
        requirePositionHolder(actor, pending.getRequestedBy());
        decide(pending, Status.APPROVED, comment, actor);
        boolean item = pending.getItemId() != null;
        audit(type, recordId, item ? "ACTION_CANCEL" : "CANCEL_APPROVE", actor,
                (item ? "조치 항목 #" + pending.getItemId() + " " : "") + "취소 승인 #" + requestId,
                pending.getPreviousStatus(), (item ? "CANCELLED: " : "VOID: ") + pending.getReason());
        return pending;
    }

    /** 요청자 본인의 반려는 요청 철회에 해당하며 본 건은 바뀌지 않는다. */
    public RecordCancellationRequest reject(String type, Long recordId, Long requestId, String createdBy,
            String comment, String actor) {
        String cleaned = requireText(comment, "반려 의견");
        RecordCancellationRequest pending = pending(type, recordId, requestId);
        if (!pending.getRequestedBy().equalsIgnoreCase(actor)) {
            requireNotAuthor(createdBy, actor, "취소 반려");
            requirePositionHolder(actor, pending.getRequestedBy());
        }
        decide(pending, Status.REJECTED, cleaned, actor);
        audit(type, recordId, "CANCEL_REJECT", actor, "취소 반려 #" + requestId, null, cleaned);
        return pending;
    }

    /** 취소 승인·반려는 요청자 부서의 파트장·팀장·본부장만 한다. 시스템 관리자는 업무 결재에서 제외한다. */
    private void requirePositionHolder(String actor, String requester) {
        Long departmentId = userRepository.findByUsername(requester)
                .flatMap(positions::departmentOf)
                .map(com.example.ims.entity.Department::getId)
                .orElse(null);
        boolean allowed = userRepository.findByUsername(actor)
                .filter(u -> !DepartmentPositionService.isAdmin(u))
                .map(u -> positions.rankIn(u, departmentId) > 0)
                .orElse(false);
        if (!allowed) {
            throw new AccessDeniedException("NCR·CAPA 취소 승인·반려는 요청자 부서의 파트장·팀장·본부장만 할 수 있습니다.");
        }
    }

    /** 조치 항목 취소도 건 취소와 같은 요청·승인 절차를 거친다. */
    public RecordCancellationRequest requestItem(String type, Long recordId, Long itemId, String previousStatus,
            String reason, String actor) {
        String cleaned = requireText(reason, "조치 항목 취소 사유");
        if (repository.existsByPendingKey(type + ":" + recordId)) {
            throw new IllegalStateException("승인 대기 중인 취소 요청이 있습니다. 먼저 승인하거나 반려하십시오.");
        }
        requireNoPendingItem(type, recordId, itemId);
        RecordCancellationRequest saved = repository.save(RecordCancellationRequest.builder()
                .recordType(type).recordId(recordId).itemId(itemId).status(Status.PENDING)
                .previousStatus(previousStatus).reason(cleaned).requestedBy(actor).requestedAt(LocalDateTime.now())
                .pendingKey(itemKey(type, recordId, itemId)).build());
        audit(type, recordId, "ACTION_CANCEL_REQUEST", actor, "조치 항목 #" + itemId + " 취소 요청 #" + saved.getId(),
                previousStatus, cleaned);
        return saved;
    }

    public void requireNoPendingItem(String type, Long recordId, Long itemId) {
        if (repository.existsByPendingKey(itemKey(type, recordId, itemId))) {
            throw new IllegalStateException("이 조치 항목은 취소 승인 대기 중입니다. 먼저 승인하거나 반려하십시오.");
        }
    }

    private static String itemKey(String type, Long recordId, Long itemId) {
        return type + ":" + recordId + ":" + itemId;
    }

    public void audit(String type, Long recordId, String action, String actor, String description, String oldValue,
            String newValue) {
        auditLogService.log(type, recordId, action, actor, null, actor, null, null, description, oldValue, newValue);
    }

    private RecordCancellationRequest pending(String type, Long recordId, Long requestId) {
        RecordCancellationRequest request = repository.findById(requestId)
                .filter(r -> r.getRecordType().equals(type) && r.getRecordId().equals(recordId))
                .orElseThrow(() -> new IllegalArgumentException("취소 요청을 찾을 수 없습니다. (ID: " + requestId + ")"));
        if (request.getStatus() != Status.PENDING) {
            throw new IllegalStateException("이미 처리된 취소 요청입니다.");
        }
        return request;
    }

    private void decide(RecordCancellationRequest request, Status status, String comment, String actor) {
        request.setStatus(status);
        request.setDecidedBy(actor);
        request.setDecidedAt(LocalDateTime.now());
        request.setDecisionComment(comment == null || comment.isBlank() ? null : limit(comment.trim()));
        request.setPendingKey(null);
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + "는 필수입니다.");
        }
        return limit(value.trim());
    }

    private static String limit(String value) {
        if (value.length() > 1000) {
            throw new IllegalArgumentException("1,000자 이내로 입력하십시오.");
        }
        return value;
    }
}
