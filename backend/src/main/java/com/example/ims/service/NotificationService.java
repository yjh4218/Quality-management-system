package com.example.ims.service;

import com.example.ims.entity.Notification;
import com.example.ims.entity.User;
import com.example.ims.repository.NotificationRepository;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @lombok.Value
    public static class UserSseConnection {
        String username;
        String role;
        String companyName;
        SseEmitter emitter;
    }

    private final List<UserSseConnection> sseConnections = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe(String username) {
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return null;
        }
        String role = user.getRole() != null ? user.getRole() : "";
        if (!role.isEmpty() && !role.startsWith("ROLE_")) {
            role = "ROLE_" + role;
        }
        return subscribe(username, role, getEffectiveCompanyName(user));
    }

    public SseEmitter subscribe(String username, String role, String companyName) {
        // 30 minutes timeout
        SseEmitter emitter = new SseEmitter(1800000L);
        UserSseConnection connection = new UserSseConnection(username, role, companyName, emitter);
        sseConnections.add(connection);

        emitter.onCompletion(() -> sseConnections.remove(connection));
        emitter.onTimeout(() -> {
            sseConnections.remove(connection);
            try {
                emitter.complete();
            } catch (Exception e) {
                // Ignore
            }
        });
        emitter.onError((ex) -> {
            sseConnections.remove(connection);
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        });

        try {
            // Send initial ping event to establish connection successfully
            emitter.send(SseEmitter.event().name("connect").data("connected"));
        } catch (Exception e) {
            sseConnections.remove(connection);
        }

        return emitter;
    }

    /**
     * 알림 등록 (NTF-YYYYMMDD-000 일련번호 규칙 적용)
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public Notification createNotification(String title, String message, String type, 
                                           String targetUsername, String targetRole, 
                                           String targetCompanyName, String linkUrl) {
        String dateStr = LocalDate.now().toString().replace("-", "");
        Long seq = notificationRepository.getNextSequence();
        String notifNum = String.format("NTF-%s-%03d", dateStr, seq);

        Notification notification = Notification.builder()
                .notificationNumber(notifNum)
                .title(title)
                .message(message)
                .type(type)
                .targetUsername(targetUsername)
                .targetRole(targetRole)
                .targetCompanyName(targetCompanyName)
                .linkUrl(linkUrl)
                .isRead(false)
                .isDeleted(false)
                .build();

        log.info("[NOTIFICATION] Created notification: {} -> targetUser: {}, targetRole: {}", 
                notifNum, targetUsername, targetRole);
        
        Notification saved = notificationRepository.save(notification);

        // Transaction post-commit sync to send SSE event
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        sendNotificationToSse(saved);
                    }
                }
            );
        } else {
            sendNotificationToSse(saved);
        }

        return saved;
    }

    private void sendNotificationToSse(Notification notification) {
        for (UserSseConnection conn : sseConnections) {
            boolean shouldSend = false;
            
            // Check if notification matches target user constraints
            if (notification.getTargetUsername() != null) {
                if (notification.getTargetUsername().equals(conn.getUsername())) {
                    shouldSend = true;
                }
            } else if (notification.getTargetRole() != null) {
                if (notification.getTargetRole().equals(conn.getRole())) {
                    // Match manufacturer role company boundaries
                    if (notification.getTargetCompanyName() == null || 
                        notification.getTargetCompanyName().equalsIgnoreCase(conn.getCompanyName())) {
                        shouldSend = true;
                    }
                }
            } else if (notification.getTargetCompanyName() != null) {
                if (notification.getTargetCompanyName().equalsIgnoreCase(conn.getCompanyName())) {
                    shouldSend = true;
                }
            }

            if (shouldSend) {
                try {
                    conn.getEmitter().send(SseEmitter.event()
                        .name("notification")
                        .data(notification));
                    log.info("[SSE] Sent notification event to user: {}", conn.getUsername());
                } catch (Exception e) {
                    sseConnections.remove(conn);
                }
            }
        }
    }

    /**
     * 다중 사용자 실시간 데이터 동기화용 SSE 브로드캐스트.
     * CUD 작업 발생 시 연결된 모든 클라이언트에게 변경된 도메인 정보를 전파하여 캐시를 즉시 무효화하도록 유도합니다.
     */
    public void broadcastDataUpdate(String domain) {
        if (domain == null || domain.isBlank()) return;
        java.util.Map<String, Object> payload = java.util.Map.of(
            "domain", domain,
            "timestamp", System.currentTimeMillis()
        );
        for (UserSseConnection conn : sseConnections) {
            try {
                conn.getEmitter().send(SseEmitter.event()
                    .name("data-updated")
                    .data(payload));
            } catch (Exception e) {
                sseConnections.remove(conn);
            }
        }
        log.debug("[SSE] Broadcasted data-updated event for domain: {} to {} clients", domain, sseConnections.size());
    }

    /**
     * 특정 사용자 대상 알림 조회 (Paging/Limit 적용)
     */
    @Transactional(readOnly = true)
    public List<Notification> getNotificationsForUser(String username, int limit) {
        return getNotificationsForUser(username, limit, null, null, false);
    }

    @Transactional(readOnly = true)
    public List<Notification> getNotificationsForUser(String username, int limit, String startDate, String endDate, boolean includeAll) {
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return List.of();
        }

        List<String> roleList = getUserRoles(user);
        Pageable pageable = PageRequest.of(0, limit);
        if (includeAll) {
            return notificationRepository.findActiveNotificationsForUser(
                    username, roleList, getEffectiveCompanyName(user), pageable
            );
        }

        LocalDate today = LocalDate.now();
        LocalDateTime startDt = today.minusMonths(3).atStartOfDay();
        LocalDateTime endDt = today.atTime(23, 59, 59, 999999999);
        boolean hasStart = startDate != null && !startDate.trim().isEmpty();
        boolean hasEnd = endDate != null && !endDate.trim().isEmpty();
        if (hasStart || hasEnd) {
            startDt = LocalDateTime.of(1900, 1, 1, 0, 0, 0);
            endDt = LocalDateTime.of(2999, 12, 31, 23, 59, 59);
            try {
                if (hasStart) startDt = LocalDate.parse(startDate.trim()).atStartOfDay();
                if (hasEnd) endDt = LocalDate.parse(endDate.trim()).atTime(23, 59, 59, 999999999);
            } catch (Exception ignored) {
            }
        }

        return notificationRepository.findActiveNotificationsForUserInRange(
                username, roleList, getEffectiveCompanyName(user), startDt, endDt, pageable
        );
    }

    /**
     * 특정 사용자 대상 읽지 않은 알림 수 계산
     */
    @Transactional(readOnly = true)
    public long getUnreadCountForUser(String username) {
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return 0;
        }

        List<String> roleList = getUserRoles(user);
        return notificationRepository.countUnreadNotificationsForUser(
                username, roleList, getEffectiveCompanyName(user)
        );
    }

    /**
     * 단일 알림 읽음 처리
     */
    @Transactional
    public void markAsRead(Long id, String username) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found with id: " + id));

        // 인가 검증: 수신자가 본인인지 혹은 본인의 역할/회사에 속하는지 체크
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        
        boolean isAuthorized = false;
        if (username.equals(notification.getTargetUsername())) {
            isAuthorized = true;
        } else if (notification.getTargetRole() != null) {
            List<String> roleList = getUserRoles(user);
            if (roleList.contains(notification.getTargetRole())) {
                isAuthorized = true;
            }
        } else if (notification.getTargetCompanyName() != null) {
            if (notification.getTargetCompanyName().equalsIgnoreCase(getEffectiveCompanyName(user))) {
                isAuthorized = true;
            }
        }

        if (!isAuthorized && !getUserRoles(user).contains("ROLE_ADMIN")) {
            throw new org.springframework.security.access.AccessDeniedException("알림을 읽을 권한이 없습니다.");
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now());
            notificationRepository.save(notification);
            log.info("[NOTIFICATION] Marked notification as read: {}", notification.getNotificationNumber());
        }
    }

    /**
     * 사용자의 모든 활성 알림 읽음 처리
     */
    @Transactional
    public void markAllAsRead(String username) {
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            return;
        }

        List<String> roleList = getUserRoles(user);
        List<Notification> unreadList = notificationRepository.findActiveNotificationsForUser(
                username, roleList, getEffectiveCompanyName(user), PageRequest.of(0, 1000)
        );

        LocalDateTime now = LocalDateTime.now();
        boolean updated = false;
        for (Notification n : unreadList) {
            if (!n.isRead()) {
                n.setRead(true);
                n.setReadAt(now);
                updated = true;
            }
        }
        if (updated) {
            notificationRepository.saveAll(unreadList);
            log.info("[NOTIFICATION] Marked all notifications as read for user: {}", username);
        }
    }

    /**
     * 알림 다건 일괄 읽음 처리 (선택 읽음)
     */
    @Transactional
    public void markAsReadBatch(List<Long> ids, String username) {
        if (ids == null || ids.isEmpty() || username == null) return;
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) return;

        List<String> roleList = getUserRoles(user);
        boolean isAdmin = roleList.contains("ROLE_ADMIN");

        List<Notification> targetList = notificationRepository.findAllById(ids);
        LocalDateTime now = LocalDateTime.now();
        List<Notification> toSave = new ArrayList<>();

        for (Notification n : targetList) {
            if (n.isDeleted() || n.isRead()) continue;
            boolean isAuthorized = isAdmin
                    || username.equals(n.getTargetUsername())
                    || (n.getTargetRole() != null && roleList.contains(n.getTargetRole()))
                    || (n.getTargetCompanyName() != null && n.getTargetCompanyName().equals(user.getCompanyName()));
            if (isAuthorized) {
                n.setRead(true);
                n.setReadAt(now);
                toSave.add(n);
            }
        }

        if (!toSave.isEmpty()) {
            notificationRepository.saveAll(toSave);
            log.info("[NOTIFICATION] Batch marked {} notifications as read by {}", toSave.size(), username);
        }
    }

    /**
     * 알림 다건 일괄 삭제 (선택 삭제)
     */
    @Transactional
    public void deleteNotificationsBatch(List<Long> ids, String username) {
        if (ids == null || ids.isEmpty() || username == null) return;
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) return;

        List<String> roleList = getUserRoles(user);
        boolean isAdmin = roleList.contains("ROLE_ADMIN");

        List<Notification> targetList = notificationRepository.findAllById(ids);
        List<Notification> toSave = new ArrayList<>();

        for (Notification n : targetList) {
            if (n.isDeleted()) continue;
            boolean isAuthorized = isAdmin
                    || username.equals(n.getTargetUsername())
                    || (n.getTargetRole() != null && roleList.contains(n.getTargetRole()))
                    || (n.getTargetCompanyName() != null && n.getTargetCompanyName().equals(user.getCompanyName()));
            if (isAuthorized) {
                n.setDeleted(true);
                toSave.add(n);
            }
        }

        if (!toSave.isEmpty()) {
            notificationRepository.saveAll(toSave);
            log.info("[NOTIFICATION] Batch soft deleted {} notifications by {}", toSave.size(), username);
        }
    }

    /**
     * 알림 Soft Delete
     */
    @Transactional
    public void deleteNotification(Long id, String username) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found with id: " + id));

        if (username != null) {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user != null) {
                List<String> roleList = getUserRoles(user);
                boolean isAdmin = roleList.contains("ROLE_ADMIN");
                boolean isAuthorized = isAdmin
                        || username.equals(notification.getTargetUsername())
                        || (notification.getTargetRole() != null && roleList.contains(notification.getTargetRole()))
                        || (notification.getTargetCompanyName() != null && notification.getTargetCompanyName().equalsIgnoreCase(getEffectiveCompanyName(user)));
                if (!isAuthorized) {
                    log.warn("[SECURITY] User '{}' unauthorized attempt to delete notification {}", username, id);
                    throw new org.springframework.security.access.AccessDeniedException("알림 삭제 권한이 없습니다.");
                }
            }
        }

        notification.setDeleted(true);
        notificationRepository.save(notification);
        log.info("[NOTIFICATION] Soft deleted notification: {} by {}", notification.getNotificationNumber(), username);
    }

    
    private String getEffectiveCompanyName(User user) {
        if (user == null) return null;
        if (user.getManufacturer() != null) {
            return user.getManufacturer().getName();
        }
        return user.getCompanyName();
    }

    private List<String> getUserRoles(User user) {
        if (user.getRole() == null) {
            return List.of();
        }
        return Arrays.stream(user.getRole().split(","))
                .map(String::trim)
                .map(r -> r.startsWith("ROLE_") ? r : "ROLE_" + r)
                .collect(Collectors.toList());
    }

    /**
     * SSE HTTP/2 연결 유지용 하트비트 주기 발송 (20초 주기)
     * Hugging Face, Cloudflare 등 리버스 프록시의 타임아웃 및 net::ERR_HTTP2_PROTOCOL_ERROR 방지
     */
    @org.springframework.scheduling.annotation.Scheduled(fixedRate = 20000)
    public void sendHeartbeat() {
        if (sseConnections.isEmpty()) return;
        List<UserSseConnection> deadConnections = new java.util.ArrayList<>();
        for (UserSseConnection conn : sseConnections) {
            try {
                conn.getEmitter().send(SseEmitter.event().name("ping").data("keepalive"));
            } catch (Exception e) {
                deadConnections.add(conn);
                try {
                    conn.getEmitter().complete();
                } catch (Exception ignored) {
                }
            }
        }
        if (!deadConnections.isEmpty()) {
            sseConnections.removeAll(deadConnections);
        }
    }

    private static class UsernameNotFoundException extends RuntimeException {
        public UsernameNotFoundException(String msg) {
            super(msg);
        }
    }
}
