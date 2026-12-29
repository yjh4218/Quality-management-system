import { describe, it, expect, vi } from 'vitest';
import { cleanNameFromUrl, fileNameOf, rememberUploadedName, setNameFetcher } from '../src/utils/fileNames';

describe('파일 이름 표시', () => {
    it('저장된 이름이 없으면 주소에서 뽑는다', () => {
        expect(cleanNameFromUrl('/uploads/coa_A_20260101_1234abcd.pdf')).toBe('coa_A_20260101.pdf');
        expect(cleanNameFromUrl('/uploads/%ED%95%9C%EA%B8%80.pdf')).toBe('한글.pdf');
    });

    it('받은 원래 이름을 우선한다', async () => {
        const fetcher = vi.fn().mockResolvedValue({ '/uploads/a_1234abcd.pdf': '성적서 (최종).pdf' });
        setNameFetcher(fetcher);
        expect(fileNameOf('/uploads/a_1234abcd.pdf')).toBe('a.pdf');
        fileNameOf('/uploads/b.pdf');
        await new Promise((resolve) => setTimeout(resolve, 5));
        expect(fetcher).toHaveBeenCalledTimes(1);
        expect(fileNameOf('/uploads/a_1234abcd.pdf')).toBe('성적서 (최종).pdf');
        expect(fileNameOf('/uploads/b.pdf')).toBe('b.pdf');
    });

    it('업로드 직후에는 고른 파일의 이름을 쓴다', () => {
        const form = new FormData();
        form.append('file', new File(['x'], '새 파일.pdf'));
        rememberUploadedName(form, '/uploads/c_1234abcd.pdf');
        expect(fileNameOf('/uploads/c_1234abcd.pdf')).toBe('새 파일.pdf');
    });
});
