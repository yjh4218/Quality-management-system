import React, { useState, useEffect, useMemo } from 'react';
import { Autocomplete, TextField, Chip } from '@mui/material';
import { classifyRecipients, fetchRecipientDirectory } from '../../api';

/**
 * @fileoverview 제조사 수신자 자동완성 및 타 제조사 오발송 차단 컴포넌트
 * @description 선택된 제조사(`manufacturerName`) 소속 담당자와 선택적 사내 담당자(`allowInternal`)만 자동완성 후보로 노출하여 타 제조사 연락처 노출을 원천 차단합니다.
 *              이미 입력·선택된 이메일 중 타 제조사 소속 이메일이 감지되면 빨간색 `Chip` 경고 및 `role="alert"` 경고 배너를 표시하고 `onCrossVendorChange` 콜백으로 상위에 알립니다.
 *              콤마(`,`), 세미콜론(`;`), Enter, 포커스 아웃(이메일 형식 검증 시)을 통한 다중 이메일 토큰 입력을 지원합니다.
 *              Tailwind CSS 미사용 (MUI `Autocomplete`/`TextField`/`Chip` `sx` 및 인라인 `style` 전용).
 * @api fetchRecipientDirectory (`recipients` prop 미전달 시 수신자 디렉토리 조회)
 * @related DocumentRequestModal
 */

// 회사명 비교용 공백·대소문자 정규화 헬퍼
const normalizeCompany = (name) => (name || '').trim().toLowerCase();

/**
 * 수신자 항목이 사내(본사) 담당자인지 판별합니다.
 * @param {Object} item - 수신자 디렉토리 항목
 * @returns {boolean} 사내 담당자 여부
 */
const isInternalCompany = (item) => {
    if (!item) return false;
    const role = (item.role || '').toUpperCase();
    const company = normalizeCompany(item.companyName);
    // ROLE_MANUFACTURER는 무조건 외부 제조사로 분류
    if (role.includes('ROLE_MANUFACTURER')) return false;
    if (!company || company.includes('hq') || company.includes('본사') || company === '-') return true;
    return !role.includes('MANUFACTURER');
};

/**
 * 콤마/세미콜론 구분 문자열 또는 배열을 정제된 이메일 문자열 배열로 파싱합니다.
 * @param {string|Array<string>} val - 입력 값
 * @returns {string[]} 이메일 배열
 */
const parseEmailList = (val) => {
    if (Array.isArray(val)) {
        return val.map(v => String(v || '').trim()).filter(Boolean);
    }
    if (typeof val === 'string') {
        return val.split(/[,;]/).map(v => v.trim()).filter(Boolean);
    }
    return [];
};

/**
 * 제조사 수신자 자동완성 및 타 제조사 오발송 방지 입력 컴포넌트
 * @param {Object} props
 * @param {string} [props.manufacturerName=''] - 기준 제조사명
 * @param {string|Array<string>} [props.value=''] - 선택된 이메일 문자열(콤마 구분) 또는 배열
 * @param {Function} [props.onChange] - 변경된 이메일 목록 콜백
 * @param {Array<Object>|null} [props.recipients=null] - 외부 주입 수신자 디렉토리 (미전달 시 API 조회)
 * @param {boolean} [props.allowInternal=true] - 사내 담당자 후보 포함 여부
 * @param {string} [props.placeholder] - 입력 필드 placeholder
 * @param {Function} [props.onCrossVendorChange] - 타 제조사 충돌 상태 콜백 `(hasConflict, conflicts) => void`
 * @param {boolean} [props.disabled=false] - 비활성화 여부
 * @param {'small'|'medium'} [props.size='small'] - MUI Autocomplete 크기
 * @returns {JSX.Element} 자동완성 입력 및 오발송 경고 UI
 */
