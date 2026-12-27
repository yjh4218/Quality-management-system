package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 계정별 권한 추가·차단. 바꾸면 기존 행을 삭제 표시하고 새 행을 넣는다. */
@Entity
@Table(name = "user_permission_overrides", uniqueConstraints = @UniqueConstraint(
        name = "uk_user_permission_overrides_active",
        columnNames = {"user_id", "menu_key", "action", "active_marker"}))
@Getter
@Setter
@NoArgsConstructor
public class UserPermissionOverride {

    public static final String ALLOW = "ALLOW";
    public static final String DENY = "DENY";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "menu_key", nullable = false, length = 80)
    private String menuKey;

    @Column(name = "action", nullable = false, length = 30)
    private String action;

    @Column(name = "effect", nullable = false, length = 10)
    private String effect;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    /** 쓰는 행은 1, 삭제 표시한 행은 null. 쓰는 행끼리만 중복을 막는다. */
    @Setter(lombok.AccessLevel.NONE)
    @Column(name = "active_marker")
    private Integer activeMarker = 1;

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
        this.activeMarker = deleted ? null : 1;
    }
}
