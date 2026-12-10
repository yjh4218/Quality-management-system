/**
 * MDI 탭별 마지막 조회 상태(검색 조건, 기간, 조회 결과, 페이지 등)를 메모리에 보관합니다.
 * 상단 탭 전환/일시 재마운트 시 데이터를 보존하며, 탭 닫기(×) 시에만 정리됩니다.
 */
const tabStateMap = new Map();

export function getTabState(tabKey) {
    if (!tabKey) return null;
    return tabStateMap.get(String(tabKey)) || null;
}

export function setTabState(tabKey, patch) {
    if (!tabKey || !patch || typeof patch !== 'object') return;
    const key = String(tabKey);
    const prev = tabStateMap.get(key) || {};
    tabStateMap.set(key, { ...prev, ...patch, updatedAt: Date.now() });
}

export function clearTabState(tabKey) {
    if (!tabKey) return;
    tabStateMap.delete(String(tabKey));
}

export function clearAllTabStates() {
    tabStateMap.clear();
}
