/**
 * @fileoverview 관리자 전용 OpenAPI 3 / Swagger API 명세 뷰어 페이지 컴포넌트
 * @description 백엔드 `/v3/api-docs/swagger-config` 및 그룹별 OpenAPI JSON을 조회하여
 * 엔드포인트 목록, 메서드/태그/키워드 필터링, 요청·응답 스키마 미리보기, Raw JSON 뷰를 제공합니다.
 * `ROLE_ADMIN` 권한 검증 및 `specCacheRef` 메모리 캐싱을 사용하며,
 * 스타일은 Tailwind 미사용 정책에 따라 인라인 스타일을 사용합니다.
 * @api api.get('/v3/api-docs/swagger-config'), api.get('/v3/api-docs/:group')
 * @related CommonLoadingView, useDataLoading
 */

import React, { useState, useEffect, useMemo, useCallback, useRef } from 'react';
import { toast } from 'react-toastify';
import api, { getBaseURL } from './api';
import CommonLoadingView from './components/common/CommonLoadingView';
import useDataLoading from './hooks/useDataLoading';

const INITIAL_GROUP_NAME = '01-인증·관리자';
const ENDPOINT_RENDER_THRESHOLD = 60;
const ENDPOINT_PAGE_SIZE = 50;

const FALLBACK_GROUPS = [
    {
        name: '00-전체-API',
        path: '/v3/api-docs/00-전체-API',
        label: '00. 전체 시스템 통합 API',
        desc: '/api/** · /uploads/** · / 전체 엔드포인트 통합 OpenAPI 3 명세'
    },
    {
        name: '01-인증·관리자',
        path: '/v3/api-docs/01-인증·관리자',
        label: '01. 인증 · 계정 · 시스템 관리',
        desc: '로그인/세션/비밀번호 재설정, 사용자/권한/로그/휴지통, 버그리포트, 시스템 설정'
    },
    {
        name: '02-품목·포장사양',
        path: '/v3/api-docs/02-품목·포장사양',
        label: '02. 품목 · 포장사양 · 규제',
        desc: '제품코드 마스터, 포장사양서/공간비율/BOM, 유통채널, 전성분 규제, 의료기기'
    },
    {
        name: '03-입고품질·생산감리',
        path: '/v3/api-docs/03-입고품질·생산감리',
        label: '03. 입고품질 · COA · 감리 · 서류',
        desc: 'WMS 입고품질, COA 일괄 요청/이력, 생산·제조사 감리, 협력사 서류, /uploads/**'
    },
    {
        name: '04-클레임·NCR·CAPA·감사',
        path: '/v3/api-docs/04-클레임·NCR·CAPA·감사',
        label: '04. 클레임 · NCR · CAPA · eQMS',
        desc: '클레임/PPM, 안전성 평가, NCR/CAPA, ISO 13485/9001/GMP 및 21 CFR Part 11'
    },
    {
        name: '05-전자결재·동적화면·공통',
        path: '/v3/api-docs/05-전자결재·동적화면·공통',
        label: '05. 전자결재 · 동적화면 · 공통',
        desc: '전자결재, 부서/조직, 공지/알림/메일, 정적·노코드 동적 대시보드 및 메뉴'
    }
];

const METHOD_COLORS = {
    GET: { bg: '#e0f2fe', color: '#0369a1', border: '#bae6fd' },
    POST: { bg: '#dcfce7', color: '#15803d', border: '#bbf7d0' },
    PUT: { bg: '#fef3c7', color: '#b45309', border: '#fde68a' },
    PATCH: { bg: '#ede9fe', color: '#6d28d9', border: '#ddd6fe' },
    DELETE: { bg: '#fee2e2', color: '#b91c1c', border: '#fecaca' }
};

/**
 * OpenAPI 스키마의 `$ref`, 배열, 객체 속성을 재귀적으로 요약 미리보기 형태로 변환합니다.
 * @param {Object} schema - OpenAPI 스키마 객체
 * @param {Object} schemas - `#/components/schemas` 맵
 * @param {number} [depth=0] - 현재 순회 깊이 (최대 2단계 제한)
 * @param {Set<string>} [seen=new Set()] - 순환 참조 방지용 스키마명 집합
 * @returns {*|null} 요약된 스키마 구조 또는 타입 문자열
 */
/**
 * OpenAPI 스키마($ref 포함)를 순환 참조 안전 깊이(depth<=2)까지 미리보기 JSON으로 풀어낸다.
 * @param {object} schema - OpenAPI schema 객체
 * @param {object} schemas - components.schemas 맵
 * @param {number} depth - 현재 재귀 깊이
 * @param {Set<string>} seen - 순환 참조 방지용 방문 집합
 * @returns {*} 미리보기용 단순화 데이터
 */
function resolveSchemaPreview(schema, schemas, depth = 0, seen = new Set()) {
    if (!schema || typeof schema !== 'object') return null;
    if (schema.$ref) {
        const refName = String(schema.$ref).replace('#/components/schemas/', '');
        if (seen.has(refName) || depth >= 2) {
            return refName;
        }
        const target = schemas?.[refName];
        if (!target) return refName;
        const nextSeen = new Set(seen);
        nextSeen.add(refName);
        return resolveSchemaPreview(target, schemas, depth + 1, nextSeen);
    }
    if (schema.type === 'array' && schema.items) {
        return [resolveSchemaPreview(schema.items, schemas, depth + 1, seen)];
    }
    if (schema.properties && typeof schema.properties === 'object') {
        const summary = {};
        Object.entries(schema.properties).slice(0, 12).forEach(([propName, propSchema]) => {
            summary[propName] = resolveSchemaPreview(propSchema, schemas, depth + 1, seen);
        });
        return summary;
    }
    return schema.format ? `${schema.type || 'string'}(${schema.format})` : (schema.type || 'object');
}

