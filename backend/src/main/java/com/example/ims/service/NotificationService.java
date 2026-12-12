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

/**
 * 실시간 SSE(Server-Sent Events) 및 영구 알림 관리 서비스.
 *
 * <p>[기능 정의]
 * 사용자/역할/회사별 알림 생성, 조회, 읽음/삭제 처리 및 SSE 기반 실시간 푸시·데이터 동기화 브로드캐스트를 제공한다.</p>
 *
 * <p>[주요 역할]
 * - 사용자별 SSE 연결 구독 관리(30분 타임아웃) 및 20초 주기 하트비트({@code ping}) 발송
 * - {@code NTF-YYYYMMDD-000} 규칙 기반 알림 생성 및 트랜잭션 커밋 후({@code afterCommit}) SSE 실시간 전송
 * - 다중 사용자 실시간 캐시 무효화를 위한 {@code data-updated} 도메인 브로드캐스트
 * - 알림 목록/미읽음 수 조회, 단건·일괄 읽음 처리 및 논리 삭제(Soft Delete)</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 알림 생성({@code createNotification})은 {@code REQUIRES_NEW} 전파 속성으로 분리하여 호출자 롤백과 무관하게 알림 보존
 * - 읽음 및 삭제 처리 시 수신자 본인/대상 역할/대상 회사/ADMIN 여부를 검증하여 IDOR 차단
 * - {@link CopyOnWriteArrayList}를 사용하여 SSE 연결 목록의 동시성 안전성 확보</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link NotificationRepository}, {@link UserRepository}, {@link SseEmitter}</p>
 */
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

    /**
     * 사용자 계정의 역할 및 회사 정보를 조회하여 SSE 알림 스트림을 구독한다.
     *
     * @param username 구독 요청 사용자 계정명
     * @return 생성된 {@link SseEmitter} (사용자가 없으면 {@code null})
     */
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

    /**
     * 지정된 사용자, 역할, 회사 정보로 SSE 알림 스트림을 생성 및 등록한다(유효시간 30분).
     *
     * @param username    사용자 계정명
     * @param role        정규화된 역할 문자열
     * @param companyName 소속 회사/제조사명
     * @return 초기 {@code connect} 이벤트가 전송된 {@link SseEmitter}
     */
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
     * 신규 알림을 생성하여 DB에 저장하고, 트랜잭션 커밋 직후 대상 SSE 클라이언트에 실시간 푸시한다.
     * ({@code NTF-YYYYMMDD-000} 일련번호 규칙 적용, 독립 트랜잭션 {@code REQUIRES_NEW})
     *
     * @param title             알림 제목
     * @param message           알림 본문
     * @param type              알림 유형
     * @param targetUsername    수신 대상 사용자명 (선택)
     * @param targetRole        수신 대상 역할 (선택)
     * @param targetCompanyName 수신 대상 회사명 (선택)
     * @param linkUrl           이동 링크 URL
     * @return 저장된 {@link Notification} 엔티티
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

    /**
     * 연결된 SSE 클라이언트 중 알림 수신 대상(사용자/역할/회사)에 해당하는 세션에 이벤트를 전송한다.
     *
     * @param notification 전송할 알림 엔티티
     */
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
     * CUD 작업 발생 시 연결된 모든 클라이언트에게 변경된 도메인 정보를 전파하여 캐시를 즉시 무효화하도록 유도한다.
     *
     * @param domain 변경된 도메인 식별자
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
     * 특정 사용자 대상 최근 3개월 활성 알림 목록을 최대 {@code limit}건 조회한다.
     *
     * @param username 사용자 계정명
     * @param limit    최대 조회 건수
     * @return 활성 알림 목록
     */
    @Transactional(readOnly = true)
    public List<Notification> getNotificationsForUser(String username, int limit) {
        return getNotificationsForUser(username, limit, null, null, false);
    }

    /**
     * 특정 사용자 대상 활성 알림 목록을 기간 또는 전체 포함 옵션에 따라 조회한다.
     *
     * @param username   사용자 계정명
     * @param limit      최대 조회 건수
     * @param startDate  조회 시작일(yyyy-MM-dd, 선택)
     * @param endDate    조회 종료일(yyyy-MM-dd, 선택)
     * @param includeAll {@code true}이면 기간 제한 없이 전체 활성 알림 조회
     * @return 활성 알림 목록
     */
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
     * 특정 사용자의 읽지 않은 활성 알림 총 건수를 조회한다.
     *
     * @param username 사용자 계정명
     * @return 미읽음 알림 건수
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
     * 단일 알림에 대해 수신 권한을 검증한 뒤 읽음 처리한다.
     *
     * @param id       알림 ID
     * @param username 요청 사용자 계정명
     * @throws IllegalArgumentException 알림을 찾을 수 없는 경우
     * @throws UsernameNotFoundException 사용자를 찾을 수 없는 경우
     * @throws org.springframework.security.access.AccessDeniedException 읽음 권한이 없는 경우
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
     * 사용자의 모든 활성 미읽음 알림(최대 1,000건)을 일괄 읽음 처리한다.
     *
     * @param username 사용자 계정명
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
     * 선택된 다건의 알림 중 권한이 있는 항목을 일괄 읽음 처리한다.
     *
     * @param ids      알림 ID 목록
     * @param username 요청 사용자 계정명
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
     * 선택된 다건의 알림 중 권한이 있는 항목을 일괄 논리 삭제(Soft Delete)한다.
     *
     * @param ids      알림 ID 목록
     * @param username 요청 사용자 계정명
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
     * 단일 알림에 대해 삭제 권한을 검증한 뒤 논리 삭제(Soft Delete)한다.
     *
     * @param id       알림 ID
     * @param username 요청 사용자 계정명
     * @throws IllegalArgumentException 알림을 찾을 수 없는 경우
     * @throws org.springframework.security.access.AccessDeniedException 삭제 권한이 없는 경우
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
     * SSE HTTP/2 연결 유지용 하트비트 주기 발송 (20초 주기).
     * Hugging Face, Cloudflare 등 리버스 프록시의 타임아웃 및 {@code net::ERR_HTTP2_PROTOCOL_ERROR}를 방지한다.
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
