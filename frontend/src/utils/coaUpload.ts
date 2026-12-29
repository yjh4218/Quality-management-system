/** 성적서(COA) 첨부의 파일 검사와 URL 목록 갱신. 품질관리 화면과 입고 품질 대시보드가 함께 쓴다. */
import { toast } from 'react-toastify';

/** input change·drop 이벤트 */
interface FileEventLike {
    target?: EventTarget & { files?: FileList | null; value?: string };
    dataTransfer?: { files?: FileList };
}

const MAX_SIZE = 10 * 1024 * 1024;

/**
 * input change/drop 이벤트나 File 에서 파일을 꺼내 형식·크기를 검사한다.
 *
 * @returns {{ file: File, resetInput: Function } | null} 파일이 없거나 검사에 걸리면 null
 */
export function pickCoaFile(e: any): { file: any; resetInput: () => void; } {
    const file = e?.target?.files?.[0] || e?.dataTransfer?.files?.[0] || (e instanceof File ? e : null);
    if (!file) return null;

    const resetInput = () => {
        if (e?.target && 'value' in e.target) {
            e.target.value = '';
        }
    };

    const lowerName = file.name.toLowerCase();
    const isAllowedType = file.type === 'application/pdf' || file.type.startsWith('image/') ||
        /\.(pdf|png|jpe?g|webp|gif)$/i.test(lowerName);
    if (!isAllowedType) {
        toast.error("PDF 또는 이미지 파일만 업로드 가능합니다.");
        resetInput();
        return null;
    }

    if (file.size > MAX_SIZE) {
        toast.error("파일 크기는 10MB를 초과할 수 없습니다.");
        resetInput();
        return null;
    }

    return { file, resetInput };
}

/** 저장된 값(쉼표로 이은 URL)을 파일별 URL 목록으로 나눈다. */
export function splitCoaUrls(value: string | null | undefined): string[] {
    return value && typeof value === 'string' ? value.split(',').map(u => u.trim()).filter(Boolean) : [];
}

/** 저장된 파일 값을 이름으로 바꿔 보인다. 파일이 여러 개면 모든 이름을 쉼표로 잇는다. */
export function formatFileNames(value: string, nameOf: (url: string) => string): string {
    const urls = splitCoaUrls(value);
    const isList = urls.length > 1 && urls.every(u => u.startsWith('http') || u.startsWith('/uploads'));
    return isList ? urls.map(u => nameOf(u)).join(', ') : nameOf(value);
}

/** 쉼표로 이은 URL 목록에 새 URL 을 붙인다. replaceIndex 가 범위 안이면 그 자리를 바꾼다. */
export function addCoaUrl(current: string | null | undefined, fileUrl: string, replaceIndex?: number): string {
    const urls = splitCoaUrls(current);
    if (typeof replaceIndex === 'number' && replaceIndex >= 0 && replaceIndex < urls.length) {
        return urls.map((u, i) => (i === replaceIndex ? fileUrl : u)).join(',');
    }
    return [...urls, fileUrl].join(',');
}
