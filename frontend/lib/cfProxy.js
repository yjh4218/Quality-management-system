const DEFAULT_BACKEND_ORIGIN = 'https://yjh332123-qms.hf.space';

function extractSetCookies(headers) {
  if (typeof headers.getSetCookie === 'function') {
    return headers.getSetCookie();
  }
  const single = headers.get('set-cookie');
  if (!single) return [];
  return [single];
}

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
