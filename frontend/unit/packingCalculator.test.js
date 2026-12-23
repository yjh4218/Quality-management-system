import { describe, expect, it } from 'vitest';
import { getPIValues } from '../src/utils/packingCalculator.js';

describe('getPIValues', () => {
  it('1100 x 1100 팔레트의 한계값', () => {
    expect(getPIValues(1100, 1100)).toEqual({ pi: 1060, warn: 1080, piL: 1060, warnL: 1080, piS: 1060, warnS: 1080 });
  });
});
