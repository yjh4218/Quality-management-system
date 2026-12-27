import { describe, expect, it } from 'vitest';
import { calcAllPalletPatterns, check4Pin, check8Pin, checkGrid } from '../src/utils/packingCalculator.js';

// 팔레트 크기를 넘기지 않았을 때 1100 x 1100 으로 계산하는지 고정한다.
const boxes = [];
for (let w = 100; w <= 600; w += 10) {
  for (let d = 100; d <= w; d += 10) boxes.push([w, d]);
}

describe('팔레트 크기 기본값 1100 x 1100', () => {
  it.each([
    ['calcAllPalletPatterns', calcAllPalletPatterns],
    ['checkGrid', (w, d, ...pallet) => checkGrid(w, d, 2, 2, ...pallet)],
    ['check4Pin', check4Pin],
    ['check8Pin', check8Pin],
  ])('%s', (_name, run) => {
    const all = (...pallet) => JSON.stringify(boxes.map(([w, d]) => run(w, d, ...pallet)));
    const byDefault = all();
    expect(byDefault === all(1100, 1100)).toBe(true);
    expect(byDefault === all(1000, 1000)).toBe(false);
    expect(byDefault === all(1200, 1200)).toBe(false);
  });
});
