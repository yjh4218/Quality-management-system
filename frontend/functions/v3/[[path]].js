/**
 * @fileoverview Cloudflare Pages Functions `/v3/*` 캐치올 프록시 엔트리포인트
 * @description OpenAPI v3 명세(`/v3/api-docs` 등) 요청을 백엔드 서버로 중계합니다.
 * @api GET /v3/* -> `${env.BACKEND_ORIGIN || DEFAULT_BACKEND_ORIGIN}/v3/*`
 * @related ../../lib/cfProxy.js, ../swagger-ui/[[path]].js
 */
import { proxyToBackend } from '../../lib/cfProxy.js';

/**
 * `/v3/*` 경로로 들어오는 모든 HTTP 요청을 백엔드 프록시로 전달합니다.
 *
 * @param {Object} context Cloudflare Pages Functions 요청 컨텍스트 (`request`, `env` 포함)
 * @returns {Promise<Response>} 백엔드 OpenAPI v3 JSON 응답 객체
 */
export async function onRequest(context) {
  return proxyToBackend(context);
}
