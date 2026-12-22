package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * 전자서명 대상 문서를 서버가 DB에서 읽어 해시 입력 문자열로 만든다. (2-6)
 *
 * <p>유형별 필드 목록을 명시한다. 목록을 바꾸면 기존 서명이 "문서 변경"으로 판정되므로,
 * 바꿀 때는 새 해시 방식(content_hash_scheme)을 만들어야 한다.
 * 상태·종결 정보·버전·수정 일시는 서명 뒤 정상 승인·종결이 변경으로 보이지 않도록 제외한다.
 * 승인할 때 채워지는 통제문서 시행일은 넣지 않고, 출하승인의 완제품 검사 결과는 부적합 여부만 넣는다.</p>
 *
 * <p>호출하는 쪽의 트랜잭션 안에서 사용한다(하위 항목 지연 로딩).</p>
 */
@Component
@RequiredArgsConstructor
public class SignatureContentResolver {

    public record Snapshot(String number, String title, String content) {
    }

    private final ControlledDocumentRepository documentRepository;
    private final NonConformanceReportRepository ncrRepository;
    private final CapaRecordRepository capaRepository;
    private final ChangeRequestRepository changeRepository;
    private final InternalAuditRepository auditRepository;
    private final WmsInboundRepository inboundRepository;

    public boolean supports(String documentType) {
        return switch (String.valueOf(documentType)) {
            case "DOCUMENT", "CONTROLLED_DOCUMENT", "NCR", "CAPA", "CHANGE_CONTROL", "INTERNAL_AUDIT", "RELEASE" -> true;
            default -> false;
        };
    }

