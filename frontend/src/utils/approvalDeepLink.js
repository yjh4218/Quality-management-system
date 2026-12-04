/**
 * 전자결재 문서(referenceType, referenceId) -> 원본 업무 화면(MDI 탭 + 상세 모달) 딥링크 매퍼
 */
export function resolveApprovalReferenceTarget(doc) {
    if (!doc) return null;
    const refType = String(doc.referenceType || doc.docTypeCode || '').trim().toUpperCase();
    const rawId = doc.referenceId ?? doc.sourceRecordId;
    if (!refType || rawId === null || rawId === undefined || rawId === '') return null;

    const numericId = Number(rawId);
    const idVal = Number.isFinite(numericId) && numericId > 0 ? numericId : rawId;

    switch (refType) {
        case 'PROD_AUDIT':
        case 'PRODUCTION_AUDIT':
            return { pageKey: 'qualityPhotoAudit', navData: { auditId: idVal } };
        case 'MARKET_RELEASE':
        case 'QUALITY_REPORT':
        case 'QUALITY':
        case 'INBOUND':
            return { pageKey: 'quality', navData: { inboundId: idVal } };
        case 'CLAIM_REPORT':
        case 'CLAIM':
            return { pageKey: 'claims', navData: { id: idVal, claimId: idVal } };
        case 'MFR_AUDIT':
        case 'MANUFACTURER_AUDIT':
            return { pageKey: 'manufacturerAudits', navData: { auditId: idVal } };
        case 'CONTROLLED_DOC':
        case 'DMS':
            return { pageKey: 'controlledDocuments', navData: { docId: idVal } };
        case 'PACKAGING_SPEC':
            return { pageKey: 'packagingTemplates', navData: { specId: idVal } };
        case 'NCR':
            return { pageKey: 'nonConformance', navData: { ncrId: idVal } };
        case 'CAPA':
            return { pageKey: 'capaManagement', navData: { capaId: idVal } };
        case 'CHANGE_CONTROL':
            return { pageKey: 'changeControl', navData: { changeId: idVal } };
        default:
            return null;
    }
}

export function hasApprovalReference(doc) {
    return resolveApprovalReferenceTarget(doc) !== null;
}

export function openApprovalReferenceDocument(doc) {
    const target = resolveApprovalReferenceTarget(doc);
    if (!target) return false;
    if (typeof window !== 'undefined' && typeof window.__QMS_NAVIGATE__ === 'function') {
        window.__QMS_NAVIGATE__(target.pageKey, target.navData);
        return true;
    }
    return false;
}
