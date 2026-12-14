/**
 * @fileoverview Cloudflare Pages Functions `/api/*` 캐치올 프록시 엔트리포인트
 * @description 클라이언트에서 동일 출처(`/api/...`)로 요청한 REST API 호출을 백엔드 서버로 중계합니다.
 * @api ALL /api/* -> `${env.BACKEND_ORIGIN || DEFAULT_BACKEND_ORIGIN}/api/*`
 * @related ../../lib/cfProxy.js, ../../src/api.jsx
 */
import { proxyToBackend } from '../../lib/cfProxy.js';

/**
 * `/api/*` 경로로 들어오는 모든 HTTP 요청을 백엔드 프록시로 전달합니다.
 *
 * @param {Object} context Cloudflare Pages Functions 요청 컨텍스트 (`request`, `env` 포함)
 * @returns {Promise<Response>} 백엔드 응답 및 First-Party 재작성 쿠키를 포함한 Response 객체
 */
export async function onRequest(context) {
  return proxyToBackend(context);
}
