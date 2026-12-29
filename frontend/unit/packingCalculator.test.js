import { describe, expect, it } from 'vitest';
import { getPIValues, validateArrangement } from '../src/utils/packingCalculator.ts';

describe('getPIValues', () => {
  it('1100 x 1100 팔레트의 한계값', () => {
    expect(getPIValues(1100, 1100)).toEqual({ pi: 1060, warn: 1080, piL: 1060, warnL: 1080, piS: 1060, warnS: 1080 });
  });
});

describe('validateArrangement', () => {
  const one = { cols: 1, rows: 1, layers: 1 };
  const cube = { w: 100, d: 100, h: 100 };

  it('방향이 서로 다른 값을 섞어 warn 으로 판정하지 않는다', () => {
    const r = validateArrangement({ w: 100, d: 300, h: 300 }, { w: 95, d: 95, h: 300 }, one);
    expect(r.status).toBe('ng');
    expect(r.actualNeeded).toEqual({ w: 100, d: 300, h: 300 });
    expect(r.reason).toBe('아웃박스 내부 규격 초과: 가로 5mm 초과 (필요 100mm > 박스 95mm), 세로 205mm 초과 (필요 300mm > 박스 95mm)');
  });

  it('5mm 초과는 warn', () => {
    const r = validateArrangement({ w: 105, d: 100, h: 100 }, cube, one);
    expect(r.status).toBe('warn');
    expect(r.fitsRotated).toBe(false);
    expect(r.actualNeeded).toEqual({ w: 105, d: 100, h: 100 });
    expect(r.reason).toBe('내부 규격 경계: 가로/세로 여유공간 최소 (5mm 차이)');
  });

  it('정확히 10mm 초과는 warn', () => {
    expect(validateArrangement({ w: 110, d: 100, h: 100 }, cube, one).status).toBe('warn');
  });

  it('11mm 초과는 사유가 있는 ng', () => {
    const r = validateArrangement({ w: 111, d: 100, h: 100 }, cube, one);
    expect(r.status).toBe('ng');
    expect(r.reason).toBe('아웃박스 내부 규격 초과: 가로 11mm 초과 (필요 111mm > 박스 100mm)');
  });

  it('회전 배치(방향 2)가 가장 가까우면 fitsRotated', () => {
    const r = validateArrangement({ w: 100, d: 205, h: 100 }, { w: 200, d: 100, h: 100 }, one);
    expect(r.status).toBe('warn');
    expect(r.fitsRotated).toBe(true);
    expect(r.actualNeeded).toEqual({ w: 205, d: 100, h: 100 });
  });

  it('눕힘 배치(방향 3)만 10mm 이내면 warn', () => {
    const r = validateArrangement({ w: 100, d: 200, h: 50 }, { w: 100, d: 45, h: 200 }, one);
    expect(r.status).toBe('warn');
    expect(r.fitsRotated).toBe(false);
    expect(r.actualNeeded).toEqual({ w: 100, d: 50, h: 200 });
  });

  it('딱 맞는 배열은 ok', () => {
    const r = validateArrangement(cube, { w: 200, d: 200, h: 100 }, { cols: 2, rows: 2, layers: 1 });
    expect(r).toEqual({ valid: true, status: 'ok', statusLabel: '적합', fitsRotated: false, actualNeeded: { w: 200, d: 200, h: 100 }, reason: null });
  });
});