/**
 * 단일 API 엔드포인트 행 및 확장 시 파라미터·요청 바디·응답 스키마를 표시하는 메모이제이션 컴포넌트
 * @param {Object} props
 * @param {Object} props.op - 엔드포인트 메타데이터(method, path, summary, parameters, requestBody, responses)
 * @param {boolean} props.isExpanded - 상세 펼침 여부
 * @param {Function} props.onToggle - 행 클릭 시 펼침 토글 핸들러
 * @param {Object} props.schemas - OpenAPI components.schemas 객체
 * @returns {JSX.Element} 엔드포인트 아코디언 행 UI
 */
/**
 * 개별 API 엔드포인트 행 컴포넌트(React.memo로 클릭 시 단일 행만 리렌더링).
 */
const EndpointRow = React.memo(function EndpointRow({ op, isExpanded, onToggle, schemas }) {
    const badgeStyle = METHOD_COLORS[op.method] || METHOD_COLORS.GET;

    const expandedDetail = useMemo(() => {
        if (!isExpanded) return null;

        let requestBodyText = '';
        if (op.requestBody?.content) {
            const jsonContent = op.requestBody.content['application/json']
                || Object.values(op.requestBody.content)[0];
            if (jsonContent?.schema) {
                try {
                    const resolved = resolveSchemaPreview(jsonContent.schema, schemas);
                    requestBodyText = resolved ? JSON.stringify(resolved, null, 2) : '';
                } catch {
                    requestBodyText = '';
                }
            }
        }

        const responseEntries = Object.entries(op.responses || {}).map(([code, resObj]) => {
            const jsonMedia = resObj?.content?.['application/json'] || resObj?.content?.['*/*'];
            let schemaPreview = '';
            if (jsonMedia?.schema) {
                try {
                    const resolved = resolveSchemaPreview(jsonMedia.schema, schemas);
                    schemaPreview = typeof resolved === 'string' ? resolved : JSON.stringify(resolved);
                } catch {
                    schemaPreview = '';
                }
            }
            return {
                code,
                description: resObj?.description || '',
                schemaPreview
            };
        });

        return { requestBodyText, responseEntries };
    }, [isExpanded, op, schemas]);

    return (
        <div
            data-testid="api-endpoint-row"
            data-expanded={isExpanded ? 'true' : 'false'}
            style={{
                border: isExpanded ? '1px solid #93c5fd' : '1px solid #e2e8f0',
                borderRadius: '8px',
                backgroundColor: '#ffffff',
                overflow: 'hidden'
            }}
        >
            <div
                onClick={() => onToggle(op.key)}
                style={{
                    padding: '8px 12px',
                    display: 'flex',
                    alignItems: 'center',
                    gap: '10px',
                    cursor: 'pointer',
                    backgroundColor: isExpanded ? '#f8fafc' : '#ffffff',
                    flexWrap: 'wrap'
                }}
            >
                <span
                    style={{
                        minWidth: '58px',
                        textAlign: 'center',
                        padding: '2px 6px',
                        borderRadius: '5px',
                        fontSize: '11px',
                        fontWeight: 800,
                        backgroundColor: badgeStyle.bg,
                        color: badgeStyle.color,
                        border: `1px solid ${badgeStyle.border}`
                    }}
                >
                    {op.method}
                </span>
                <code style={{ fontSize: '13px', fontWeight: 700, color: '#0f172a', wordBreak: 'break-all' }}>
                    {op.path}
                </code>
                <span style={{ fontSize: '12px', color: '#475569', flex: 1, minWidth: '180px' }}>
                    {op.summary}
                </span>
                <span
                    style={{
                        fontSize: '11px',
                        color: '#64748b',
                        backgroundColor: '#f1f5f9',
                        padding: '2px 8px',
                        borderRadius: '999px',
                        whiteSpace: 'nowrap'
                    }}
                >
                    {op.tags.join(', ')}
                </span>
            </div>

            {isExpanded && expandedDetail && (
                <div
                    data-testid="api-endpoint-detail"
                    style={{
                        padding: '10px 14px',
                        borderTop: '1px solid #e2e8f0',
                        backgroundColor: '#f8fafc',
                        fontSize: '12px',
                        color: '#334155',
                        display: 'flex',
                        flexDirection: 'column',
                        gap: '6px'
                    }}
                >
                    {op.description && (
                        <div><strong>설명:</strong> {op.description}</div>
                    )}
                    <div>
                        <strong>Operation ID:</strong> <code>{op.operationId || '-'}</code>
                    </div>
                    {op.parameters.length > 0 && (
                        <div>
                            <strong>파라미터 ({op.parameters.length}):</strong>{' '}
                            {op.parameters.map((p) => `${p.name} (${p.in}${p.required ? ', 필수' : ''})`).join(', ')}
                        </div>
                    )}
                    {op.requestBody && (
                        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                            <div>
                                <strong>Request Body:</strong>{' '}
                                <code>{Object.keys(op.requestBody.content || {}).join(', ') || 'defined'}</code>
                            </div>
                            {expandedDetail.requestBodyText && (
                                <pre
                                    style={{
                                        margin: 0,
                                        padding: '8px 10px',
                                        borderRadius: '6px',
                                        backgroundColor: '#0f172a',
                                        color: '#e2e8f0',
                                        fontSize: '11px',
                                        maxHeight: '180px',
                                        overflow: 'auto'
                                    }}
                                >
                                    {expandedDetail.requestBodyText}
                                </pre>
                            )}
                        </div>
                    )}
                    <div>
                        <strong>응답 코드:</strong>{' '}
                        {expandedDetail.responseEntries.length > 0
                            ? expandedDetail.responseEntries
                                .map((r) => `${r.code}${r.description ? `(${r.description})` : ''}`)
                                .join(', ')
                            : '200'}
                    </div>
                </div>
            )}
        </div>
    );
});

