package com.example.ims.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** NCR·CAPA 취소 요청과 조치 항목 취소 이력. 행은 삭제하지 않는다. (4-5) */
@Entity
@Table(name = "record_cancellation_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecordCancellationRequest {

    public enum Status { PENDING, APPROVED, REJECTED, ITEM_CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Column(name = "record_type", nullable = false, length = 10)
    private String recordType;

    @Column(name = "record_id", nullable = false)
    private Long recordId;

    @Column(name = "item_id")
    private Long itemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "previous_status", length = 50)
    private String previousStatus;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "requested_by", nullable = false, length = 100)
    private String requestedBy;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_by", length = 100)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_comment", length = 1000)
    private String decisionComment;

    /** PENDING 인 동안만 값을 두어, 한 건에 대기 요청이 둘 생기지 않게 한다. */
    @JsonIgnore
    @Column(name = "pending_key", length = 40)
    private String pendingKey;
}
