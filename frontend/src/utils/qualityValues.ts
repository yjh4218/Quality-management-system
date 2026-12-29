/** 값이 없으면 판정을 채우지 않고 '자료 없음'으로 적는다. 0은 값이다. */
export const textOrNoData = (value: unknown): unknown =>
    value === null || value === undefined || value === '' ? '자료 없음' : value;

/** 비중값 칸: 비어 있거나 숫자이면 저장할 수 있다. */
export const isGravityValid = (value: unknown): boolean =>
    value === null || value === undefined || value === '' || !Number.isNaN(Number(value));

/** 입력칸의 글자를 저장할 값으로 바꾼다. 지운 칸은 빈 값(null)이다. */
export const parseGravityInput = (text: string): number => (text === '' ? null : parseFloat(text));
