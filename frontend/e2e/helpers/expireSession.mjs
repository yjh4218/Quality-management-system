import { BASE_URL, BACKEND_URL } from './env.mjs';

/**
 * 화면은 모르게 서버 세션을 실제로 끊는다.
 * 반환값이 true 이면 서버가 이 브라우저를 더 이상 로그인 상태로 보지 않는다(401).
 */
export async function expireSession(context) {
    const xsrf = (await context.cookies()).find((c) => c.name === 'XSRF-TOKEN')?.value;
    await context.request.post(`${BACKEND_URL}/api/auth/logout`, {
        headers: { Origin: BASE_URL, 'X-XSRF-TOKEN': xsrf ?? '' },
    });
    const me = await context.request.get(`${BACKEND_URL}/api/auth/me`, { headers: { Origin: BASE_URL } });
    return me.status() === 401;
}
