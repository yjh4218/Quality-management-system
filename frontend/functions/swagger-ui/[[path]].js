/**
 * @fileoverview Cloudflare Pages Functions `/swagger-ui/*` 캐치올 프록시 엔트리포인트
 * @description Swagger UI 정적 리소스 및 문서 페이지 요청을 백엔드 서버로 중계합니다.
 * @api ALL /swagger-ui/* -> `${env.BACKEND_ORIGIN || DEFAULT_BACKEND_ORIGIN}/swagger-ui/*`
 * @related ../../lib/cfProxy.js, ../v3/[[path]].js
 */
import { proxyToBackend } from '../../lib/cfProxy.js';

/**
 * `/swagger-ui/*` 경로로 들어오는 모든 HTTP 요청을 백엔드 프록시로 전달합니다.
 *
 * @param {Object} context Cloudflare Pages Functions 요청 컨텍스트 (`request`, `env` 포함)
 * @returns {Promise<Response>} 백엔드 Swagger UI 응답 객체
 */
export async function onRequest(context) {
  return proxyToBackend(context);
}