const ManufacturerRecipientAutocomplete = ({
    manufacturerName = '',
    value = '',
    onChange,
    recipients = null,
    allowInternal = true,
    placeholder = '담당자 이름 또는 이메일 입력 (콤마·Enter로 다중 선택)',
    onCrossVendorChange,
    disabled = false,
    size = 'small'
}) => {
    // 수신자 디렉토리 목록 및 자동완성 입력창 텍스트 상태
    const [directory, setDirectory] = useState(Array.isArray(recipients) ? recipients : []);
    const [inputValue, setInputValue] = useState('');

    // 외부 recipients prop이 없으면 수신자 주소록 API를 비동기 로드
    useEffect(() => {
        if (Array.isArray(recipients)) {
            setDirectory(recipients);
            return;
        }
        let mounted = true;
        fetchRecipientDirectory().then((list) => {
            if (mounted && Array.isArray(list)) {
                setDirectory(list);
            }
        });
        return () => { mounted = false; };
    }, [recipients]);

    const targetMfrNorm = normalizeCompany(manufacturerName);

    // 이메일(소문자) -> 수신자 정보 빠른 조회용 Map 생성
    const emailDirectoryMap = useMemo(() => {
        const map = new Map();
        directory.forEach((item) => {
            const em = (item?.email || '').trim().toLowerCase();
            if (em && !map.has(em)) {
                map.set(em, item);
            }
        });
        return map;
    }, [directory]);

    // 해당 제조사 소속 담당자(+ 선택적으로 사내 담당자)만 후보로 노출 (타 제조사 원천 제외)
    const filteredOptions = useMemo(() => {
        return directory.filter((item) => {
            if (!item || !item.email) return false;
            const itemCompanyNorm = normalizeCompany(item.companyName);
            const matchesMfr = targetMfrNorm && itemCompanyNorm === targetMfrNorm;
            if (matchesMfr) return true;
            if (allowInternal && isInternalCompany(item)) return true;
            return false;
        });
    }, [directory, targetMfrNorm, allowInternal]);

    const selectedEmails = useMemo(() => parseEmailList(value), [value]);

    // 타 제조사 소속 이메일 감지 (오발송 방지 핵심 로직)
    const crossVendorConflicts = useMemo(() => {
        if (!targetMfrNorm) return [];
        const conflicts = [];
        selectedEmails.forEach((email) => {
            const entry = emailDirectoryMap.get(email.toLowerCase());
            if (!entry) return;
            const entryCompanyNorm = normalizeCompany(entry.companyName);
            // 사내 담당자가 아니면서 대상 제조사명과 다르면 타 제조사 오발송 충돌로 판정
            if (
                entryCompanyNorm &&
                entryCompanyNorm !== targetMfrNorm &&
                !isInternalCompany(entry)
            ) {
                conflicts.push({
                    email,
                    companyName: entry.companyName
                });
            }
        });
        return conflicts;
    }, [selectedEmails, emailDirectoryMap, targetMfrNorm]);

    // 서버 분류로 등록 담당자가 아닌 주소를 주황색으로 표시한다.
    const [unregistered, setUnregistered] = useState(() => new Set());
    const selectedKey = selectedEmails.join(',');
    useEffect(() => {
        if (!selectedKey) {
            setUnregistered(new Set());
            return undefined;
        }
        let mounted = true;
        classifyRecipients(manufacturerName ? [manufacturerName] : [], selectedKey.split(','))
            .then(({ data }) => {
                if (mounted) {
                    setUnregistered(new Set(Object.keys(data || {}).filter((email) => data[email] === 'UNREGISTERED')));
                }
            })
            .catch(() => { if (mounted) setUnregistered(new Set()); });
        return () => { mounted = false; };
    }, [selectedKey, manufacturerName]);

    // 타 제조사 충돌 상태 변경 시 상위 모달에 전파(발송 버튼 비활성화 등 연동)
    useEffect(() => {
        if (typeof onCrossVendorChange === 'function') {
            onCrossVendorChange(crossVendorConflicts.length > 0, crossVendorConflicts);
        }
    }, [crossVendorConflicts, onCrossVendorChange]);

    /**
     * 대소문자 무시 중복 제거 후 부모 onChange 형식(배열 또는 콤마 문자열)에 맞춰 전달합니다.
     * @param {Array<string>} nextEmails - 갱신할 이메일 목록
     */
    const emitChange = (nextEmails) => {
        const deduped = [];
        const seen = new Set();
        nextEmails.forEach((raw) => {
            const trimmed = String(raw || '').trim();
            if (!trimmed) return;
            const key = trimmed.toLowerCase();
            if (!seen.has(key)) {
                seen.add(key);
                deduped.push(trimmed);
            }
        });
        if (typeof onChange === 'function') {
            onChange(Array.isArray(value) ? deduped : deduped.join(', '));
        }
    };

    const commitTokens = (rawText) => {
        const tokens = String(rawText || '')
            .split(/[,;\s]+/)
            .map(t => t.trim())
            .filter(Boolean);
        if (tokens.length === 0) return;
        emitChange([...selectedEmails, ...tokens]);
        setInputValue('');
    };

    return (
        <div
            onClick={(e) => e.stopPropagation()}
            style={{ display: 'flex', flexDirection: 'column', gap: '6px', width: '100%' }}
        >
            <Autocomplete
                multiple
                freeSolo
                openOnFocus={filteredOptions.length > 0}
                size={size}
                disabled={disabled}
                options={filteredOptions}
                value={selectedEmails}
                inputValue={inputValue}
                filterOptions={(options, state) => {
                    const kw = (state.inputValue || '').trim().toLowerCase();
                    if (!kw) return options;
                    return options.filter((opt) => {
                        const haystack = [
                            opt.companyName,
                            opt.name,
                            opt.department,
                            opt.position,
                            opt.email
                        ].filter(Boolean).join(' ').toLowerCase();
                        return haystack.includes(kw);
                    });
                }}
                getOptionLabel={(option) => {
                    if (typeof option === 'string') return option;
                    return option.email || '';
                }}
                isOptionEqualToValue={(option, val) => {
                    const optEmail = (typeof option === 'string' ? option : option?.email || '').trim().toLowerCase();
                    const valEmail = (typeof val === 'string' ? val : val?.email || '').trim().toLowerCase();
                    return optEmail === valEmail;
                }}
                onChange={(event, newValue) => {
                    const nextEmails = newValue.map((item) =>
                        typeof item === 'string' ? item.trim() : (item?.email || '').trim()
                    ).filter(Boolean);
                    emitChange(nextEmails);
                    setInputValue('');
                }}
                onInputChange={(event, newInput, reason) => {
                    if (reason === 'input' && /[,;]/.test(newInput)) {
                        commitTokens(newInput);
                        return;
                    }
                    setInputValue(newInput);
                }}
                renderTags={(tagValue, getTagProps) =>
                    tagValue.map((email, index) => {
                        const { key, ...tagProps } = getTagProps({ index });
                        const entry = emailDirectoryMap.get(email.toLowerCase());
                        const entryCompanyNorm = normalizeCompany(entry?.companyName);
                        const isCrossVendor = Boolean(
                            targetMfrNorm &&
                            entry &&
                            entryCompanyNorm &&
                            entryCompanyNorm !== targetMfrNorm &&
                            !isInternalCompany(entry)
                        );
                        const labelText = entry
                            ? `${entry.name || email} (${email})`
                            : email;
                        const isUnregistered = !isCrossVendor && unregistered.has(email.trim().toLowerCase());

                        return (
                            <Chip
                                key={key}
                                {...tagProps}
                                size="small"
                                label={isCrossVendor || isUnregistered ? `⚠️ ${labelText}` : labelText}
                                title={isUnregistered ? '등록된 담당자가 아닙니다' : undefined}
                                sx={{
                                    maxWidth: '100%',
                                    height: '24px',
                                    fontSize: '11.5px',
                                    fontWeight: 600,
                                    backgroundColor: isCrossVendor ? '#fef2f2' : isUnregistered ? '#fff7ed' : '#eff6ff',
                                    color: isCrossVendor ? '#b91c1c' : isUnregistered ? '#c2410c' : '#1e40af',
                                    border: isCrossVendor ? '1px solid #ef4444' : isUnregistered ? '1px solid #fb923c' : '1px solid #bfdbfe',
                                    '& .MuiChip-deleteIcon': {
                                        color: isCrossVendor ? '#dc2626' : isUnregistered ? '#ea580c' : '#3b82f6',
                                        fontSize: '15px'
                                    }
                                }}
                            />
                        );
                    })
                }
                renderOption={(props, option) => {
                    const { key, ...optionProps } = props;
                    const companyLabel = option.companyName || '사내';
                    const nameLabel = option.name || option.username || '-';
                    const deptPos = [option.department, option.position].filter(Boolean).join('/');
                    const alreadySelected = selectedEmails.some(
                        e => e.toLowerCase() === (option.email || '').toLowerCase()
                    );

                    return (
                        <li
                            key={key || option.email}
                            {...optionProps}
                            style={{
                                display: 'flex',
                                alignItems: 'center',
                                justifyContent: 'space-between',
                                gap: '8px',
                                padding: '8px 12px',
                                fontSize: '12.5px',
                                borderBottom: '1px solid #f1f5f9',
                                opacity: alreadySelected ? 0.55 : 1
                            }}
                        >
                            <div style={{ minWidth: 0, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                                <span style={{ fontWeight: 700, color: '#0f172a' }}>[{companyLabel}]</span>{' '}
                                <span style={{ fontWeight: 600, color: '#1e293b' }}>{nameLabel}</span>
                                {deptPos && <span style={{ color: '#64748b' }}> ({deptPos})</span>}
                                <span style={{ color: '#94a3b8' }}> · </span>
                                <span style={{ color: '#0284c7', fontFamily: 'monospace' }}>{option.email}</span>
                            </div>
                            {alreadySelected && (
                                <span style={{ fontSize: '11px', color: '#059669', fontWeight: 700, flexShrink: 0 }}>
                                    선택됨
                                </span>
                            )}
                        </li>
                    );
                }}
                renderInput={(params) => (
                    <TextField
                        {...params}
                        placeholder={selectedEmails.length === 0 ? placeholder : ''}
                        onBlur={() => {
                            if (inputValue.trim() && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(inputValue.trim())) {
                                commitTokens(inputValue);
                            }
                        }}
                        sx={{
                            '& .MuiOutlinedInput-root': {
                                backgroundColor: selectedEmails.length === 0 ? '#fffbeb' : '#ffffff',
                                borderRadius: '8px',
                                fontSize: '12.5px',
                                padding: '3px 8px',
                                '& fieldset': {
                                    borderColor: crossVendorConflicts.length > 0
                                        ? '#ef4444'
                                        : (selectedEmails.length === 0 ? '#f59e0b' : '#cbd5e1')
                                },
                                '&:hover fieldset': {
                                    borderColor: crossVendorConflicts.length > 0 ? '#dc2626' : '#0284c7'
                                }
                            }
                        }}
                    />
                )}
            />

            {crossVendorConflicts.length > 0 && (
                <div
                    role="alert"
                    style={{
                        display: 'flex',
                        flexWrap: 'wrap',
                        alignItems: 'center',
                        gap: '6px',
                        padding: '6px 10px',
                        borderRadius: '6px',
                        backgroundColor: '#fef2f2',
                        border: '1px solid #fecaca',
                        color: '#b91c1c',
                        fontSize: '12px',
                        fontWeight: 700
                    }}
                >
                    {crossVendorConflicts.map((c) => (
                        <span key={c.email}>
                            ⚠️ 타 제조사({c.companyName}) 소속 이메일입니다 — 오발송 주의 ({c.email})
                        </span>
                    ))}
                </div>
            )}
        </div>
    );
};

export default ManufacturerRecipientAutocomplete;
