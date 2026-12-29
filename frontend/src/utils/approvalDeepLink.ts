declare global {
    interface Window {
        __QMS_NAVIGATE__?: (pageKey: string, navData?: Record<string, number | string>) => void;
    }
}

export interface ApprovalDocumentRef {
    referenceType?: string;
    docTypeCode?: string;
    referenceId?: number | string;
    sourceRecordId?: number | string;
}
export interface ApprovalTarget {
    pageKey: string;
    navData: Record<string, number | string>;
}

/**
 * @fileoverview 전자결재 문서-원본 업무 화면 딥링크(Deep Link) 매퍼 유틸리티
 * @description 결재 문서의 `referenceType`(또는 `docTypeCode`)과 `referenceId`(또는 `sourceRecordId`)를
 * 해석하여 MDI 탭 키(`pageKey`)와 상세 모달 파라미터(`navData`)로 변환하고 화면 전환을 수행합니다.
 */

/**
 * 전자결재 문서(referenceType, referenceId)를 원본 업무 화면(MDI 탭 + 상세 모달) 딥링크 대상으로 매핑합니다.
 *
 * @param {Object|null} doc - 전자결재 문서 객체 (`referenceType`, `docTypeCode`, `referenceId`, `sourceRecordId` 포함)
 * @returns {{ pageKey: string, navData: Object }|null} 매핑된 화면 키 및 내비게이션 데이터 (미지원 유형이면 `null`)
 */
export function resolveApprovalReferenceTarget(doc?: ApprovalDocumentRef) {
    if (!doc) return null;
    // 1. 참조 유형 코드 및 원본 레코드 ID 정규화
    const refType = String(doc.referenceType || doc.docTypeCode || '').trim().toUpperCase();
    const rawId = doc.referenceId ?? doc.sourceRecordId;
    if (!refType || rawId === null || rawId === undefined || rawId === '') return null;

    // 2. 양의 정수 ID로 변환 가능하면 숫자 타입 유지
    const numericId = Number(rawId);
    const idVal = Number.isFinite(numericId) && numericId > 0 ? numericId : rawId;

    // 3. 도메인 유형별 MDI 페이지 키와 상세 모달 파라미터 매핑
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

/**
 * 전자결재 문서에 연결된 원본 업무 화면 참조가 유효한지 여부를 반환합니다.
 *
 * @param {Object|null} doc - 전자결재 문서 객체
 * @returns {boolean} 유효한 참조 대상이 존재하면 `true`
 */
export function hasApprovalReference(doc?: ApprovalDocumentRef): boolean {
    return resolveApprovalReferenceTarget(doc) !== null;
}

/**
 * 전자결재 문서의 원본 업무 화면으로 즉시 MDI 탭 전환 및 상세 모달 오픈을 실행합니다.
 *
 * @description 전역 `window.__QMS_NAVIGATE__` 함수를 호출하여 대상 화면으로 이동합니다.
 * @param {Object|null} doc - 전자결재 문서 객체
 * @returns {boolean} 내비게이션 실행 성공 여부
 */
export function openApprovalReferenceDocument(doc?: ApprovalDocumentRef): boolean {
    // 1. 대상 화면 키 및 내비게이션 데이터 해석
    const target = resolveApprovalReferenceTarget(doc);
    if (!target) return false;
    // 2. App.jsx에 등록된 전역 MDI 내비게이터(__QMS_NAVIGATE__) 호출
    if (typeof window !== 'undefined' && typeof window.__QMS_NAVIGATE__ === 'function') {
        window.__QMS_NAVIGATE__(target.pageKey, target.navData);
        return true;
    }
    return false;
}
