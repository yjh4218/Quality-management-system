// E2E 공통 설정. 비밀번호는 소스에 두지 않고 환경변수로만 받는다 (e2e/run-e2e.mjs가 실행마다 무작위 생성).
export const BASE_URL = process.env.QA_BASE_URL || 'http://localhost:4173';
export const BACKEND_URL = process.env.QA_BACKEND_URL || 'http://localhost:8080';
export const ADMIN_USERNAME = process.env.QA_LOCAL_USERNAME || 'admin';

function required(name) {
  const value = process.env[name];
  if (!value) throw new Error(`환경변수 ${name}가 필요합니다. e2e/run-e2e.mjs로 실행하거나 직접 지정하세요.`);
  return value;
}

export const ADMIN_PASSWORD = required('QA_LOCAL_PASSWORD');
export const USER_PASSWORD = required('QA_USER_PASSWORD');
