import { describe, expect, it } from 'vitest';
import { matchesAllTokens, splitSearchTokens } from '../src/utils/searchUtils.js';

describe('searchUtils', () => {
  it('쉼표와 공백으로 나눠 소문자 토큰을 만든다', () => {
    expect(splitSearchTokens(' 어성초, 250ML ')).toEqual(['어성초', '250ml']);
    expect(splitSearchTokens(null)).toEqual([]);
  });

  it('모든 토큰이 있어야 일치한다', () => {
    expect(matchesAllTokens('어성초 토너 250ml', '어성초 250')).toBe(true);
    expect(matchesAllTokens('어성초 토너 250ml', '어성초 500')).toBe(false);
  });
});
