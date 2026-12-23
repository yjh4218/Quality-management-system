// 빈 DB에 QA 스크립트가 전제하는 제조사와 계정을 API로 만든다. 여러 번 실행해도 같은 결과가 된다.
import { request } from '@playwright/test';
import { BASE_URL, BACKEND_URL, ADMIN_USERNAME, ADMIN_PASSWORD, USER_PASSWORD } from './helpers/env.mjs';

const MANUFACTURERS = [
  { name: '한국콜마', identificationCode: 'MFR-KOLMAR' },
  { name: '코스맥스', identificationCode: 'MFR-COSMAX' },
];

// qc·qa·ko 계정은 아이디가 4자 미만이라 가입 API로 만들 수 없어 서버 시드(APP_INIT_SEED_DUMMY_DATA)를 쓴다.
const USERS = [
  { username: 'device', name: '디바이스담당', company: '더파운더즈', role: 'ROLE_DEVICE' },
  { username: 'cosmax', name: '코스맥스담당', company: '코스맥스', code: 'MFR-COSMAX' },
];

export async function setupData() {
  const api = await request.newContext({ baseURL: BACKEND_URL, extraHTTPHeaders: { Origin: BASE_URL } });
  try {
    const login = await api.post('/api/auth/login', { form: { username: ADMIN_USERNAME, password: ADMIN_PASSWORD } });
    if (!login.ok()) throw new Error(`관리자 로그인 실패: ${login.status()}`);

    const call = async (method, url, data) => {
      const { cookies } = await api.storageState();
      const xsrf = cookies.find((c) => c.name === 'XSRF-TOKEN')?.value;
      const res = await api.fetch(url, { method, data, headers: xsrf ? { 'X-XSRF-TOKEN': decodeURIComponent(xsrf) } : {} });
      if (!res.ok()) throw new Error(`${method} ${url} -> ${res.status()} ${(await res.text()).slice(0, 300)}`);
      return res;
    };

    const existing = await (await call('GET', '/api/manufacturers')).json();
    for (const m of MANUFACTURERS) {
      if (!existing.some((e) => e.identificationCode === m.identificationCode)) {
        await call('POST', '/api/manufacturers', { ...m, category: '화장품', active: true });
      }
    }

    let users = await (await call('GET', '/api/admin/users')).json();
    for (const u of USERS) {
      if (users.some((e) => e.username === u.username)) continue;
      await call('POST', '/api/auth/register', {
        username: u.username,
        password: USER_PASSWORD,
        name: u.name,
        companyName: u.company,
        department: '품질팀',
        phone: '010-0000-0000',
        email: `${u.username}@qa.invalid`,
        companyType: u.code ? 'MANUFACTURER' : 'HEADQUARTERS',
        companyCode: u.code,
      });
      users = await (await call('GET', '/api/admin/users')).json();
      const id = users.find((e) => e.username === u.username).id;
      await call('POST', `/api/admin/users/${id}/approve`);
      if (u.role) await call('PUT', `/api/admin/users/${id}/role`, { role: u.role });
    }
  } finally {
    await api.dispose();
  }
}

if (process.argv[1]?.endsWith('setup-data.mjs')) await setupData();
