package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** 등록 담당자가 아닌 주소로 사유를 적고 보낸 승인 기록 */
@Entity
@Table(name = "mail_recipient_approvals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MailRecipientApproval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 255)
    private String manufacturer;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "approved_by", nullable = false, length = 100)
    private String approvedBy;

    @Column(name = "approved_at", nullable = false)
    private LocalDateTime approvedAt;

    @Column(name = "business_type", nullable = false, length = 50)
    private String businessType;

    @Column(name = "target_id")
    private Long targetId;
}
