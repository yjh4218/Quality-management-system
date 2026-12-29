/**
 * @fileoverview MDI 탭별 마지막 조회 상태 인메모리 저장소
 * @description 탭별 검색 조건, 기간, 조회 결과, 페이지 등 상태를 메모리에 보관하여
 * 상단 탭 전환이나 일시 재마운트 시 데이터를 보존하며, 탭 닫기(×) 시에만 정리합니다.
 * @related useQualityManagement.js
 */
const tabStateMap = new Map();

/**
 * 지정된 탭 키에 저장된 상태 객체를 조회합니다.
 *
 * @param {string} tabKey - MDI 탭 고유 키 (예: `'quality'`)
 * @returns {Object|null} 저장된 탭 상태 객체 (없거나 키가 유효하지 않으면 `null`)
 */
export function getTabState(tabKey: string) {
    // 1. 유효하지 않은 키 방어 후 문자열 키로 인메모리 상태 조회
    if (!tabKey) return null;
    return tabStateMap.get(String(tabKey)) || null;
}

/**
 * 지정된 탭 키의 상태를 기존 상태와 병합(patch)하여 저장하고 `updatedAt` 타임스탬프를 갱신합니다.
 *
 * @param {string} tabKey - MDI 탭 고유 키
 * @param {Object} patch - 병합할 상태 필드 객체
 * @returns {void}
 */
export function setTabState(tabKey: string, patch: Record<string, unknown>): void {
    // 1. 유효성 검증 후 기존 상태와 병합(shallow merge)하여 저장
    if (!tabKey || !patch || typeof patch !== 'object') return;
    const key = String(tabKey);
    const prev = tabStateMap.get(key) || {};
    tabStateMap.set(key, { ...prev, ...patch, updatedAt: Date.now() });
}

/**
 * 특정 탭을 닫을 때 해당 탭의 저장된 상태를 메모리에서 제거합니다.
 *
 * @param {string} tabKey - 삭제할 MDI 탭 고유 키
 * @returns {void}
 */
export function clearTabState(tabKey: string): void {
    if (!tabKey) return;
    tabStateMap.delete(String(tabKey));
}

/**
 * 모든 MDI 탭의 저장된 상태를 일괄 초기화합니다. (로그아웃 등)
 *
 * @returns {void}
 */
export function clearAllTabStates(): void {
    tabStateMap.clear();
}
