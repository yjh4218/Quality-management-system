// 올린 파일의 원래 이름 표시. 서버에서 받은 이름을 우선하고, 없으면 주소에서 뽑는다.
import { useEffect, useState } from 'react';

type NameFetcher = (urls: string[]) => Promise<Record<string, string> | null | undefined>;

const BATCH_SIZE = 100;
const names = new Map<string, string | null>(); // 주소 → 원래 이름 (없으면 null)
const listeners = new Set<() => void>();
let pending = new Set<string>();
let fetcher: NameFetcher | null = null;

export const setNameFetcher = (fn: NameFetcher): void => { fetcher = fn; };

export const cleanNameFromUrl = (path?: string | null): string => {
    if (!path) return '';
    let fileName = path.split('/').pop();
    try { fileName = decodeURIComponent(fileName); } catch { /* 주소 그대로 */ }
    return fileName
        .replace(/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_/i, '')
        .replace(/_[0-9a-f]{8}(\.[a-zA-Z0-9]+)$/, '$1');
};

const notify = (): void => listeners.forEach((listener) => listener());

const flush = async (): Promise<void> => {
    const urls = [...pending];
    pending = new Set<string>();
    for (let i = 0; i < urls.length; i += BATCH_SIZE) {
        const batch = urls.slice(i, i + BATCH_SIZE);
        try {
            const found = await fetcher(batch);
            batch.forEach((url) => names.set(url, names.get(url) || found?.[url] || null));
        } catch {
            batch.forEach((url) => { if (!names.get(url)) names.delete(url); });
            continue;
        }
        notify();
    }
};

export const fileNameOf = (url?: string | null): string => {
    if (!url) return '';
    const known = names.get(url);
    if (known) return known;
    if (known === undefined && fetcher && url.includes('/uploads/')) {
        names.set(url, null);
        if (pending.size === 0) setTimeout(flush, 0);
        pending.add(url);
    }
    return cleanNameFromUrl(url);
};

/** 업로드 응답에 주소가 하나면 방금 고른 파일의 이름을 바로 기억한다. */
export const rememberUploadedName = (formData: FormData, data: any): void => {
    const files = [...formData.values()].filter((value) => typeof value === 'object' && value.name) as File[];
    if (files.length !== 1) return;
    const values = typeof data === 'string' ? [data] : Object.values(data || {});
    const urls = [...new Set(values.filter((v) => typeof v === 'string' && v.includes('/uploads/')))] as string[];
    if (urls.length !== 1) return;
    names.set(urls[0], files[0].name);
    notify();
};

/** 이름이 도착하면 다시 그린다. 돌려주는 값은 바뀔 때마다 늘어난다. */
export const useFileNames = (): number => {
    const [version, setVersion] = useState(0);
    useEffect(() => {
        const listener = () => setVersion((v) => v + 1);
        listeners.add(listener);
        return () => { listeners.delete(listener); };
    }, []);
    return version;
};

export const FileName = ({ url }: { url?: string | null }): string => {
    useFileNames();
    return fileNameOf(url);
};
