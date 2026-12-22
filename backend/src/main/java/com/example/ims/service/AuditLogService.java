package com.example.ims.service;

import com.example.ims.entity.AuditLog;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.AuditLogRepository;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.entity.Product;
import com.example.ims.entity.Claim;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.WmsInboundRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 시스템 전역의 엔티티 변경 이력 및 감사 추적(AuditLog)을 기록·검색·보존하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * ISO 13485 / 21 CFR Part 11 감사 추적 요건에 맞추어 해시 무결성이 포함된 변경 이력을 저장하고,
 * 도메인 변경 시 실시간 캐시 무효화(SSE) 및 장기 아카이빙을 처리합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>{@link EntityChangeEvent} 트랜잭션 커밋 후({@code AFTER_COMMIT}) 감사 로그 적재 및 SSE 브로드캐스트</li>
 *   <li>독립 트랜잭션({@code REQUIRES_NEW}) 기반 변경 이력 및 해시값({@code recordHash}) 저장</li>
 *   <li>대용량 필드 제외 경량 JSON 직렬화({@link #toCompactJson(Object)})</li>
 *   <li>감사 로그 페이징/조건 검색 및 6개월 경과 로그 아카이브 테이블 복제</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>업무 트랜잭션 커밋 직전에 동기 기록(업무와 원자적으로 커밋)</li>
 *   <li>{@code log(...)}는 {@code Propagation.REQUIRES_NEW}를 사용하여 호출자 트랜잭션 롤백과 무관하게 감사 기록 가능</li>
 *   <li>GMP 규정상 스냅샷 직접 덮어쓰기 복원({@code restoreFromLog}) 및 메인 테이블 물리 삭제 금지</li>
 *   <li>페이지 뷰 기록({@code logPageView})은 {@code @Async("auditExecutor")}로 분리</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link AuditLogRepository}, {@link AccessLogService}, {@link NotificationService}, {@link ObjectMapper}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final ProductRepository productRepository;
    private final ClaimRepository claimRepository;
    private final WmsInboundRepository wmsInboundRepository;
    private final ProductionAuditRepository productionAuditRepository;
    private final ObjectMapper objectMapper;
    private final AccessLogService accessLogService;
    private final NotificationService notificationService;
    
    // 순환 참조 방지를 위해 서비스 대신 레포지토리 직접 사용 또는 이벤트 핸들링만 수행
    // productService, claimService, wmsService는 더 이상 직접 참조하지 않음

    /**
     * 트랜잭션 커밋 완료 후 {@link EntityChangeEvent}를 수신하여 감사 로그를 기록하고 SSE 캐시 무효화를 전파합니다.
     *
     * @param event 엔티티 변경 이벤트
     */
    // 감사 로그는 업무 트랜잭션 안(커밋 직전)에서 기록해, 업무와 함께 커밋되거나 함께 취소되게 한다.
    @org.springframework.context.event.EventListener
    public void handleEntityChangeEvent(EntityChangeEvent event) {
        log.debug("[AUDIT] Event received: {} on {} (ID: {})", event.getAction(), event.getEntityType(), event.getEntityId());
        appendOnCommit(() -> write(
                event.getEntityType(),
                event.getEntityId(),
                event.getAction(),
                event.getModifier(),
                event.getModifierId(),
                event.getModifierUsername(),
                event.getModifierName(),
                event.getModifierCompany(),
                event.getDescription(),
                jsonOf(event.getOldEntity()),
                jsonOf(event.getNewEntity()),
                event.getChangeDetail()
        ));
    }

    @org.springframework.transaction.event.TransactionalEventListener(phase = org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void broadcastEntityChange(EntityChangeEvent event) {
        // [SWR 실시간 동기화] DB 커밋 완료 후 연결된 모든 클라이언트에게 도메인 캐시 무효화 브로드캐스트
        try {
            String domain = resolveApiDomain(event.getEntityType());
            if (domain != null && notificationService != null) {
                notificationService.broadcastDataUpdate(domain);
            }
        } catch (Exception e) {
            log.warn("[SSE] Failed to broadcast data-updated event: {}", e.getMessage());
        }
    }

    /**
     * 엔티티 유형명을 클라이언트 SWR 캐시 무효화용 API 도메인 경로로 매핑합니다.
     *
     * @param entityType 엔티티 유형 문자열
     * @return 매핑된 API 도메인 경로 (null 입력 시 {@code null})
     */
    private String resolveApiDomain(String entityType) {
        if (entityType == null) return null;
        switch (entityType.toUpperCase()) {
            case "PRODUCT": return "/api/products";
            case "CLAIM": return "/api/claims";
            case "WMSINBOUND":
            case "INBOUND":
            case "QUALITYREPORT": return "/api/quality/inbound";
            case "PRODUCTIONAUDIT": return "/api/production-audits";
            case "MANUFACTURERAUDIT": return "/api/manufacturer-audits";
            case "ROLE": return "/api/admin/roles";
            case "MATERIAL":
            case "MASTERDATA": return "/api/admin/master-data/materials";
            case "BOMCATEGORY": return "/api/admin/master-data/bom-categories";
            case "ANNOUNCEMENT": return "/api/announcements";
            case "SALESCHANNEL": return "/api/admin/master-data/sales-channels";
            case "SYSTEMSETTING": return "/api/system-settings";
            default: return "/api/" + entityType.toLowerCase();
        }
    }

    /**
     * 무결성 해시가 포함된 감사 로그를 저장합니다. 트랜잭션 안에서 부르면 함께 커밋됩니다.
     *
     * @param entityType       엔티티 유형
     * @param entityId         엔티티 ID
     * @param action           수행 액션 (CREATE, UPDATE, DELETE 등)
     * @param modifier         수정자 표시 문자열
     * @param modifierId       수정자 사용자 ID
     * @param modifierUsername 수정자 계정명
     * @param modifierName     수정자 이름
     * @param modifierCompany  수정자 소속 회사
     * @param description      변경 요약 설명
     * @param oldValue         변경 전 값(JSON/문자열)
     * @param newValue         변경 후 값(JSON/문자열)
     * @param changeDetail     세부 변경 내역
     */
    private static final java.util.concurrent.locks.ReentrantLock CHAIN_LOCK = new java.util.concurrent.locks.ReentrantLock(true);

    private static final long CHAIN_ADVISORY_KEY = 7_160_501L;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @org.springframework.beans.factory.annotation.Value("${APP_AUDIT_HMAC_KEY:}")
    private String auditHmacKey;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.core.env.Environment environment;

    /** 이 ID 이상의 감사로그는 반드시 체인에 속해야 한다. 0 이면 미설정. */
    @org.springframework.beans.factory.annotation.Value("${app.audit.chain-start-id:${APP_AUDIT_CHAIN_START_ID:0}}")
    private long chainStartId;

    /** 운영에서는 감사로그 HMAC 키가 없으면 기동을 중단한다. */
    @jakarta.annotation.PostConstruct
    void requireAuditKeyInProd() {
        if (environment.acceptsProfiles(org.springframework.core.env.Profiles.of("prod"))
                && (auditHmacKey == null || auditHmacKey.isBlank())) {
            throw new IllegalStateException("prod 환경에서는 APP_AUDIT_HMAC_KEY 환경변수 설정이 필수입니다.");
        }
    }

    public void log(String entityType, Long entityId, String action, String modifier, 
            Long modifierId, String modifierUsername, String modifierName, String modifierCompany,
            String description, String oldValue, String newValue, String changeDetail) {
        appendOnCommit(() -> write(entityType, entityId, action, modifier, modifierId, modifierUsername, modifierName,
                modifierCompany, description, oldValue, newValue, changeDetail));
    }

    /** 호출 전에 {@link #appendOnCommit}이 잠금과 트랜잭션을 준비해야 한다. */
    private void write(String entityType, Long entityId, String action, String modifier, 
            Long modifierId, String modifierUsername, String modifierName, String modifierCompany,
            String description, String oldValue, String newValue, String changeDetail) {
        lockChainAcrossInstances();
            LocalDateTime now = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
            String prevHash = auditLogRepository.findTopByOrderByIdDesc()
                    .map(AuditLog::getRecordHash)
                    .orElse("GENESIS");
            String hash = AuditLog.calculateHmacChain(
                    auditHmacKey, prevHash,
                    entityType != null ? entityType : "GENERAL",
                    entityId != null ? entityId : 0L,
                    action, modifier, now, description, oldValue, newValue);

            AuditLog auditLog = AuditLog.builder()
                    .entityType(entityType != null ? entityType : "GENERAL")
                    .entityId(entityId != null ? entityId : 0L)
                    .action(action)
                    .modifier(modifier)
                    .modifierId(modifierId)
                    .modifierUsername(modifierUsername)
                    .modifierName(modifierName)
                    .modifierCompany(modifierCompany)
                    .description(description)
                    .oldValue(oldValue)
                    .newValue(newValue)
                    .changeDetail(changeDetail)
                    .modifiedAt(now)
                    .prevHash(prevHash)
                    .recordHash(hash)
                    .build();
            auditLogRepository.saveAndFlush(auditLog);
    }

    private String jsonOf(Object value) {
        return (value instanceof String) ? (String) value : toCompactJson(value);
    }

    /**
     * 진행 중인 트랜잭션이 있으면 커밋 직전에 같은 트랜잭션(같은 DB 연결)에서 기록하고, 없으면 새 트랜잭션으로 기록한다.
     * 업무를 먼저 flush 하므로 제약 위반·버전 충돌로 취소되는 변경은 기록되지 않는다.
     * 체인 잠금은 커밋이 끝난 뒤에 풀린다.
     */
    private void appendOnCommit(Runnable append) {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()
                && org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()
                && !org.springframework.transaction.support.TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new ChainSync(append));
            return;
        }
        if (transactionManager == null) {
            append.run();
            return;
        }
        // 연결을 먼저 잡고(트랜잭션 시작) 그 안에서 잠근다. 순서가 반대면 연결 풀과 서로 기다린다.
        org.springframework.transaction.support.TransactionTemplate tx =
                new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(status -> appendOnCommit(append));
    }

    /**
     * 커밋 직전에 기록하고, 커밋 직후 가장 먼저 잠금을 푼다. 뒤이은 실시간 알림 전송이 느려도
     * 다른 감사 기록이 기다리지 않는다.
     */
    private final class ChainSync implements org.springframework.transaction.support.TransactionSynchronization,
            org.springframework.core.Ordered {
        private final Runnable append;
        private boolean locked;

        private ChainSync(Runnable append) {
            this.append = append;
        }

        @Override
        public int getOrder() {
            return HIGHEST_PRECEDENCE;
        }

        @Override
        public void beforeCommit(boolean readOnly) {
            flushBusinessChanges();
            CHAIN_LOCK.lock();
            locked = true;
            append.run();
        }

        @Override
        public void afterCommit() {
            unlock();
        }

        @Override
        public void afterCompletion(int status) {
            unlock();
        }

        private void unlock() {
            if (locked) {
                locked = false;
                CHAIN_LOCK.unlock();
            }
        }
    }

    /** flush 에서 난 오류도 커밋 때와 같은 Spring 예외로 바꿔, 기존 오류 처리가 그대로 동작하게 한다. */
    private void flushBusinessChanges() {
        if (entityManager == null) return;
        try {
            entityManager.flush();
        } catch (RuntimeException e) {
            RuntimeException translated = new org.springframework.orm.jpa.vendor.HibernateJpaDialect()
                    .translateExceptionIfPossible(e);
            throw translated != null ? translated : e;
        }
    }

    /** PostgreSQL 트랜잭션 잠금(커밋 때 자동 해제). H2 는 단일 인스턴스라 JVM 잠금으로 충분하다. */
    private void lockChainAcrossInstances() {
        if (jdbcTemplate == null) return;
        Boolean postgres = jdbcTemplate.execute((java.sql.Connection c) ->
                "PostgreSQL".equalsIgnoreCase(c.getMetaData().getDatabaseProductName()));
        if (Boolean.TRUE.equals(postgres)) {
            jdbcTemplate.query("SELECT pg_advisory_xact_lock(?)", rs -> {}, CHAIN_ADVISORY_KEY);
        }
    }

    /**
     * P2-5: 전체 감사 로그 HMAC 체인 무결성을 ID 오름차순으로 검증합니다.
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> verifyChain() {
        String expectedPrev = "GENESIS";
        int checked = 0;
        int legacySkipped = 0;
        long lastId = 0;
        java.util.List<AuditLog> page;
        while (!(page = auditLogRepository.findTop1000ByIdGreaterThanOrderByIdAsc(lastId)).isEmpty()) {
        for (AuditLog entry : page) {
            lastId = entry.getId();
            if (entityManager != null) entityManager.detach(entry);
            if (entry.getPrevHash() == null) {
                // 체인이 시작된 뒤에는 모든 행에 prev_hash 가 있어야 한다. 비어 있으면 변조다.
                if (checked > 0 || (chainStartId > 0 && entry.getId() >= chainStartId)) {
                    return java.util.Map.of(
                            "valid", false,
                            "totalChecked", checked,
                            "brokenAtId", entry.getId(),
                            "reason", "PREV_HASH_MISSING"
                    );
                }
                // 체인 도입 이전 레거시 행은 마지막 해시 기준점으로만 건너뜀
                expectedPrev = entry.getRecordHash() != null ? entry.getRecordHash() : "GENESIS";
                legacySkipped++;
                continue;
            }
            checked++;
            if (!expectedPrev.equals(entry.getPrevHash())) {
                return java.util.Map.of(
                        "valid", false,
                        "totalChecked", checked,
                        "brokenAtId", entry.getId(),
                        "reason", "PREV_HASH_MISMATCH"
                );
            }
            String recalculated = AuditLog.calculateHmacChain(
                    auditHmacKey, entry.getPrevHash(),
                    entry.getEntityType(), entry.getEntityId(),
                    entry.getAction(), entry.getModifier(),
                    entry.getModifiedAt(), entry.getDescription(),
                    entry.getOldValue(), entry.getNewValue());
            if (!recalculated.equals(entry.getRecordHash())) {
                return java.util.Map.of(
                        "valid", false,
                        "totalChecked", checked,
                        "brokenAtId", entry.getId(),
                        "reason", "RECORD_HASH_MISMATCH"
                );
            }
            expectedPrev = entry.getRecordHash();
        }
        }
        return java.util.Map.of(
                "valid", true,
                "totalChecked", checked,
                // 검증하지 못한 체인 도입 이전 행 수. 늘어나면 조사해야 한다.
                "legacySkipped", legacySkipped
        );
    }

    /**
     * [추가] 하위 호환성을 위한 오버로딩 메서드 (changeDetail 누락 대응)
     */
    public void log(String entityType, Long entityId, String action, String modifier, 
            Long modifierId, String modifierUsername, String modifierName, String modifierCompany,
            String description, String oldValue, String newValue) {
        log(entityType, entityId, action, modifier, modifierId, modifierUsername, modifierName, modifierCompany, 
            description, oldValue, newValue, null);
    }

    /**
     * [추가] 간편 액션 로그 기록용 헬퍼 메서드 (SecurityContext 자동 추출 포함)
     */
    public void logAction(String modifier, String action, String description, String changeDetail) {
        String effectiveModifier = modifier;
        if (effectiveModifier == null || effectiveModifier.isBlank() || "SYSTEM".equalsIgnoreCase(effectiveModifier)) {
            try {
                org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
                    effectiveModifier = auth.getName();
                }
            } catch (Exception e) {
                // Keep default
            }
        }
        if (effectiveModifier == null || effectiveModifier.isBlank()) {
            effectiveModifier = "SYSTEM";
        }
        String actor = effectiveModifier;
        log(action, null, action, actor, null, actor, actor, null, description, null, null, changeDetail);
    }

    /**
     * 객체 스냅샷을 경량 JSON으로 직렬화하여 감사 로그를 기록합니다.
     *
     * @param entityType       엔티티 유형
     * @param entityId         엔티티 ID
     * @param action           수행 액션
     * @param modifier         수정자 표시 문자열
     * @param modifierId       수정자 사용자 ID
     * @param modifierUsername 수정자 계정명
     * @param modifierName     수정자 이름
     * @param modifierCompany  수정자 소속 회사
     * @param description      변경 요약 설명
     * @param oldEntity        변경 전 객체 또는 문자열
     * @param newEntity        변경 후 객체 또는 문자열
     * @param changeDetail     세부 변경 내역
     */
    public void logEntityChange(String entityType, Long entityId, String action, String modifier,
            Long modifierId, String modifierUsername, String modifierName, String modifierCompany,
            String description, Object oldEntity, Object newEntity, String changeDetail) {
        String oldJson = jsonOf(oldEntity);
        String newJson = jsonOf(newEntity);

        log(entityType, entityId, action, modifier, modifierId, modifierUsername, modifierName,
                modifierCompany, description, oldJson, newJson, changeDetail);
    }

    /**
     * [추가] 하위 호환성을 위한 오버로딩 메서드 (changeDetail 누락 대응)
     */
    /**
     * 객체 스냅샷을 경량 JSON으로 직렬화하여 감사 로그를 기록합니다.
     *
     * @param entityType       엔티티 유형
     * @param entityId         엔티티 ID
     * @param action           수행 액션
     * @param modifier         수정자 표시 문자열
     * @param modifierId       수정자 사용자 ID
     * @param modifierUsername 수정자 계정명
     * @param modifierName     수정자 이름
     * @param modifierCompany  수정자 소속 회사
     * @param description      변경 요약 설명
     * @param oldEntity        변경 전 객체 또는 문자열
     * @param newEntity        변경 후 객체 또는 문자열
     * @param changeDetail     세부 변경 내역
     */
    public void logEntityChange(String entityType, Long entityId, String action, String modifier,
            Long modifierId, String modifierUsername, String modifierName, String modifierCompany,
            String description, Object oldEntity, Object newEntity) {
        logEntityChange(entityType, entityId, action, modifier, modifierId, modifierUsername, modifierName, modifierCompany, 
            description, oldEntity, newEntity, null);
    }

    /**
     * 용량을 많이 차지하는 필드를 제외하고 JSON으로 직렬화 (DB 최적화)
     * ObjectMapper를 매번 생성하지 않고 Bean을 재사용하여 성능 최적화
     */
    public String toCompactJson(Object obj) {
        if (obj == null) return "-";
        if (obj instanceof String) return (String) obj;
        try {
            // writeValueAsString을 사용하여 Hibernate6Module의 FORCE_LAZY_LOADING=false 동작을 유지
            // (convertValue 사용 시 Lazy 프록시 강제 초기화 및 N+1 SELECT 유발 방지)
            String rawJson = objectMapper.writeValueAsString(obj);
            com.fasterxml.jackson.databind.JsonNode rootNode = objectMapper.readTree(rawJson);
            if (rootNode.isObject()) {
                com.fasterxml.jackson.databind.node.ObjectNode objectNode = (com.fasterxml.jackson.databind.node.ObjectNode) rootNode;
                String[] excludeFields = {
                    "imagePath", "imagePaths", "certMsds", "certStandard", "certFunction", "certExpiry", 
                    "coaFileUrl", "coaFileUrlEng", "files", "productIngredients", 
                    "packagingCertificates", "packagingMaterial", "inboxInfo", "outboxInfo", "palletInfo",
                    "channels", "components"
                };
                for (String field : excludeFields) {
                    objectNode.remove(field);
                }
                return objectMapper.writeValueAsString(objectNode);
            }
            return rawJson;
        } catch (Exception e) {
            log.error("Serialization failed for audit log: {}", e.getMessage());
            return "{\"error\": \"Serialization failed\"}";
        }
    }

    /**
     * 전체 감사 로그를 페이징 조회합니다.
     *
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 감사 로그 목록
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<AuditLog> getAllLogs(org.springframework.data.domain.Pageable pageable) {
        return auditLogRepository.findAll(pageable);
    }

    /**
     * 엔티티 유형, 검색어, 날짜 범위 조건으로 시스템 변경 이력을 검색합니다.
     *
     * @param entityType 엔티티 유형 (ALL 또는 빈 값이면 전체)
     * @param search     검색 키워드
     * @param startDate  시작일(yyyy-MM-dd)
     * @param endDate    종료일(yyyy-MM-dd)
     * @param pageable   페이징 정보
     * @return 검색 결과 감사 로그 페이지
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<AuditLog> searchLogs(String entityType, String search, String startDate, String endDate, org.springframework.data.domain.Pageable pageable) {
        LocalDateTime start = null;
        LocalDateTime end = null;
        
        String processedType = (entityType == null || entityType.trim().isEmpty() || entityType.equals("ALL")) ? null : entityType;
        String processedSearch = (search != null && !search.trim().isEmpty()) ? "%" + search.trim().toLowerCase() + "%" : null;

        try {
            if (startDate != null && !startDate.trim().isEmpty()) start = java.time.LocalDate.parse(startDate).atStartOfDay();
            if (endDate != null && !endDate.trim().isEmpty()) end = java.time.LocalDate.parse(endDate).atTime(23, 59, 59);
        } catch (Exception e) {
            log.warn("Invalid date format in logs search");
        }
        
        // 시스템 변경 이력에서는 ACCESS와 VIEW를 제외하고 검색
        return auditLogRepository.searchDataLogs(processedType, processedSearch, start, end, pageable);
    }

    /**
     * [D-7 해결] 의료기기 GMP 및 21 CFR Part 11 데이터 무결성 요건에 따라
     * 불완전한 JSON 스냅샷으로 기존 엔티티를 직접 덮어쓰는 행위는 금지됩니다.
     * 모든 데이터 정정은 승인된 변경관리(Change Control) 및 개정(Revision) 이력 추적을 통해 이루어져야 합니다.
     */
    @Deprecated
    @Transactional
    public void restoreFromLog(Long logId, String modifier) {
        throw new UnsupportedOperationException(
                "의료기기 GMP 데이터 무결성 규정(ISO 13485 / 21 CFR Part 11)에 따라 스냅샷 직접 덮어쓰기 복원은 지원되지 않으며, 정식 변경관리 및 개정 승인 절차를 통해 수행해야 합니다.");
    }

    /**
     * 특정 엔티티의 변경 감사 이력을 최신순으로 조회합니다.
     *
     * @param entityType 엔티티 유형
     * @param entityId   엔티티 ID
     * @return 해당 엔티티의 감사 로그 목록
     */
    @Transactional(readOnly = true)
    public List<AuditLog> getLogsForEntity(String entityType, Long entityId) {
        return auditLogRepository.findByEntityTypeAndEntityIdOrderByModifiedAtDesc(entityType, entityId);
    }

    /**
     * 사용자의 시스템 접속(로그인/로그아웃) 기록을 남깁니다.
     */
    @Transactional
    public void logAccess(String username, String action) {
        // [수정] 사용자 접근 로그는 AccessLogService에서 관리하므로 AuditLog에서는 기록하지 않음
        log.info("[AUDIT] Access Log (Skipped in AuditLog): {} by {}", action, username);
    }

    /**
     * 사용자의 페이지 열람 기록을 AccessLogService에 비동기 저장합니다.
     * HTTP 응답 스레드 블로킹 방지를 위해 auditExecutor 기반 비동기 처리
     */
    @org.springframework.scheduling.annotation.Async("auditExecutor")
    @Transactional
    public void logPageView(String username, String pageKey, String pageTitle) {
        try {
            accessLogService.recordPageView(username, pageKey, pageTitle, LocalDateTime.now());
            log.debug("[AUDIT] Recorded Page View: {} ({}) by {}", pageTitle, pageKey, username);
        } catch (Exception e) {
            log.error("[AUDIT] Failed to record page view log: {}", e.getMessage());
        }
    }

    /**
     * 6개월 이상 된 오래된 로그를 별도 아카이브 테이블로 안전하게 복제 보존합니다.
     * (ISO 13485 / ISO 22716 감사추적 영구 보존 규정에 따라 메인 테이블 물리 삭제는 전면 폐지 - 결함 D-8 해결)
     */
    @Transactional
    public void archiveOldLogs() {
        LocalDateTime cutOffDate = LocalDateTime.now().minusMonths(6);
        log.info("[ARCHIVE] Starting archival of logs modified before {}", cutOffDate);
        
        try {
            int archivedCount = auditLogRepository.archiveOldLogs(cutOffDate);
            log.info("[ARCHIVE] Successfully copied {} logs to archive table (retaining originals in main table for regulatory audit trail).", archivedCount);
        } catch (Exception e) {
            log.error("[ARCHIVE] Archival process failed: {}", e.getMessage());
            throw e;
        }
    }
}
