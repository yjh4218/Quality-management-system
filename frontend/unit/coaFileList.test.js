import { describe, it, expect } from 'vitest';
import { addCoaUrl, formatFileNames, splitCoaUrls } from '../src/utils/coaUpload';
import { fileNameOf, rememberUploadedName } from '../src/utils/fileNames';

describe('성적서가 2개 이상일 때', () => {
    it('파일마다 주소와 원래 이름을 따로 보인다', () => {
        const urls = ['/uploads/a_1234abcd.pdf', '/uploads/b_1234abcd.pdf'];
        ['첫 성적서.pdf', '둘째 성적서.pdf'].forEach((name, i) => {
            const form = new FormData();
            form.append('file', new File(['x'], name));
            rememberUploadedName(form, urls[i]);
        });
        const saved = addCoaUrl(addCoaUrl('', urls[0]), urls[1]);
        expect(splitCoaUrls(saved)).toEqual(urls);
        expect(splitCoaUrls(saved).map(fileNameOf)).toEqual(['첫 성적서.pdf', '둘째 성적서.pdf']);
    });

    it('변경 이력에는 모든 파일 이름을 보인다', () => {
        const nameOf = (url) => url.split('/').pop();
        expect(formatFileNames('/uploads/a.pdf,/uploads/b.pdf', nameOf)).toBe('a.pdf, b.pdf');
        expect(formatFileNames('/uploads/a.pdf', nameOf)).toBe('a.pdf');
    });
});