/**
 * 관리자 전용 OpenAPI 3 명세 탐색 페이지 컴포넌트
 * @param {Object} props
 * @param {Object} props.user - 현재 로그인한 사용자 정보 (`ROLE_ADMIN` 여부 판별)
 * @returns {JSX.Element} API 그룹 선택, 엔드포인트 필터링 및 상세/Raw JSON 뷰어 UI
 */
const ApiDocsPage = ({ user }) => {
    const isAdmin = Boolean(
        user?.roles?.some((r) => String(r?.authority || r || '').includes('ROLE_ADMIN'))
    );

    const baseUrl = useMemo(() => {
        const raw = getBaseURL() || window.location.origin || '';
        return raw.replace(/\/+$/, '');
    }, []);

    const isCrossOrigin = useMemo(() => {
        try {
            return new URL(baseUrl, window.location.origin).origin !== window.location.origin;
        } catch {
            return false;
        }
    }, [baseUrl]);

    const { loading: isSpecLoading, startLoading, finishLoading } = useDataLoading(false);
    const specCacheRef = useRef(new Map());

    const [groups, setGroups] = useState(FALLBACK_GROUPS);
    const [selectedGroupName, setSelectedGroupName] = useState(INITIAL_GROUP_NAME);
    const [swaggerConfigOk, setSwaggerConfigOk] = useState(null);
    const [configError, setConfigError] = useState('');
    const [specData, setSpecData] = useState(null);
    const [specError, setSpecError] = useState('');
    const [viewMode, setViewMode] = useState('endpoints'); // 'endpoints' | 'raw'
    const [searchText, setSearchText] = useState('');
    const [methodFilter, setMethodFilter] = useState('ALL');
    const [tagFilter, setTagFilter] = useState('ALL');
    const [expandedKey, setExpandedKey] = useState(null);
    const [renderLimit, setRenderLimit] = useState(ENDPOINT_PAGE_SIZE);

    const buildAbsoluteUrl = useCallback((relativePath) => {
        const normalized = relativePath.startsWith('/') ? relativePath : `/${relativePath}`;
        return `${baseUrl}${encodeURI(normalized)}`;
    }, [baseUrl]);

    const handleCopy = useCallback(async (text, label = 'URL') => {
        try {
            if (navigator.clipboard?.writeText) {
                await navigator.clipboard.writeText(text);
                toast.success(`${label}을(를) 클립보드에 복사했습니다.`);
                return;
            }
        } catch {
            // fallback below
        }
        toast.info(text);
    }, []);

    const openInNewTab = useCallback((relativePath) => {
        const target = buildAbsoluteUrl(relativePath);
        window.open(target, '_blank', 'noopener,noreferrer');
    }, [buildAbsoluteUrl]);

    const loadSwaggerConfig = useCallback(async () => {
        if (!isAdmin) return;
        try {
            const res = await api.get('/v3/api-docs/swagger-config', { skipLoading: true });
            const urls = Array.isArray(res?.data?.urls) ? res.data.urls : [];
            if (urls.length > 0) {
                const fallbackMap = new Map(FALLBACK_GROUPS.map((g) => [g.name, g]));
                const merged = urls.map((item) => {
                    const name = item.name || item.url?.replace('/v3/api-docs/', '') || '';
                    const fb = fallbackMap.get(name);
                    return {
                        name,
                        path: item.url || `/v3/api-docs/${name}`,
                        label: fb?.label || name,
                        desc: fb?.desc || `OpenAPI 3 그룹 명세 (${item.url})`
                    };
                });
                setGroups(merged);
            }
            setSwaggerConfigOk(true);
            setConfigError('');
        } catch (err) {
            setSwaggerConfigOk(false);
            const status = err?.response?.status;
            setConfigError(
                status === 401 || status === 403
                    ? '관리자(ROLE_ADMIN) 인증 세션이 확인되지 않았습니다.'
                    : 'Swagger 설정 정보를 불러오지 못했습니다.'
            );
        }
    }, [isAdmin]);

    const loadGroupSpec = useCallback(async (groupName, forceRefresh = false) => {
        if (!isAdmin || !groupName) return;
        setSpecError('');
        setExpandedKey(null);
        setTagFilter('ALL');
        setRenderLimit(ENDPOINT_PAGE_SIZE);

        if (!forceRefresh && specCacheRef.current.has(groupName)) {
            setSpecData(specCacheRef.current.get(groupName));
            return;
        }

        startLoading();
        try {
            const encodedGroup = encodeURIComponent(groupName);
            const res = await api.get(`/v3/api-docs/${encodedGroup}`, { skipLoading: true });
            const loaded = res?.data || null;
            if (loaded) {
                specCacheRef.current.set(groupName, loaded);
            }
            setSpecData(loaded);
        } catch (err) {
            setSpecData(null);
            const status = err?.response?.status;
            setSpecError(
                status === 401 || status === 403
                    ? `접근이 차단되었습니다 (HTTP ${status}). ROLE_ADMIN 세션 상태를 확인해 주세요.`
                    : `OpenAPI JSON을 불러오지 못했습니다 (${err?.message || '오류'}).`
            );
        } finally {
            finishLoading();
        }
    }, [isAdmin, startLoading, finishLoading]);

    useEffect(() => {
        if (!isAdmin) {
            specCacheRef.current.clear();
            return;
        }
        loadSwaggerConfig();
    }, [isAdmin, loadSwaggerConfig]);

    useEffect(() => {
        if (!isAdmin) return;
        loadGroupSpec(selectedGroupName, false);
    }, [isAdmin, selectedGroupName, loadGroupSpec]);

    const handleToggleExpand = useCallback((key) => {
        setExpandedKey((prev) => (prev === key ? null : key));
    }, []);

    const handleDownloadJson = useCallback(() => {
        if (!specData) {
            toast.warning('다운로드할 OpenAPI JSON 데이터가 없습니다.');
            return;
        }
        const jsonString = JSON.stringify(specData, null, 2);
        const blob = new Blob([jsonString], { type: 'application/json;charset=utf-8' });
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `openapi-${selectedGroupName}.json`;
        document.body.appendChild(link);
        link.click();
        setTimeout(() => {
            link.remove();
            window.URL.revokeObjectURL(url);
        }, 500);
    }, [specData, selectedGroupName]);

    const parsedOperations = useMemo(() => {
        if (!specData?.paths) return [];
        const list = [];
        const methodsOrder = ['get', 'post', 'put', 'patch', 'delete'];
        Object.entries(specData.paths).forEach(([apiPath, pathItem]) => {
            if (!pathItem || typeof pathItem !== 'object') return;
            methodsOrder.forEach((m) => {
                const op = pathItem[m];
                if (!op) return;
                list.push({
                    key: `${m.toUpperCase()}:${apiPath}`,
                    method: m.toUpperCase(),
                    path: apiPath,
                    summary: op.summary || op.operationId || '',
                    description: op.description || '',
                    operationId: op.operationId || '',
                    tags: Array.isArray(op.tags) && op.tags.length > 0 ? op.tags : ['기타'],
                    parameters: Array.isArray(op.parameters) ? op.parameters : [],
                    requestBody: op.requestBody || null,
                    responses: op.responses || {}
                });
            });
        });
        return list;
    }, [specData]);

    const availableTags = useMemo(() => {
        const tagSet = new Set();
        parsedOperations.forEach((op) => op.tags.forEach((t) => tagSet.add(t)));
        return Array.from(tagSet).sort((a, b) => a.localeCompare(b, 'ko'));
    }, [parsedOperations]);

    const filteredOperations = useMemo(() => {
        const q = searchText.trim().toLowerCase();
        return parsedOperations.filter((op) => {
            if (methodFilter !== 'ALL' && op.method !== methodFilter) return false;
            if (tagFilter !== 'ALL' && !op.tags.includes(tagFilter)) return false;
            if (!q) return true;
            return (
                op.path.toLowerCase().includes(q) ||
                op.summary.toLowerCase().includes(q) ||
                op.description.toLowerCase().includes(q) ||
                op.operationId.toLowerCase().includes(q) ||
                op.tags.some((t) => t.toLowerCase().includes(q))
            );
        });
    }, [parsedOperations, methodFilter, tagFilter, searchText]);

    const rawJsonString = useMemo(() => {
        if (viewMode !== 'raw' || !specData) return '';
        try {
            return JSON.stringify(specData, null, 2);
        } catch {
            return '';
        }
    }, [viewMode, specData]);

    const schemas = useMemo(() => specData?.components?.schemas || {}, [specData]);

    useEffect(() => {
        setRenderLimit(ENDPOINT_PAGE_SIZE);
    }, [selectedGroupName, searchText, methodFilter, tagFilter]);

    const shouldPaginate = filteredOperations.length > ENDPOINT_RENDER_THRESHOLD;
    const visibleOperations = useMemo(() => (
        shouldPaginate ? filteredOperations.slice(0, renderLimit) : filteredOperations
    ), [shouldPaginate, filteredOperations, renderLimit]);

    if (!isAdmin) {
        return (
            <div style={{ padding: '60px 24px', textAlign: 'center', color: '#475569' }}>
                <div style={{ fontSize: '42px', marginBottom: '12px' }}>🔒</div>
                <h3 style={{ margin: '0 0 8px', color: '#0f172a', fontSize: '18px', fontWeight: 700 }}>
                    시스템 관리자(ROLE_ADMIN) 전용 메뉴입니다
                </h3>
                <p style={{ margin: 0, fontSize: '14px' }}>
                    Swagger UI 및 OpenAPI 3 명세 문서는 최고 관리자 계정에서만 열람할 수 있습니다.
                </p>
            </div>
        );
    }

    const activeGroupMeta = groups.find((g) => g.name === selectedGroupName) || groups[0];
    const swaggerUiPath = '/swagger-ui/index.html';
    const swaggerUiFullUrl = buildAbsoluteUrl(swaggerUiPath);

    return (
        <div
            style={{
                padding: '10px 12px',
                height: '100%',
                display: 'flex',
                flexDirection: 'column',
                gap: '10px',
                backgroundColor: '#f1f5f9',
                overflow: 'hidden',
                boxSizing: 'border-box'
            }}
        >
            {/* 상단 헤더 카드 */}
            <div
                className="page-header-standard"
                style={{
                    padding: '12px 16px',
                    backgroundColor: '#ffffff',
                    borderRadius: '12px',
                    border: '1px solid #e2e8f0',
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '12px',
                    flexShrink: 0
                }}
            >
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                    <h2 style={{ margin: 0, fontSize: '18px', fontWeight: 800, color: '#0f172a', display: 'flex', alignItems: 'center', gap: '8px' }}>
                        📘 API 문서 및 OpenAPI 명세 센터
                    </h2>
                    <span
                        style={{
                            fontSize: '11px',
                            fontWeight: 700,
                            padding: '3px 8px',
                            borderRadius: '999px',
                            backgroundColor: '#fef2f2',
                            color: '#b91c1c',
                            border: '1px solid #fecaca',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        🔒 ROLE_ADMIN 전용
                    </span>
                    {swaggerConfigOk === true && (
                        <span
                            style={{
                                fontSize: '11px',
                                fontWeight: 700,
                                padding: '3px 8px',
                                borderRadius: '999px',
                                backgroundColor: '#dcfce7',
                                color: '#15803d',
                                border: '1px solid #bbf7d0',
                                whiteSpace: 'nowrap'
                            }}
                        >
                            ✅ 세션 인증 연결됨 ({groups.length}개 그룹)
                        </span>
                    )}
                    {swaggerConfigOk === false && (
                        <span
                            style={{
                                fontSize: '11px',
                                fontWeight: 700,
                                padding: '3px 8px',
                                borderRadius: '999px',
                                backgroundColor: '#fff7ed',
                                color: '#c2410c',
                                border: '1px solid #fed7aa'
                            }}
                        >
                            ⚠️ {configError}
                        </span>
                    )}
                </div>

                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <button
                        type="button"
                        onClick={() => openInNewTab(swaggerUiPath)}
                        style={{
                            padding: '7px 14px',
                            borderRadius: '8px',
                            border: 'none',
                            backgroundColor: '#2563eb',
                            color: '#ffffff',
                            fontSize: '13px',
                            fontWeight: 700,
                            cursor: 'pointer',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        🚀 Swagger UI 새 탭 열기 ({swaggerUiPath})
                    </button>
                    <button
                        type="button"
                        onClick={() => handleCopy(swaggerUiFullUrl, 'Swagger UI URL')}
                        style={{
                            padding: '7px 12px',
                            borderRadius: '8px',
                            border: '1px solid #cbd5e1',
                            backgroundColor: '#ffffff',
                            color: '#334155',
                            fontSize: '12px',
                            fontWeight: 600,
                            cursor: 'pointer',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        📋 URL 복사
                    </button>
                    <button
                        type="button"
                        onClick={() => {
                            specCacheRef.current.clear();
                            loadSwaggerConfig();
                            loadGroupSpec(selectedGroupName, true);
                        }}
                        style={{
                            padding: '7px 12px',
                            borderRadius: '8px',
                            border: '1px solid #cbd5e1',
                            backgroundColor: '#f8fafc',
                            color: '#334155',
                            fontSize: '12px',
                            fontWeight: 600,
                            cursor: 'pointer',
                            whiteSpace: 'nowrap'
                        }}
                    >
                        🔄 새로고침
                    </button>
                </div>
            </div>

            {/* Swagger UI 접속 안내 바 */}
            <div
                style={{
                    padding: '8px 14px',
                    backgroundColor: '#eff6ff',
                    border: '1px solid #bfdbfe',
                    borderRadius: '10px',
                    display: 'flex',
                    flexWrap: 'wrap',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    gap: '8px',
                    fontSize: '12px',
                    color: '#1e3a8a',
                    flexShrink: 0
                }}
            >
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <strong>Swagger UI 경로:</strong>
                    <code style={{ backgroundColor: '#ffffff', padding: '2px 6px', borderRadius: '4px', border: '1px solid #bfdbfe', fontWeight: 700 }}>
                        {swaggerUiFullUrl}
                    </code>
                    <span style={{ color: '#475569' }}>
                        | OpenAPI JSON: <code style={{ fontWeight: 700 }}>{activeGroupMeta?.path}</code>
                    </span>
                </div>
                {isCrossOrigin && (
                    <span style={{ color: '#475569', fontSize: '11px' }}>
                        ℹ️ 분리 도메인 환경에서도 아래 인앱 탐색기를 통해 로그인 세션 그대로 전체/도메인별 명세를 즉시 조회할 수 있습니다.
                    </span>
                )}
            </div>

            {/* 본문 2단 영역: 좌측 그룹 목록 + 우측 OpenAPI 탐색기 */}
            <div
                style={{
                    flex: 1,
                    minHeight: 0,
                    display: 'flex',
                    gap: '10px',
                    overflow: 'hidden',
                    flexWrap: 'wrap'
                }}
            >
                {/* 좌측 패널: OpenAPI JSON 도메인 그룹 목록 */}
                <div
                    style={{
                        width: '350px',
                        minWidth: '290px',
                        flexShrink: 0,
                        backgroundColor: '#ffffff',
                        borderRadius: '12px',
                        border: '1px solid #e2e8f0',
                        display: 'flex',
                        flexDirection: 'column',
                        overflow: 'hidden',
                        maxHeight: '100%'
                    }}
                >
                    <div
                        style={{
                            padding: '10px 14px',
                            borderBottom: '1px solid #e2e8f0',
                            backgroundColor: '#f8fafc',
                            display: 'flex',
                            justifyContent: 'space-between',
                            alignItems: 'center',
                            flexShrink: 0
                        }}
                    >
                        <span style={{ fontSize: '13px', fontWeight: 800, color: '#0f172a' }}>
                            OpenAPI JSON 도메인 그룹 ({groups.length})
                        </span>
                        <span style={{ fontSize: '11px', color: '#64748b' }}>/v3/api-docs/{'{group}'}</span>
                    </div>

                    <div style={{ flex: 1, overflowY: 'auto', padding: '8px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
                        {/* Swagger UI 바로가기 항목 */}
                        <div
                            style={{
                                padding: '10px 12px',
                                borderRadius: '10px',
                                border: '1px solid #93c5fd',
                                backgroundColor: '#f0f9ff',
                                display: 'flex',
                                flexDirection: 'column',
                                gap: '6px'
                            }}
                        >
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                                <span style={{ fontSize: '13px', fontWeight: 800, color: '#0369a1' }}>
                                    🌐 Swagger UI (대화형 API 콘솔)
                                </span>
                                <button
                                    type="button"
                                    onClick={() => openInNewTab(swaggerUiPath)}
                                    style={{
                                        padding: '4px 10px',
                                        borderRadius: '6px',
                                        border: 'none',
                                        backgroundColor: '#0284c7',
                                        color: '#ffffff',
                                        fontSize: '11px',
                                        fontWeight: 700,
                                        cursor: 'pointer',
                                        whiteSpace: 'nowrap'
                                    }}
                                >
                                    ↗️ 접속하기
                                </button>
                            </div>
                            <code style={{ fontSize: '11px', color: '#0c4a6e', wordBreak: 'break-all' }}>
                                {swaggerUiPath}
                            </code>
                        </div>

                        {/* 그룹별 OpenAPI JSON 카드 */}
                        {groups.map((grp) => {
                            const isSelected = grp.name === selectedGroupName;
                            const fullJsonUrl = buildAbsoluteUrl(grp.path);
                            return (
                                <div
                                    key={grp.name}
                                    onClick={() => setSelectedGroupName(grp.name)}
                                    style={{
                                        padding: '10px 12px',
                                        borderRadius: '10px',
                                        border: isSelected ? '2px solid #2563eb' : '1px solid #e2e8f0',
                                        backgroundColor: isSelected ? '#eff6ff' : '#ffffff',
                                        cursor: 'pointer',
                                        display: 'flex',
                                        flexDirection: 'column',
                                        gap: '5px',
                                        transition: 'border-color 0.15s'
                                    }}
                                >
                                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '6px' }}>
                                        <span style={{ fontSize: '13px', fontWeight: 700, color: isSelected ? '#1d4ed8' : '#0f172a' }}>
                                            {grp.label}
                                        </span>
                                        {isSelected && (
                                            <span style={{ fontSize: '10px', fontWeight: 700, color: '#2563eb', whiteSpace: 'nowrap' }}>
                                                ● 선택됨
                                            </span>
                                        )}
                                    </div>
                                    <code style={{ fontSize: '11px', color: '#334155', backgroundColor: '#f8fafc', padding: '2px 6px', borderRadius: '4px', wordBreak: 'break-all' }}>
                                        {grp.path}
                                    </code>
                                    <div style={{ fontSize: '11px', color: '#64748b', lineHeight: 1.4 }}>{grp.desc}</div>
                                    <div style={{ display: 'flex', gap: '6px', marginTop: '2px' }} onClick={(e) => e.stopPropagation()}>
                                        <button
                                            type="button"
                                            onClick={() => setSelectedGroupName(grp.name)}
                                            style={{
                                                padding: '3px 8px',
                                                borderRadius: '5px',
                                                border: '1px solid #cbd5e1',
                                                backgroundColor: '#ffffff',
                                                color: '#1e293b',
                                                fontSize: '11px',
                                                fontWeight: 600,
                                                cursor: 'pointer',
                                                whiteSpace: 'nowrap'
                                            }}
                                        >
                                            👁️ 명세 보기
                                        </button>
                                        <button
                                            type="button"
                                            onClick={() => openInNewTab(grp.path)}
                                            style={{
                                                padding: '3px 8px',
                                                borderRadius: '5px',
                                                border: '1px solid #cbd5e1',
                                                backgroundColor: '#ffffff',
                                                color: '#0369a1',
                                                fontSize: '11px',
                                                fontWeight: 600,
                                                cursor: 'pointer',
                                                whiteSpace: 'nowrap'
                                            }}
                                        >
                                            ↗️ 새 탭
                                        </button>
                                        <button
                                            type="button"
                                            onClick={() => handleCopy(fullJsonUrl, `${grp.name} JSON URL`)}
                                            style={{
                                                padding: '3px 8px',
                                                borderRadius: '5px',
                                                border: '1px solid #cbd5e1',
                                                backgroundColor: '#ffffff',
                                                color: '#475569',
                                                fontSize: '11px',
                                                fontWeight: 600,
                                                cursor: 'pointer',
                                                whiteSpace: 'nowrap'
                                            }}
                                        >
                                            📋 복사
                                        </button>
                                    </div>
                                </div>
                            );
                        })}
                    </div>
                </div>

                {/* 우측 패널: 선택된 그룹의 OpenAPI 명세 탐색기 / JSON 뷰어 */}
                <div
                    style={{
                        flex: 1,
                        minWidth: '420px',
                        minHeight: '420px',
                        backgroundColor: '#ffffff',
                        borderRadius: '12px',
                        border: '1px solid #e2e8f0',
                        display: 'flex',
                        flexDirection: 'column',
                        overflow: 'hidden',
                        position: 'relative',
                        maxHeight: '100%'
                    }}
                >
                    {isSpecLoading && (
                        <CommonLoadingView
                            variant="page"
                            message="OpenAPI 3 명세를 불러오는 중입니다..."
                            subMessage={activeGroupMeta?.path}
                        />
                    )}

                    {/* 우측 상단 컨트롤 바 */}
                    <div
                        style={{
                            padding: '10px 14px',
                            borderBottom: '1px solid #e2e8f0',
                            backgroundColor: '#f8fafc',
                            display: 'flex',
                            flexWrap: 'wrap',
                            justifyContent: 'space-between',
                            alignItems: 'center',
                            gap: '8px',
                            flexShrink: 0
                        }}
                    >
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                            <span style={{ fontSize: '14px', fontWeight: 800, color: '#0f172a' }}>
                                {activeGroupMeta?.label}
                            </span>
                            {specData && (
                                <>
                                    <span style={{ fontSize: '11px', fontWeight: 700, padding: '2px 8px', borderRadius: '999px', backgroundColor: '#e0f2fe', color: '#0369a1' }}>
                                        OpenAPI {specData.openapi}
                                    </span>
                                    <span style={{ fontSize: '11px', fontWeight: 700, padding: '2px 8px', borderRadius: '999px', backgroundColor: '#f1f5f9', color: '#334155' }}>
                                        API {parsedOperations.length}건 · 태그 {availableTags.length}개
                                    </span>
                                </>
                            )}
                        </div>

                        <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap' }}>
                            <button
                                type="button"
                                onClick={() => setViewMode('endpoints')}
                                style={{
                                    padding: '5px 10px',
                                    borderRadius: '6px',
                                    border: viewMode === 'endpoints' ? '1px solid #2563eb' : '1px solid #cbd5e1',
                                    backgroundColor: viewMode === 'endpoints' ? '#2563eb' : '#ffffff',
                                    color: viewMode === 'endpoints' ? '#ffffff' : '#334155',
                                    fontSize: '12px',
                                    fontWeight: 700,
                                    cursor: 'pointer'
                                }}
                            >
                                📋 엔드포인트 탐색
                            </button>
                            <button
                                type="button"
                                onClick={() => setViewMode('raw')}
                                style={{
                                    padding: '5px 10px',
                                    borderRadius: '6px',
                                    border: viewMode === 'raw' ? '1px solid #2563eb' : '1px solid #cbd5e1',
                                    backgroundColor: viewMode === 'raw' ? '#2563eb' : '#ffffff',
                                    color: viewMode === 'raw' ? '#ffffff' : '#334155',
                                    fontSize: '12px',
                                    fontWeight: 700,
                                    cursor: 'pointer'
                                }}
                            >
                                {'{ }'} 원본 JSON
                            </button>
                            <button
                                type="button"
                                onClick={handleDownloadJson}
                                style={{
                                    padding: '5px 10px',
                                    borderRadius: '6px',
                                    border: '1px solid #cbd5e1',
                                    backgroundColor: '#ffffff',
                                    color: '#334155',
                                    fontSize: '12px',
                                    fontWeight: 600,
                                    cursor: 'pointer'
                                }}
                            >
                                ⬇️ JSON 저장
                            </button>
                        </div>
                    </div>

                    {specError ? (
                        <div style={{ padding: '40px 24px', textAlign: 'center', color: '#b91c1c' }}>
                            <div style={{ fontSize: '32px', marginBottom: '8px' }}>⚠️</div>
                            <div style={{ fontWeight: 700, marginBottom: '6px' }}>{specError}</div>
                            <button
                                type="button"
                                onClick={() => loadGroupSpec(selectedGroupName, true)}
                                style={{
                                    marginTop: '8px',
                                    padding: '6px 14px',
                                    borderRadius: '6px',
                                    border: '1px solid #cbd5e1',
                                    backgroundColor: '#ffffff',
                                    cursor: 'pointer',
                                    fontWeight: 600
                                }}
                            >
                                다시 시도
                            </button>
                        </div>
                    ) : viewMode === 'raw' ? (
                        <div style={{ flex: 1, display: 'flex', flexDirection: 'column', minHeight: 0, padding: '10px', gap: '8px' }}>
                            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                                <span style={{ fontSize: '12px', color: '#64748b' }}>
                                    URL: <code>{buildAbsoluteUrl(activeGroupMeta?.path || '')}</code>
                                </span>
                                <button
                                    type="button"
                                    onClick={() => handleCopy(rawJsonString, 'OpenAPI JSON')}
                                    style={{
                                        padding: '4px 10px',
                                        borderRadius: '6px',
                                        border: '1px solid #cbd5e1',
                                        backgroundColor: '#ffffff',
                                        fontSize: '12px',
                                        fontWeight: 600,
                                        cursor: 'pointer'
                                    }}
                                >
                                    📋 JSON 전체 복사
                                </button>
                            </div>
                            <pre
                                style={{
                                    flex: 1,
                                    margin: 0,
                                    padding: '12px',
                                    borderRadius: '8px',
                                    backgroundColor: '#0f172a',
                                    color: '#e2e8f0',
                                    fontSize: '12px',
                                    lineHeight: 1.5,
                                    overflow: 'auto'
                                }}
                            >
                                {rawJsonString}
                            </pre>
                        </div>
                    ) : (
                        <>
                            {/* 검색 및 메서드/태그 필터 바 */}
                            <div
                                style={{
                                    padding: '10px 14px',
                                    borderBottom: '1px solid #f1f5f9',
                                    display: 'flex',
                                    flexWrap: 'wrap',
                                    gap: '8px',
                                    alignItems: 'center',
                                    flexShrink: 0
                                }}
                            >
                                <input
                                    type="text"
                                    placeholder="경로(/api/...), 요약, operationId 또는 태그 검색..."
                                    value={searchText}
                                    onChange={(e) => setSearchText(e.target.value)}
                                    style={{
                                        flex: 1,
                                        minWidth: '220px',
                                        padding: '6px 10px',
                                        borderRadius: '6px',
                                        border: '1px solid #cbd5e1',
                                        fontSize: '13px'
                                    }}
                                />
                                <select
                                    value={tagFilter}
                                    onChange={(e) => setTagFilter(e.target.value)}
                                    style={{
                                        padding: '6px 10px',
                                        borderRadius: '6px',
                                        border: '1px solid #cbd5e1',
                                        fontSize: '12px',
                                        maxWidth: '240px',
                                        backgroundColor: '#ffffff'
                                    }}
                                >
                                    <option value="ALL">전체 태그 ({availableTags.length})</option>
                                    {availableTags.map((t) => (
                                        <option key={t} value={t}>{t}</option>
                                    ))}
                                </select>
                                <div style={{ display: 'flex', gap: '4px', flexWrap: 'wrap' }}>
                                    {['ALL', 'GET', 'POST', 'PUT', 'PATCH', 'DELETE'].map((m) => {
                                        const active = methodFilter === m;
                                        return (
                                            <button
                                                key={m}
                                                type="button"
                                                onClick={() => setMethodFilter(m)}
                                                style={{
                                                    padding: '4px 9px',
                                                    borderRadius: '6px',
                                                    border: active ? '1px solid #1e293b' : '1px solid #e2e8f0',
                                                    backgroundColor: active ? '#1e293b' : '#f8fafc',
                                                    color: active ? '#ffffff' : '#475569',
                                                    fontSize: '11px',
                                                    fontWeight: 700,
                                                    cursor: 'pointer'
                                                }}
                                            >
                                                {m}
                                            </button>
                                        );
                                    })}
                                </div>
                            </div>

                            {/* 엔드포인트 목록 */}
                            <div style={{ flex: 1, overflowY: 'auto', padding: '8px 14px' }}>
                                <div style={{ fontSize: '12px', color: '#64748b', marginBottom: '8px' }}>
                                    표시 중: <strong>{visibleOperations.length}</strong> / {filteredOperations.length}개
                                    {filteredOperations.length !== parsedOperations.length && ` (전체 ${parsedOperations.length}개)`}
                                    {' '}엔드포인트 (행을 클릭하면 파라미터·응답 상세 확인)
                                </div>

                                {filteredOperations.length === 0 ? (
                                    <div style={{ padding: '40px 16px', textAlign: 'center', color: '#94a3b8', fontSize: '13px' }}>
                                        검색 조건에 일치하는 엔드포인트가 없습니다.
                                    </div>
                                ) : (
                                    <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                                        {visibleOperations.map((op) => (
                                            <EndpointRow
                                                key={op.key}
                                                op={op}
                                                isExpanded={expandedKey === op.key}
                                                onToggle={handleToggleExpand}
                                                schemas={schemas}
                                            />
                                        ))}

                                        {shouldPaginate && visibleOperations.length < filteredOperations.length && (
                                            <div style={{ display: 'flex', justifyContent: 'center', gap: '8px', padding: '12px 0' }}>
                                                <button
                                                    type="button"
                                                    onClick={() => setRenderLimit((prev) => prev + ENDPOINT_PAGE_SIZE)}
                                                    style={{
                                                        padding: '7px 16px',
                                                        borderRadius: '8px',
                                                        border: '1px solid #93c5fd',
                                                        backgroundColor: '#eff6ff',
                                                        color: '#1d4ed8',
                                                        fontSize: '12px',
                                                        fontWeight: 700,
                                                        cursor: 'pointer'
                                                    }}
                                                >
                                                    + {Math.min(ENDPOINT_PAGE_SIZE, filteredOperations.length - visibleOperations.length)}건 더 보기 (남은 {filteredOperations.length - visibleOperations.length}건)
                                                </button>
                                                <button
                                                    type="button"
                                                    onClick={() => setRenderLimit(filteredOperations.length)}
                                                    style={{
                                                        padding: '7px 14px',
                                                        borderRadius: '8px',
                                                        border: '1px solid #cbd5e1',
                                                        backgroundColor: '#ffffff',
                                                        color: '#475569',
                                                        fontSize: '12px',
                                                        fontWeight: 600,
                                                        cursor: 'pointer'
                                                    }}
                                                >
                                                    전체 보기
                                                </button>
                                            </div>
                                        )}
                                    </div>
                                )}
                            </div>
                        </>
                    )}
                </div>
            </div>
        </div>
    );
};

export default ApiDocsPage;
