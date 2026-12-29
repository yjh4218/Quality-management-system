import { describe, it, expect } from 'vitest';
import { textOrNoData, isGravityValid, parseGravityInput } from '../src/utils/qualityValues';

describe('비중값', () => {
    it('없는 값과 지운 값은 저장할 수 있다', () => {
        for (const v of [undefined, null, '', 0, 1.025]) expect(isGravityValid(v)).toBe(true);
        expect(isGravityValid('abc')).toBe(false);
        expect(isGravityValid(NaN)).toBe(false);
    });

    it('지운 칸은 null, 0은 0', () => {
        expect(parseGravityInput('')).toBeNull();
        expect(parseGravityInput('0')).toBe(0);
    });
});

describe('빈 값 표시', () => {
    it('합격으로 채우지 않는다', () => {
        for (const v of [undefined, null, '']) expect(textOrNoData(v)).toBe('자료 없음');
        expect(textOrNoData(0)).toBe(0);
        expect(textOrNoData('부적합')).toBe('부적합');
    });
});
