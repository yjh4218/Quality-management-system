/**
 * @fileoverview Cloudflare Pages Functions 백엔드 리버스 프록시 및 First-Party 쿠키 재작성 유틸리티
 * @description 동일 출처(`/api`, `/uploads`, `/swagger-ui`, `/v3`) 요청을 외부 백엔드(`BACKEND_ORIGIN`)로 전달하고,
 * 브라우저 서드파티 쿠키 차단을 방지하기 위해 응답의 `Set-Cookie` 헤더를 First-Party(`SameSite=Lax`, `Secure`, `Path=/`)로 재작성합니다.
 * @api 프록시 대상: /api/*, /uploads/*, /swagger-ui/*, /v3/*
 * @related ../functions/api/[[path]].js, ../functions/uploads/[[path]].js, ../src/api.jsx
 */
const DEFAULT_BACKEND_ORIGIN = 'https://yjh332123-qms.hf.space';

/**
 * Headers 객체에서 모든 `Set-Cookie` 헤더 값을 배열로 추출합니다.
 * Cloudflare Workers 런타임의 `getSetCookie()`를 우선 사용하고, 미지원 시 단일 헤더 조회로 폴백합니다.
 *
 * @param {Headers} headers 백엔드 응답 헤더 객체
 * @returns {string[]} 추출된 `Set-Cookie` 문자열 목록
 */
function extractSetCookies(headers) {
  if (typeof headers.getSetCookie === 'function') {
    return headers.getSetCookie();
  }
  const single = headers.get('set-cookie');
  if (!single) return [];
  return [single];
}

/**
 * 백엔드에서 내려온 `Set-Cookie` 문자열을 Cloudflare Pages 동일 출처(First-Party) 환경에 맞게 재작성합니다.
 * - `Domain=` 속성을 제거하여 현재 프론트엔드 도메인 귀속 쿠키로 발급
 * - `SameSite=None`을 `SameSite=Lax`로 변환 (미지정 시 `SameSite=Lax` 기본 부여)
 * - `Path=/`, `Secure` 보장 및 `XSRF-TOKEN`을 제외한 일반 세션 쿠키에 `HttpOnly` 보장
 *
 * @param {string} rawCookie 원본 `Set-Cookie` 헤더 문자열
 * @returns {string} First-Party 정책에 맞게 재작성된 `Set-Cookie` 문자열
 */
export function rewriteSetCookieForFirstParty(rawCookie) {
  if (!rawCookie || typeof rawCookie !== 'string') return rawCookie;

  const parts = rawCookie.split(';').map((p) => p.trim()).filter(Boolean);
  if (parts.length === 0) return rawCookie;

  const [nameValue, ...attrs] = parts;
  const cookieName = nameValue.split('=')[0]?.trim().toUpperCase() || '';
  const isXsrfCookie = cookieName.includes('XSRF-TOKEN');

  const filteredAttrs = [];
  let hasSameSite = false;
  let hasSecure = false;
  let hasHttpOnly = false;
  let hasPath = false;

  for (const attr of attrs) {
    const lower = attr.toLowerCase();
    if (lower.startsWith('domain=')) {
      continue; // Strip backend Domain so cookie is issued as first-party
    }
    if (lower.startsWith('samesite=')) {
      hasSameSite = true;
      filteredAttrs.push(lower === 'samesite=none' ? 'SameSite=Lax' : attr);
      continue;
    }
    if (lower === 'secure') {
      hasSecure = true;
      filteredAttrs.push('Secure');
      continue;
    }
    if (lower === 'httponly') {
      hasHttpOnly = true;
      filteredAttrs.push('HttpOnly');
      continue;
    }
    if (lower.startsWith('path=')) {
      hasPath = true;
      filteredAttrs.push('Path=/');
      continue;
    }
    filteredAttrs.push(attr);
  }

  if (!hasPath) filteredAttrs.push('Path=/');
  if (!hasSecure) filteredAttrs.push('Secure');
  if (!hasHttpOnly && !isXsrfCookie) filteredAttrs.push('HttpOnly');
  if (!hasSameSite) filteredAttrs.push('SameSite=Lax');

  return [nameValue, ...filteredAttrs].join('; ');
}

/**
 * 수신된 Cloudflare Pages 요청을 백엔드 서버로 중계하고, 응답의 `Set-Cookie` 헤더를 First-Party로 재작성해 반환합니다.
 * Cloudflare 전용 헤더(`cf-connecting-ip`, `cf-ray` 등)는 제거하고 `X-Forwarded-Host`, `X-Forwarded-Proto`, `X-Forwarded-For`를 보강합니다.
 *
 * @param {Object} context Cloudflare Pages Functions 컨텍스트 (`request`, `env`)
 * @returns {Promise<Response>} 백엔드 응답 본문/상태 코드와 재작성된 헤더를 포함한 Response 객체
 */
export async function proxyToBackend(context) {
  const { request, env } = context;
  const backendOrigin = (env?.BACKEND_ORIGIN || DEFAULT_BACKEND_ORIGIN).replace(/\/+$/, '');
  const incomingUrl = new URL(request.url);
  const targetUrl = `${backendOrigin}${incomingUrl.pathname}${incomingUrl.search}`;

  const forwardHeaders = new Headers(request.headers);
  forwardHeaders.delete('host');
  forwardHeaders.delete('cf-connecting-ip');
  forwardHeaders.delete('cf-ipcountry');
  forwardHeaders.delete('cf-ray');
  forwardHeaders.delete('cf-visitor');

  forwardHeaders.set('X-Forwarded-Host', incomingUrl.host);
  forwardHeaders.set('X-Forwarded-Proto', 'https');
  if (!forwardHeaders.has('Origin')) {
    forwardHeaders.set('Origin', incomingUrl.origin);
  }
  const clientIp = request.headers.get('CF-Connecting-IP');
  if (clientIp && !forwardHeaders.has('X-Forwarded-For')) {
    forwardHeaders.set('X-Forwarded-For', clientIp);
  }

  const method = request.method.toUpperCase();
  const hasBody = method !== 'GET' && method !== 'HEAD';

  const init = {
    method,
    headers: forwardHeaders,
    redirect: 'manual',
  };
  if (hasBody && request.body) {
    init.body = request.body;
    init.duplex = 'half';
  }

  const backendRes = await fetch(targetUrl, init);
  const responseHeaders = new Headers(backendRes.headers);

  const cookies = extractSetCookies(backendRes.headers);
  if (cookies.length > 0) {
    responseHeaders.delete('set-cookie');
    for (const cookie of cookies) {
      responseHeaders.append('Set-Cookie', rewriteSetCookieForFirstParty(cookie));
    }
  }

  return new Response(backendRes.body, {
    status: backendRes.status,
    statusText: backendRes.statusText,
    headers: responseHeaders,
  });
}
