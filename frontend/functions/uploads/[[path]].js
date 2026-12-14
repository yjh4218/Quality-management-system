/**
 * @fileoverview Cloudflare Pages Functions `/uploads/*` 캐치올 프록시 엔트리포인트
 * @description 업로드된 이미지·첨부파일 등 정적 파일 요청을 동일 출처(`/uploads/...`)로 유지하며 백엔드 서버로 중계합니다.
 * @api GET /uploads/* -> `${env.BACKEND_ORIGIN || DEFAULT_BACKEND_ORIGIN}/uploads/*`
 * @related ../../lib/cfProxy.js, ../../src/api.jsx
 */
import { proxyToBackend } from '../../lib/cfProxy.js';

/**
 * `/uploads/*` 경로로 들어오는 모든 HTTP 요청을 백엔드 프록시로 전달합니다.
 *
 * @param {Object} context Cloudflare Pages Functions 요청 컨텍스트 (`request`, `env` 포함)
 * @returns {Promise<Response>} 백엔드 파일 스트림 응답 객체
 */
export async function onRequest(context) {
  return proxyToBackend(context);
}
