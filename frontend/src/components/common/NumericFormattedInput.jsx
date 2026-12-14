import React from 'react';

/**
 * @fileoverview 천단위 콤마 자동 포맷팅 숫자 입력 컴포넌트 및 유틸리티
 * @description 입력 중 숫자와 소수점만 허용하고 한글 IME 조합 입력(`onCompositionStart`/`onCompositionUpdate`)을 차단하며, 화면에는 천단위 콤마가 적용된 문자열을 표시하고 `onChange`로는 순수 숫자 문자열을 전달합니다.
 *              Tailwind CSS 미사용 (인라인 `style` 및 외부 `className` 전달 지원).
 * @api 없음
 * @related StandardWorkspaceDrawer
 */

/**
 * 숫자 또는 숫자 문자열을 천단위 콤마(`,`)가 포함된 표시용 문자열로 변환합니다.
 * @param {string|number|null|undefined} val - 원본 값
 * @returns {string} 콤마 포맷팅된 문자열 (빈 값이면 `''`)
 */
export const formatWithCommas = (val) => {
    if (val === null || val === undefined || val === '') return '';
    // 1. 숫자·소수점 이외 문자 제거 후 정수부/소수부 분리
    const str = String(val).replace(/[^0-9.]/g, '');
    const parts = str.split('.');
    // 2. 정수부에 3자리마다 콤마 삽입 후 재결합
    parts[0] = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, ',');
    return parts.join('.');
};

/**
 * 콤마 등이 포함된 문자열에서 숫자와 첫 번째 소수점만 추출합니다.
 * @param {string|number} formattedStr - 포맷팅된 입력 문자열
 * @returns {string} 순수 숫자 문자열
 */
export const parsePureNumber = (formattedStr) => {
    if (!formattedStr) return '';
    // 1. 콤마 등 비숫자 문자 제거
    const cleanStr = String(formattedStr).replace(/[^0-9.]/g, '');
    const parts = cleanStr.split('.');
    // 2. 소수점이 2개 이상 입력된 경우 첫 번째 소수점만 유지
    if (parts.length > 2) {
        return parts[0] + '.' + parts.slice(1).join('');
    }
    return cleanStr;
};

/**
 * 천단위 콤마 자동 포맷팅 숫자 입력 컴포넌트
 * @param {Object} props
 * @param {string|number} [props.value] - 현재 숫자 값
 * @param {Function} props.onChange - 순수 숫자 문자열을 `e.target.value`로 전달하는 콜백
 * @param {boolean} [props.disabled] - 비활성화 여부
 * @param {string} [props.placeholder] - placeholder (기본값 `"0"`)
 * @param {Object} [props.style] - 추가 인라인 스타일
 * @param {string} [props.name] - input name 속성
 * @param {boolean} [props.invalid] - 유효성 오류 강조 표시 여부
 * @param {string|number} [props.step] - (미사용 호환 prop)
 * @param {string} [props.className] - 추가 CSS 클래스명
 * @returns {JSX.Element} 숫자 포맷팅 input 엘리먼트
 */
const NumericFormattedInput = ({
    value,
    onChange,
    disabled,
    placeholder,
    style,
    name,
    invalid,
    step,
    className
}) => {
    // 화면 표시용 콤마 포맷 문자열 계산
    const displayValue = formatWithCommas(value);

    /**
     * 입력 변경 시 콤마를 제거한 순수 숫자 문자열을 부모 onChange로 전달합니다.
     * @param {React.ChangeEvent<HTMLInputElement>} e - input 변경 이벤트
     */
    const handleInputChange = (e) => {
        const rawVal = e.target.value;
        const cleanVal = parsePureNumber(rawVal);
        onChange({
            target: {
                name: name || e.target.name,
                value: cleanVal
            }
        });
    };

    /**
     * 숫자·제어키·단축키 외 문자 입력을 사전 차단합니다.
     * @param {React.KeyboardEvent<HTMLInputElement>} e - 키다운 이벤트
     */
    const handleKeyDown = (e) => {
        const allowedKeys = ['Backspace', 'Tab', 'Delete', 'ArrowLeft', 'ArrowRight', 'Home', 'End', 'Enter', '.', 'Process'];
        if (allowedKeys.includes(e.key) || (e.ctrlKey || e.metaKey)) {
            return;
        }
        if (!/^[0-9]$/.test(e.key)) {
            e.preventDefault();
        }
    };

    /**
     * 한글 IME 조합 입력 중 비숫자 문자 혼입을 방지합니다.
     * @param {React.CompositionEvent<HTMLInputElement>} e - IME 조합 이벤트
     */
    const handleComposition = (e) => {
        e.preventDefault();
    };

    return (
        <input
            type="text"
            inputMode="decimal"
            name={name}
            value={displayValue}
            onChange={handleInputChange}
            onKeyDown={handleKeyDown}
            onCompositionStart={handleComposition}
            onCompositionUpdate={handleComposition}
            onCompositionEnd={(e) => {
                const cleanVal = parsePureNumber(e.target.value);
                onChange({ target: { name: name || e.target.name, value: cleanVal } });
            }}
            disabled={disabled}
            placeholder={placeholder || "0"}
            className={className}
            style={{
                width: '100%',
                padding: '6px 10px',
                borderRadius: '4px',
                border: invalid ? '2px solid #ef4444' : '1px solid #ccc',
                backgroundColor: invalid ? '#fef2f2' : disabled ? '#f1f5f9' : '#fff',
                color: invalid ? '#991b1b' : '#333',
                fontWeight: invalid ? 'bold' : 'normal',
                boxShadow: invalid ? '0 0 0 3px rgba(239, 68, 68, 0.25)' : 'none',
                ...style
            }}
        />
    );
};

export default NumericFormattedInput;
