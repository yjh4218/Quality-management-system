package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.CapaActionItemRepository;
import com.example.ims.repository.CapaRecordRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 시정 및 예방조치(CAPA) 워크플로우와 효과성 검증을 관리하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * ISO 13485 §8.5.2 및 21 CFR 820.100 규정에 따라 CAPA 발의, 5-Why/Fishbone 근본원인 분석,
 * 조치과제 관리·검증, 효과성 평가, 최종 종결 및 무효화까지 전 수명주기를 통제합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>6대 CAPA KPI 요약 집계 및 동적 다차원 검색/페이징</li>
 *   <li>신규 CAPA 등록(자동 채번 {@code CAPA-yyyyMM-001}) 및 상태 전이 관리</li>
 *   <li>근본원인 분석(5-Why, Fishbone 6M) 및 조치과제(Action Item) CRUD·완료 검증</li>
 *   <li>효과성 평가 및 규제 가드(미완료 과제/미평가 시 종결 차단) 기반 최종 종결</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)} 적용</li>
 *   <li>{@code generateCapaNumber()}는 {@code synchronized}로 동시 채번 경합 방어</li>
 *   <li>종결(CLOSED)/무효(VOID) 상태의 CAPA에 대한 원인분석·조치과제 수정/삭제 차단</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link CapaRecordRepository}, {@link CapaActionItemRepository}</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CapaService {

    private final CapaRecordRepository capaRepository;
    private final CapaActionItemRepository actionItemRepository;
    private final RecordCancellationService cancellationService;

    private static final String RECORD_TYPE = "CAPA";
    /** 종결 조건에서 처리 끝난 것으로 보는 조치과제 상태 */
    private static final java.util.List<String> SETTLED_ACTION_STATUSES = java.util.List.of("COMPLETED", "CANCELLED");

    /**
     * CAPA 6개 핵심 KPI 요약 지표를 조회합니다.
     *
     * @return CAPA KPI 요약 응답 DTO
     */
    @Transactional(readOnly = true)
    public CapaKpiResponse getKpiSummary() {
        CapaRecordRepository.CapaKpiProjection proj = capaRepository.getKpiSummary();
        long total = proj.getTotalCapas();
        long closedEffective = proj.getClosedEffectiveCapas();
        double rate = total > 0 ? Math.round((double) closedEffective / total * 1000.0) / 10.0 : 0.0;

        return CapaKpiResponse.builder()
                .totalCapas(total)
                .inProgressCapas(proj.getInProgressCapas())
                .pendingEffectivenessCapas(proj.getPendingEffectivenessCapas())
                .overdueCapas(proj.getOverdueCapas())
                .criticalOrHighRiskCapas(proj.getCriticalOrHighRiskCapas())
                .closedEffectiveCapas(closedEffective)
                .closureEffectivenessRate(rate)
                .build();
    }

    /**
     * 다차원 필터 조건으로 CAPA 목록을 페이징 검색합니다.
     *
     * @param keyword    검색 키워드(번호, 제목, 원인, 품목 등)
     * @param sourceType 발생 출처 유형
     * @param status     진행 상태
     * @param category   CAPA 분류
     * @param riskLevel  위험 등급
     * @param assignedTo 담당자
     * @param overdueOnly 기한 초과 건만 조회 여부
     * @param startDate  등록일 시작
     * @param endDate    등록일 종료
     * @param pageable   페이징 정보
     * @return 검색된 CAPA 응답 페이지
     */
    @Transactional(readOnly = true)
    public Page<CapaResponse> searchCapas(
            String keyword,
            CapaSourceType sourceType,
            CapaStatus status,
            CapaCategory category,
            CapaRiskLevel riskLevel,
            String assignedTo,
            Boolean overdueOnly,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable) {

        Specification<CapaRecord> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null && !keyword.trim().isEmpty()) {
                String pattern = "%" + keyword.trim() + "%";
                predicates.add(cb.or(
                        cb.like(root.get("capaNumber"), pattern),
                        cb.like(root.get("title"), pattern),
                        cb.like(root.get("problemDescription"), pattern),
                        cb.like(root.get("sourceNumber"), pattern),
                        cb.like(root.get("productName"), pattern),
                        cb.like(root.get("itemCode"), pattern)));
            }

            if (sourceType != null) {
                predicates.add(cb.equal(root.get("sourceType"), sourceType));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }

            if (riskLevel != null) {
                predicates.add(cb.equal(root.get("riskLevel"), riskLevel));
            }

            if (assignedTo != null && !assignedTo.trim().isEmpty()) {
                predicates.add(cb.equal(root.get("assignedTo"), assignedTo.trim()));
            }

            if (Boolean.TRUE.equals(overdueOnly)) {
                predicates.add(cb.and(
                        cb.notEqual(root.get("status"), CapaStatus.CLOSED),
                        cb.notEqual(root.get("status"), CapaStatus.VOID),
                        cb.lessThan(root.get("targetCompletionDate"), LocalDate.now())));
            }

            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startDate.atStartOfDay()));
            }

            if (endDate != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), endDate.plusDays(1).atStartOfDay()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return capaRepository.findAll(spec, pageable).map(CapaResponse::fromEntity);
    }

    /**
     * CAPA 단건 상세 정보를 조회합니다.
     *
     * @param id CAPA 레코드 ID
     * @return CAPA 응답 DTO
     * @throws IllegalArgumentException 존재하지 않는 CAPA ID인 경우
     */
    @Transactional(readOnly = true)
    public CapaResponse getCapaById(Long id) {
        CapaRecord record = capaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 CAPA 건입니다. ID: " + id));
        return CapaResponse.fromEntity(record);
    }

    /**
     * 신규 CAPA를 발의하여 초기 상태(INITIATED)로 등록합니다.
     *
     * @param req      CAPA 생성 요청 DTO
     * @param username 등록자 계정명
     * @return 생성된 CAPA 응답 DTO
     */
    @Transactional
    public CapaResponse createCapa(CapaCreateRequest req, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        String capaNum = generateCapaNumber();

        CapaRecord record = CapaRecord.builder()
                .capaNumber(capaNum)
                .title(req.getTitle())
                .sourceType(req.getSourceType())
                .sourceId(req.getSourceId())
                .sourceNumber(req.getSourceNumber())
                .sourceDescription(req.getSourceDescription())
                .category(req.getCategory())
                .riskLevel(req.getRiskLevel())
                .status(CapaStatus.INITIATED)
                .problemDescription(req.getProblemDescription())
                .containmentAction(req.getContainmentAction())
                .containmentDate(req.getContainmentDate())
                .containmentResponsible(req.getContainmentResponsible())
                .itemCode(req.getItemCode())
                .productName(req.getProductName())
                .lotNumber(req.getLotNumber())
                .isLotUnknown(Boolean.TRUE.equals(req.getIsLotUnknown()))
                .assignedTo(req.getAssignedTo())
                .targetCompletionDate(req.getTargetCompletionDate())
                .effectivenessCriteria(req.getEffectivenessCriteria())
                .effectivenessTargetDate(req.getEffectivenessTargetDate())
                .effectivenessResult(EffectivenessResult.NOT_EVALUATED)
                .createdBy(actor)
                .updatedBy(actor)
                .build();

        CapaRecord saved = capaRepository.save(record);
        log.info(">>>> [CAPA-INIT] Created new CAPA: {} by {}", saved.getCapaNumber(), actor);
        return CapaResponse.fromEntity(saved);
    }

    /**
     * CAPA 근본원인 분석(5-Why 및 Fishbone 6M) 내역을 기록합니다.
     *
     * @param id       CAPA 레코드 ID
     * @param req      근본원인 분석 요청 DTO
     * @param username 작업자 계정명
     * @return 갱신된 CAPA 응답 DTO
     */
    @Transactional
    public CapaResponse recordRootCause(Long id, CapaRootCauseRequest req, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        CapaRecord record = capaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 CAPA 건입니다. ID: " + id));

        if (record.getStatus() == CapaStatus.CLOSED || record.getStatus() == CapaStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 CAPA는 원인분석을 수정할 수 없습니다.");
        }

        record.setRootCauseAnalysis(req.getRootCauseAnalysis());
        record.setWhy1(req.getWhy1());
        record.setWhy2(req.getWhy2());
        record.setWhy3(req.getWhy3());
        record.setWhy4(req.getWhy4());
        record.setWhy5(req.getWhy5());
        record.setFishboneMan(req.getFishboneMan());
        record.setFishboneMachine(req.getFishboneMachine());
        record.setFishboneMaterial(req.getFishboneMaterial());
        record.setFishboneMethod(req.getFishboneMethod());
        record.setFishboneMeasurement(req.getFishboneMeasurement());
        record.setFishboneEnvironment(req.getFishboneEnvironment());
        record.setUpdatedBy(actor);

        if (record.getStatus() == CapaStatus.INITIATED) {
            record.setStatus(CapaStatus.UNDER_INVESTIGATION);
        }

        return CapaResponse.fromEntity(record);
    }

    /**
     * CAPA에 후속 시정/예방 조치과제를 추가합니다.
     *
     * @param id       CAPA 레코드 ID
     * @param req      조치과제 요청 DTO
     * @param username 작업자 계정명
     * @return 생성된 조치과제 응답 DTO
     */
    @Transactional
    public CapaActionItemResponse addActionItem(Long id, CapaActionItemRequest req, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        CapaRecord record = capaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 CAPA 건입니다. ID: " + id));

        if (record.getStatus() == CapaStatus.CLOSED || record.getStatus() == CapaStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 CAPA에는 조치과제를 추가할 수 없습니다.");
        }

        CapaActionItem item = CapaActionItem.builder()
                .capaRecord(record)
                .actionType(req.getActionType())
                .title(req.getTitle())
                .description(req.getDescription())
                .assignedTo(req.getAssignedTo())
                .targetDate(req.getTargetDate())
                .status("PENDING")
                .createdBy(actor)
                .updatedBy(actor)
                .build();

        record.addActionItem(item);
        if (record.getStatus() == CapaStatus.INITIATED || record.getStatus() == CapaStatus.UNDER_INVESTIGATION) {
            record.setStatus(CapaStatus.ACTION_PLANNING);
        }

        CapaActionItem saved = actionItemRepository.save(item);
        record.setUpdatedBy(actor);
        return CapaActionItemResponse.fromEntity(saved);
    }

    /**
     * 기존 CAPA 조치과제의 내용 및 진행 상태를 수정합니다.
     *
     * @param itemId   조치과제 ID
     * @param req      조치과제 수정 요청 DTO
     * @param username 작업자 계정명
     * @return 수정된 조치과제 응답 DTO
     */
    @Transactional
    public CapaActionItemResponse updateActionItem(Long itemId, CapaActionItemRequest req, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        CapaActionItem item = actionItemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 조치과제입니다. ID: " + itemId));

        CapaRecord parent = item.getCapaRecord();
        if (parent != null && (parent.getStatus() == CapaStatus.CLOSED || parent.getStatus() == CapaStatus.VOID)) {
            throw new IllegalStateException("종결되었거나 무효화된 CAPA의 조치과제는 수정할 수 없습니다.");
        }

        cancellationService.requireNoPendingItem(RECORD_TYPE, item.getCapaRecord().getId(), itemId);
        if ("CANCELLED".equalsIgnoreCase(item.getStatus()) || "CANCELLED".equalsIgnoreCase(req.getStatus())) {
            throw new IllegalStateException("조치과제 취소는 사유를 입력하는 취소 기능으로만 할 수 있고, 취소된 과제는 수정할 수 없습니다.");
        }

        item.setActionType(req.getActionType());
        item.setTitle(req.getTitle());
        item.setDescription(req.getDescription());
        item.setAssignedTo(req.getAssignedTo());
        item.setTargetDate(req.getTargetDate());
        if (req.getStatus() != null) {
            item.setStatus(req.getStatus());
            if ("COMPLETED".equalsIgnoreCase(req.getStatus()) && item.getCompletionDate() == null) {
                item.setCompletionDate(req.getCompletionDate() != null ? req.getCompletionDate() : LocalDate.now());
            }
        }
        item.setCompletionNotes(req.getCompletionNotes());
        item.setUpdatedBy(actor);

        // 부모 CAPA 상태 연동 (모든 조치가 등록되어 진행 중일 때 IMPLEMENTATION 전환)
        if (parent != null && parent.getStatus() == CapaStatus.ACTION_PLANNING) {
            parent.setStatus(CapaStatus.IMPLEMENTATION);
            parent.setUpdatedBy(actor);
        }

        return CapaActionItemResponse.fromEntity(item);
    }

    /**
     * 조치과제의 완료 및 검증 결과를 기록합니다.
     *
     * @param itemId     조치과제 ID
     * @param verifiedBy 검증자명
     * @param notes      검증 소견
     * @param username   작업자 계정명
     * @return 검증 완료된 조치과제 응답 DTO
     */
    @Transactional
    public CapaActionItemResponse verifyActionItem(Long itemId, String verifiedBy, String notes, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        CapaActionItem item = actionItemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 조치과제입니다. ID: " + itemId));

        CapaRecord parent = item.getCapaRecord();
        if (parent != null && (parent.getStatus() == CapaStatus.CLOSED || parent.getStatus() == CapaStatus.VOID)) {
            throw new IllegalStateException("종결되었거나 무효화된 CAPA의 조치과제는 검증할 수 없습니다.");
        }

        cancellationService.requireNoPendingItem(RECORD_TYPE, item.getCapaRecord().getId(), itemId);
        if ("CANCELLED".equalsIgnoreCase(item.getStatus())) {
            throw new IllegalStateException("취소된 조치과제는 검증할 수 없습니다.");
        }

        item.setStatus("COMPLETED");
        if (item.getCompletionDate() == null) {
            item.setCompletionDate(LocalDate.now());
        }
        item.setVerifiedBy(verifiedBy != null ? verifiedBy : actor);
        item.setVerifiedAt(LocalDateTime.now());
        item.setVerificationNotes(notes);
        item.setUpdatedBy(actor);

        return CapaActionItemResponse.fromEntity(item);
    }

    /** 조치과제는 지우지 않고 취소 상태로 남긴다. */
    @Transactional
    public RecordCancellationRequest requestActionItemCancel(Long itemId, String reason, String username) {
        CapaActionItem item = actionItemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 조치과제입니다. ID: " + itemId));

        CapaRecord parent = item.getCapaRecord();
        if (parent.getStatus() == CapaStatus.CLOSED || parent.getStatus() == CapaStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 CAPA의 조치과제는 취소할 수 없습니다.");
        }
        if ("CANCELLED".equalsIgnoreCase(item.getStatus())) {
            throw new IllegalStateException("이미 취소된 조치과제입니다.");
        }

        return cancellationService.requestItem(RECORD_TYPE, parent.getId(), itemId, item.getStatus(), reason, username);
    }

    /**
     * CAPA 조치에 대한 효과성 검증(Effectiveness Review) 결과를 기록합니다.
     *
     * @param id       CAPA 레코드 ID
     * @param req      효과성 평가 요청 DTO
     * @param username 평가자 계정명
     * @return 갱신된 CAPA 응답 DTO
     */
    @Transactional
    public CapaResponse evaluateEffectiveness(Long id, CapaEffectivenessRequest req, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        CapaRecord record = capaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 CAPA 건입니다. ID: " + id));

        if (record.getStatus() == CapaStatus.CLOSED || record.getStatus() == CapaStatus.VOID) {
            throw new IllegalStateException("이미 종결되었거나 무효화된 CAPA입니다.");
        }

        // 효과성 검증 전 조치과제 완료 여부 확인
        long pendingActions = actionItemRepository.countByCapaRecordIdAndStatusNotIn(id, SETTLED_ACTION_STATUSES);
        if (pendingActions > 0) {
            log.warn(">>>> [CAPA-EFF-WARN] Action items not fully completed yet ({} pending) for CAPA: {}",
                    pendingActions, record.getCapaNumber());
        }

        record.setEffectivenessResult(req.getEffectivenessResult());
        record.setEffectivenessEvidence(req.getEffectivenessEvidence());
        record.setFollowUpActionRequired(Boolean.TRUE.equals(req.getFollowUpActionRequired()));
        record.setEffectivenessReviewedBy(actor);
        record.setEffectivenessReviewedDate(LocalDate.now());
        record.setStatus(CapaStatus.EFFECTIVENESS_REVIEW);
        record.setUpdatedBy(actor);

        log.info(">>>> [CAPA-EFF] Evaluated effectiveness for {}: Result={}", record.getCapaNumber(),
                req.getEffectivenessResult());
        return CapaResponse.fromEntity(record);
    }

    /**
     * 미완료 조치과제 및 효과성 판정 가드를 검증한 후 CAPA를 최종 종결(CLOSED)합니다.
     *
     * @param id       CAPA 레코드 ID
     * @param req      종결 요청 DTO
     * @param username 종결 승인자 계정명
     * @return 종결된 CAPA 응답 DTO
     * @throws IllegalStateException 미완료 과제가 있거나 효과성 판정이 EFFECTIVE가 아닌 경우
     */
    @Transactional
    public CapaResponse closeCapa(Long id, CapaCloseRequest req, String username) {
        String actor = (username != null && !username.trim().isEmpty()) ? username : "system";
        CapaRecord record = capaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 CAPA 건입니다. ID: " + id));

        if (record.getStatus() == CapaStatus.CLOSED || record.getStatus() == CapaStatus.VOID) {
            throw new IllegalStateException("이미 최종 종결되었거나 무효화된 CAPA입니다.");
        }
        cancellationService.requireNotAuthor(record.getCreatedBy(), actor, "종결");
        cancellationService.requireNoPending(RECORD_TYPE, id);

        // 1. 미완료 조치과제 잔존 가드 (ISO 13485 §8.5.2)
        long pendingActions = actionItemRepository.countByCapaRecordIdAndStatusNotIn(id, SETTLED_ACTION_STATUSES);
        if (pendingActions > 0) {
            throw new IllegalStateException(
                    String.format("미완료된 조치과제가 %d건 남아 있어 종결할 수 없습니다. 모든 과제를 완료 후 검증하십시오.", pendingActions));
        }

        // 2. 효과성 판정 결과 검증 가드 (21 CFR 820.100(a)(4))
        if (record.getEffectivenessResult() != EffectivenessResult.EFFECTIVE) {
            throw new IllegalStateException("효과성 검증 결과가 '효과적(EFFECTIVE)'으로 판정되지 않은 CAPA는 종결할 수 없습니다. 현재 상태: "
                    + (record.getEffectivenessResult() != null ? record.getEffectivenessResult().getDescription()
                            : "미평가"));
        }

        cancellationService.audit(RECORD_TYPE, id, "CLOSE", actor, "CAPA 종결: " + record.getCapaNumber(),
                record.getStatus().name(), CapaStatus.CLOSED.name());
        record.setStatus(CapaStatus.CLOSED);
        record.setClosureComment(req.getClosureComment());
        record.setClosedBy(actor);
        record.setClosedDate(LocalDate.now());
        record.setActualCompletionDate(LocalDate.now());
        record.setUpdatedBy(actor);

        log.info(">>>> [CAPA-CLOSED] Successfully closed CAPA: {} by {}", record.getCapaNumber(), actor);
        return CapaResponse.fromEntity(record);
    }

    // ─────────────────────────────────────────────────────────────
    // 취소 요청 · 승인 (4-5)
    // ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public java.util.List<RecordCancellationRequest> getCancellationHistory(Long id) {
        return cancellationService.history(RECORD_TYPE, id);
    }

    @Transactional
    public RecordCancellationRequest requestCancellation(Long id, String reason, String username) {
        CapaRecord record = findOpenCapa(id);
        return cancellationService.request(RECORD_TYPE, id, record.getStatus().name(), reason, username);
    }

    @Transactional
    public CapaResponse approveCancellation(Long id, Long requestId, String comment, String username) {
        CapaRecord record = findOpenCapa(id);
        RecordCancellationRequest approved = cancellationService.approve(
                RECORD_TYPE, id, requestId, record.getCreatedBy(), comment, username);
        if (approved.getItemId() != null) {
            CapaActionItem item = actionItemRepository.findById(approved.getItemId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 조치과제입니다."));
            item.setStatus("CANCELLED");
            item.setUpdatedBy(username);
            return CapaResponse.fromEntity(record);
        }
        record.setStatus(CapaStatus.VOID);
        record.setClosureComment("[무효화 사유] " + approved.getReason());
        record.setClosedBy(username);
        record.setClosedDate(LocalDate.now());
        record.setUpdatedBy(username);
        return CapaResponse.fromEntity(record);
    }

    @Transactional
    public RecordCancellationRequest rejectCancellation(Long id, Long requestId, String comment, String username) {
        return cancellationService.reject(RECORD_TYPE, id, requestId, findOpenCapa(id).getCreatedBy(), comment, username);
    }

    private CapaRecord findOpenCapa(Long id) {
        CapaRecord record = capaRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 CAPA 건입니다. ID: " + id));
        if (record.getStatus() == CapaStatus.CLOSED || record.getStatus() == CapaStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 CAPA는 취소할 수 없습니다.");
        }
        return record;
    }

    private synchronized String generateCapaNumber() {
        String prefix = "CAPA-" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM")) + "-";
        return capaRepository.findTopByCapaNumberStartingWithOrderByCapaNumberDesc(prefix)
                .map(last -> {
                    try {
                        String seqStr = last.getCapaNumber().substring(prefix.length());
                        int seq = Integer.parseInt(seqStr) + 1;
                        return prefix + String.format("%03d", seq);
                    } catch (Exception e) {
                        return prefix + "001";
                    }
                })
                .orElse(prefix + "001");
    }
}
