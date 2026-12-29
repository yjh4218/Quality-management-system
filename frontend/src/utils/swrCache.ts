export interface CacheEntry {
    data: any;
    timestamp?: number;
    ttl?: number;
    expiresAt?: number;
    isRevalidating?: boolean;
}

/**
 * @fileoverview QMS용 SWR(Stale-While-Revalidate) 인메모리 캐시 매니저
 * @description 최대 엔트리 수 기반 LRU 제거, TTL(Time-To-Live) 만료 판정,
 * 프리픽스 기반 일괄 무효화(`invalidateByPrefix`)를 지원합니다.
 */

/**
 * 인메모리 LRU + TTL 기반 SWR 캐시 관리 클래스
 */
class SwrCache {
    /**
     * @param {number} [maxEntries=120] - 캐시에 보관할 최대 엔트리 수
     */
    declare cache: Map<string, CacheEntry>;
    declare maxEntries: number;
    declare listeners: Map<string, Set<(data?: unknown) => void>>;

    constructor(maxEntries = 120) {
        this.cache = new Map();
        this.maxEntries = maxEntries;
        this.listeners = new Map();
    }

    /**
     * Cache entry format:
     * {
     *   data: any,
     *   timestamp: number,
     *   ttl: number,
     *   isRevalidating: boolean
     * }
     */

    /**
     * 캐시에서 키에 해당하는 엔트리를 조회하고, 존재할 경우 LRU 순서를 최신으로 갱신합니다.
     *
     * @param {string} key - 캐시 키
     * @returns {{ data: any, timestamp: number, ttl: number, isRevalidating: boolean }|null} 캐시 엔트리 또는 `null`
     */
    get(key: string) {
        const entry = this.cache.get(key);
        if (!entry) return null;

        // Re-insert to maintain LRU order
        this.cache.delete(key);
        this.cache.set(key, entry);
        return entry;
    }

    /**
     * 캐시에 데이터를 저장합니다. 용량 초과 시 가장 오래된(LRU) 엔트리를 제거합니다.
     *
     * @param {string} key - 캐시 키
     * @param {any} data - 저장할 응답 데이터
     * @param {number} [ttl=30000] - 유효 기간(ms, 기본 30초)
     * @returns {{ data: any, timestamp: number, ttl: number, isRevalidating: boolean }} 저장된 캐시 엔트리
     */
    set(key: string, data: unknown, ttl: number = 30000) {
        // 1. 기존 키 갱신 또는 최대 엔트리 초과 시 가장 오래된(LRU) 항목 제거
        if (this.cache.has(key)) {
            this.cache.delete(key);
        } else if (this.cache.size >= this.maxEntries) {
            const oldestKey = this.cache.keys().next().value;
            this.cache.delete(oldestKey);
        }

        // 2. 타임스탬프·TTL과 함께 새 엔트리 저장
        const entry = {
            data,
            timestamp: Date.now(),
            ttl,
            isRevalidating: false
        };
        this.cache.set(key, entry);
        return entry;
    }

    /**
     * 캐시 엔트리가 TTL을 초과하여 재검증(Stale)이 필요한 상태인지 확인합니다.
     *
     * @param {Object|null} entry - 캐시 엔트리 객체
     * @returns {boolean} 만료되었거나 엔트리가 없으면 `true`
     */
    isStale(entry?: CacheEntry | null) {
        if (!entry) return true;
        return Date.now() - entry.timestamp > entry.ttl;
    }

    /**
     * 특정 키의 백그라운드 재검증 진행 상태를 갱신합니다.
     *
     * @param {string} key - 캐시 키
     * @param {boolean} isRevalidating - 재검증 진행 여부
     * @returns {void}
     */
    setRevalidating(key: string, isRevalidating: boolean) {
        const entry = this.cache.get(key);
        if (entry) {
            entry.isRevalidating = isRevalidating;
        }
    }

    /**
     * 단일 캐시 키를 즉시 무효화(삭제)합니다.
     *
     * @param {string} key - 삭제할 캐시 키
     * @returns {void}
     */
    invalidate(key: string) {
        this.cache.delete(key);
    }

    /**
     * 지정한 URL/프리픽스와 일치하는 모든 캐시 키를 일괄 무효화합니다.
     * 예: `invalidateByPrefix('/api/products')` → `'/api/products'`, `'/api/products?page=0'`, `'/api/products/123'` 제거
     *
     * @param {string} prefix - 무효화할 키 프리픽스
     * @returns {void}
     */
    invalidateByPrefix(prefix: string) {
        if (!prefix) return;
        let count = 0;
        // URL 경계('', '?', '/', '_')를 기준으로 정확히 매칭되는 캐시만 일괄 삭제
        for (const key of Array.from(this.cache.keys())) {
            const rest = key.slice(prefix.length);
            if (key.startsWith(prefix) && (rest === '' || rest.startsWith('?') || rest.startsWith('/') || rest.startsWith('_'))) {
                this.cache.delete(key);
                count++;
            }
        }
        if (count > 0) {
            console.debug(`[SWR] Invalidated ${count} cache entries for prefix: ${prefix}`);
        }
    }

    /**
     * 인메모리 캐시의 모든 엔트리를 비웁니다.
     *
     * @returns {void}
     */
    invalidateAll() {
        this.cache.clear();
        console.debug('[SWR] Cleared all in-memory cache');
    }

    has(key: string) {
        return this.cache.has(key);
    }

    size() {
        return this.cache.size;
    }
}

export const swrCache = new SwrCache();
export default swrCache;
