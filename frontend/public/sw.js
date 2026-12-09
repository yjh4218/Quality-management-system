const CACHE_NAME = 'qms-static-v2';

self.addEventListener('install', () => {
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  const url = new URL(req.url);
  // API, 업로드, Swagger/OpenAPI 요청은 실시간 정합성 및 보안 유지를 위해 Network-Only (캐시 간섭 금지)
  if (
    url.pathname.startsWith('/api/') ||
    url.pathname.startsWith('/uploads/') ||
    url.pathname.startsWith('/swagger-ui') ||
    url.pathname.startsWith('/v3/api-docs')
  ) {
    return;
  }

  // SPA 네비게이션 및 index.html은 항상 Network-First (no-store)로 최신 청크 매니페스트 보장
  const isHtmlNav = req.mode === 'navigate' || url.pathname === '/' || url.pathname.endsWith('/index.html');
  if (isHtmlNav) {
    event.respondWith(
      fetch(req, { cache: 'no-store' })
        .then((res) => {
          if (res && res.status === 200 && url.origin === self.location.origin) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
          }
          return res;
        })
        .catch(() => caches.match(req))
    );
    return;
  }

  // 해시된 JS/CSS 에셋은 네트워크 우선 (오래된 청크 캐시 fallback으로 인한 버전 불일치 방지)
  if (url.pathname.startsWith('/assets/')) {
    event.respondWith(fetch(req));
    return;
  }

  // 기타 정적 리소스(아이콘/매니페스트 등)는 네트워크 우선 + 오프라인 시 캐시 fallback
  event.respondWith(
    fetch(req)
      .then((res) => {
        if (res && res.status === 200 && url.origin === self.location.origin) {
          const copy = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, copy)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(req))
  );
});
