package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "bug_reports")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class BugReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String reporterUsername;

    private String reporterName;

    @Column(nullable = false)
    private String screenName;

    @Column(length = 1000)
    private String url;

    @Column(columnDefinition = "TEXT")
    private String steps;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    @Column(columnDefinition = "TEXT")
    private String serverError;

    @Builder.Default
    private String status = "OPEN"; // OPEN, IN_PROGRESS, RESOLVED, CLOSED

    @Builder.Default
    private String errorCategory = "UNKNOWN"; // NETWORK, RUNTIME, PROMISE, API_500, RENDER, UNKNOWN

    private String severity; // LOW, MEDIUM, HIGH, CRITICAL

    @Builder.Default
    private Integer occurrenceCount = 1;

    @Builder.Default
    @Column(name = "report_type", length = 20, nullable = false)
    private String reportType = "BUG"; // BUG, FEEDBACK

    @Builder.Default
    @Column(name = "environment", length = 20)
    private String environment = "PROD"; // LOCAL, PROD

    @Column(name = "screenshot_path", length = 500)
    private String screenshotPath;

    @Builder.Default
    @Column(name = "is_read", columnDefinition = "boolean default false")
    private Boolean isRead = false;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @org.springframework.data.annotation.CreatedDate
    private LocalDateTime createdAt;

    @org.springframework.data.annotation.LastModifiedDate
    private LocalDateTime updatedAt;

    public boolean isRead() {
        return Boolean.TRUE.equals(this.isRead);
    }

    public void setRead(boolean read) {
        this.isRead = read;
    }
}