    public Optional<Snapshot> load(String documentType, Long id) {
        return switch (String.valueOf(documentType)) {
            case "DOCUMENT", "CONTROLLED_DOCUMENT" -> documentRepository.findById(id)
                    .filter(d -> !Boolean.TRUE.equals(d.getIsDeleted())).map(this::document);
            case "NCR" -> ncrRepository.findById(id).map(this::ncr);
            case "CAPA" -> capaRepository.findById(id).map(this::capa);
            case "CHANGE_CONTROL" -> changeRepository.findById(id)
                    .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted())).map(this::change);
            case "INTERNAL_AUDIT" -> auditRepository.findById(id).filter(a -> !a.isDeleted()).map(this::audit);
            case "RELEASE" -> inboundRepository.findById(id).filter(i -> !i.isDeleted()).map(this::release);
            default -> Optional.empty();
        };
    }

    private Snapshot document(ControlledDocument d) {
        Content c = new Content("DOCUMENT", d.getId());
        c.add(d.getDocNo(), d.getTitle(), d.getDocType(), d.getTargetFamily(), d.getRevisionNo(),
                d.getChangeRationale(), d.getExpirationDate(), d.getDepartment(),
                d.getAuthorName(), d.getReviewerName(), d.getApproverName(), d.getContent(),
                d.getAttachmentUrl(), d.getAttachmentFileName(), d.getAttachmentFileSize());
        return new Snapshot(d.getDocNo(), d.getTitle(), c.toString());
    }

    private Snapshot ncr(NonConformanceReport n) {
        Content c = new Content("NCR", n.getId());
        c.add(n.getNcrNumber(), n.getTitle(), n.getStage(), n.getSeverity(), n.getSourceType(), n.getSourceRecordId(),
                n.getItemCode(), n.getProductName(), n.getLotNumber(), n.getAffectedQuantity(), n.getUnit(),
                n.getSupplierName(), n.getOccurredDate(), n.getDiscoveredBy(), n.getDefectType(),
                n.getDefectDescription(), n.getImmediateAction(), n.getRootCauseAnalysis(), n.getDispositionType(),
                n.getDispositionDetails(), n.getReworkInstructions(), n.getConcessionJustification(),
                n.getCapaRequired(), n.getCapaReferenceId(), n.getCapaRationale());
        for (NcrActionItem a : sorted(n.getActionItems(), NcrActionItem::getId)) {
            if (Boolean.TRUE.equals(a.getIsDeleted())) continue;
            c.add("action", a.getId(), a.getItemOrder(), a.getActionType(), a.getDescription(), a.getAssignee(),
                    a.getDueDate(), a.getStatus() == NcrActionStatus.CANCELLED, a.getVerificationResult(),
                    a.getVerificationNotes());
        }
        return new Snapshot(n.getNcrNumber(), n.getTitle(), c.toString());
    }

    private Snapshot capa(CapaRecord r) {
        Content c = new Content("CAPA", r.getId());
        c.add(r.getCapaNumber(), r.getTitle(), r.getSourceType(), r.getSourceId(), r.getSourceNumber(),
                r.getSourceDescription(), r.getCategory(), r.getRiskLevel(), r.getProblemDescription(),
                r.getContainmentAction(), r.getContainmentDate(), r.getContainmentResponsible(),
                r.getRootCauseAnalysis(), r.getWhy1(), r.getWhy2(), r.getWhy3(), r.getWhy4(), r.getWhy5(),
                r.getFishboneMan(), r.getFishboneMachine(), r.getFishboneMaterial(), r.getFishboneMethod(),
                r.getFishboneMeasurement(), r.getFishboneEnvironment(), r.getItemCode(), r.getProductName(),
                r.getLotNumber(), r.getIsLotUnknown(), r.getAssignedTo(), r.getTargetCompletionDate(),
                r.getEffectivenessCriteria(), r.getEffectivenessTargetDate(), r.getEffectivenessReviewedDate(),
                r.getEffectivenessReviewedBy(), r.getEffectivenessResult(), r.getEffectivenessEvidence(),
                r.getFollowUpActionRequired());
        for (CapaActionItem a : sorted(r.getActionItems(), CapaActionItem::getId)) {
            c.add("action", a.getId(), a.getActionType(), a.getTitle(), a.getDescription(), a.getAssignedTo(),
                    a.getTargetDate(), "CANCELLED".equals(a.getStatus()), a.getCompletionNotes(),
                    a.getVerificationNotes());
        }
        return new Snapshot(r.getCapaNumber(), r.getTitle(), c.toString());
    }

    private Snapshot change(ChangeRequest r) {
        Content c = new Content("CHANGE_CONTROL", r.getId());
        c.add(r.getChangeNumber(), r.getTitle(), r.getCategory(), r.getUrgency(), r.getTargetItemName(),
                r.getItemCode(), r.getInitiatorName(), r.getDepartment(), r.getRequestDate(),
                r.getTargetCompletionDate(), r.getChangeReason(), r.getCurrentState(), r.getProposedChange(),
                r.getRegulatoryImpact(), r.getRegulatoryDetails(), r.getQualitySafetyImpact(), r.getQualityDetails(),
                r.getValidationRequired(), r.getValidationDetails(), r.getRiskAssessmentCode(),
                r.getDmsDocumentNumber(), r.getDesignProjectCode(), r.getCcbReviewDate(), r.getCcbAttendees(),
                r.getCcbSummary(), r.getCcbDecision(), r.getCcbConditions(), r.getEffectivenessRequired(),
                r.getEffectivenessDueDate(), r.getEffectivenessEvalDate(), r.getEffectivenessStatus(),
                r.getEffectivenessSummary(), r.getEvaluatorName());
        for (ChangeActionItem a : sorted(r.getActionItems(), ChangeActionItem::getId)) {
            if (Boolean.TRUE.equals(a.getIsDeleted())) continue;
            c.add("action", a.getId(), a.getActionOrder(), a.getActionTitle(), a.getActionDetails(),
                    a.getAssignedPerson(), a.getAssignedDepartment(), a.getDueDate(), a.getEvidenceDocUrl(),
                    a.getVerificationNotes());
        }
        return new Snapshot(r.getChangeNumber(), r.getTitle(), c.toString());
    }

    private Snapshot audit(InternalAudit r) {
        Content c = new Content("INTERNAL_AUDIT", r.getId());
        c.add(r.getAuditNumber(), r.getTitle(), r.getAuditType(), r.getAuditScope(), r.getCriteria(),
                r.getPlannedStartDate(), r.getPlannedEndDate(), r.getActualStartDate(), r.getActualEndDate(),
                r.getAuditeeDepartment(), r.getAuditeeLeadName(), r.getLeadAuditorName(),
                r.getLeadAuditorDepartment(), r.getAuditTeamMembers(), r.getSummaryConclusion());
        for (AuditChecklist a : sorted(r.getChecklists(), AuditChecklist::getId)) {
            c.add("checklist", a.getId(), a.getClauseNumber(), a.getCheckpoint(), a.getAuditMethod(),
                    a.getEvidenceNotes(), a.getResult(), a.getAuditedBy(), a.getAuditedDate(), a.getRemarks());
        }
        for (AuditFinding f : sorted(r.getFindings(), AuditFinding::getId)) {
            if (f.isDeleted()) continue;
            c.add("finding", f.getId(), f.getFindingNumber(), f.getClauseNumber(), f.getClassification(),
                    f.getFindingDetails(), f.getRequirementCriteria(), f.getAuditeeActionPlan(), f.getActionDueDate(),
                    f.getCapaNumber(), f.getVerificationNotes());
        }
        return new Snapshot(r.getAuditNumber(), r.getTitle(), c.toString());
    }

    /** 출하승인 대상은 전자결재(MARKET_RELEASE)와 같이 입고 건이다. */
    private Snapshot release(WmsInbound i) {
        Content c = new Content("RELEASE", i.getId());
        c.add(i.getGrnNumber(), i.getItemCode(), i.getProductName(), i.getQuantity(), i.getManufacturer(),
                i.getInboundDate(), i.getLotNumber(), i.getExpirationDate(), i.getMfgDate(), i.getSpecificGravity(),
                i.getCoaFileUrl(), i.getCoaFileUrlEng(), i.getCoaDecisionDate(), i.getTestReportNumbers(),
                i.getInboundInspectionResult(), "부적합".equals(i.getFinalInspectionResult()));
        return new Snapshot(i.getGrnNumber(), i.getProductName() + " (LOT " + i.getLotNumber() + ")", c.toString());
    }

    private static <T> List<T> sorted(List<T> items, Function<T, Long> id) {
        if (items == null) return List.of();
        return items.stream().sorted(Comparator.comparing(id, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** 값마다 길이를 앞에 붙여 필드 경계가 섞이지 않게 한다. */
    private static final class Content {
        private final StringBuilder text = new StringBuilder();

        Content(String type, Long id) {
            add(type, id);
        }

        void add(Object... values) {
            for (Object value : values) {
                if (value == null) {
                    text.append("-;");
                    continue;
                }
                String s;
                if (value instanceof BigDecimal number) {
                    s = number.stripTrailingZeros().toPlainString();
                } else if (value instanceof LocalDateTime time) {
                    s = time.truncatedTo(ChronoUnit.SECONDS).toString();
                } else if (value instanceof Enum<?> e) {
                    s = e.name();
                } else {
                    s = value.toString().replace("\r\n", "\n");
                }
                text.append(s.length()).append(':').append(s).append(';');
            }
        }

        @Override
        public String toString() {
            return text.toString();
        }
    }
}
