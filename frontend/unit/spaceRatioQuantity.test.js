import { describe, expect, it } from 'vitest';
import * as calc from '../src/utils/packagingRatioCalculator.js';

const box = { width: 100, depth: 100, height: 100 };
const container = (quantity) => ({ id: 1, shape: 'rect', width: 50, depth: 50, height: 50, capacity_ml: 50, quantity });
const single = calc.calculateTotalContainersVolume([container(1)]);

describe('포장공간비율의 용기 수량', () => {
  it('0 은 0 으로 계산한다', () => {
    expect(calc.calculateTotalContainersVolume([container(0)])).toBe(0);
    expect(calc.calculateTotalContainersVolume([container('0')])).toBe(0);
  });

  it.each([undefined, null, ''])('빈 값(%s)은 1 이다', (empty) => {
    expect(calc.calculateTotalContainersVolume([container(empty)])).toBe(single);
  });

  it('전체 부피가 0 이어도 나눗셈 오류가 없다', () => {
    const input = { secondaryBox: box, primaryContainers: [container(0), container(0)], productCategory: 'SET' };
    const result = [calc.calculateAllCountrySpaceRatios(input), calc.generateOptimizationSuggestions(input)];
    expect(JSON.stringify(result, (key, value) => (typeof value === 'number' && !Number.isFinite(value) ? '__NOT_FINITE__' : value)))
      .not.toMatch(/__NOT_FINITE__|NaN|Infinity/);
  });
});
