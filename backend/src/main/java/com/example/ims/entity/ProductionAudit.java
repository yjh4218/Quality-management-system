package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
public class ProductionAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String itemCode;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private String manufacturerName;

    private LocalDate productionDate;

    private LocalDateTime uploadDate;

    // 이미지 경로들을 콤마(,)로 구분된 문자열로 저장
    @Column(columnDefinition = "TEXT")
    private String containerImages;

    @Column(columnDefinition = "TEXT")
    private String boxImages;

    @Column(columnDefinition = "TEXT")
    private String loadImages;

    // [Phase 2] 5대 사진 정밀 분류 확장 (기존 containerImages, boxImages, loadImages 하위 호환 유지)
    @Column(columnDefinition = "TEXT")
    private String inboxImages;

    @Column(columnDefinition = "TEXT")
    private String outboxImages;

    @Column(columnDefinition = "TEXT")
    private String palletImages;

    private Double containerNetWeight;

    private Double palletTotalHeightMm;

    private String status; // SUBMITTED, APPROVED, REJECTED

    @Column(columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "is_disclosed")
    private boolean isDisclosed = false;

    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean deleted = false;

    public boolean isDeleted() {
        return deleted != null && deleted;
    }

    public void setIsDeleted(boolean val) {
        this.deleted = val;
    }

    private LocalDateTime deletedAt;

    @PrePersist
    protected void onCreate() {
        this.uploadDate = LocalDateTime.now();
        if (this.status == null) {
            this.status = "SUBMITTED";
        }
    }
}
