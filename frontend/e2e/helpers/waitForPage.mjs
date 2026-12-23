// 화면 코드는 지연 로딩이라 고정 시간 대기로는 느린 실행에서 흔들린다. 활성 탭에 화면 요소가 그려질 때까지 기다린다.
// 끝내 그려지지 않으면 여기서 멈추지 않고, 이어지는 점검이 실패로 기록한다.
export async function waitForPage(page) {
    await page
        .waitForFunction(() => document.querySelector('.tab-page-wrapper.tab-active')?.querySelector('h1, h2, h3, table, .ag-root'), null, { timeout: 15000 })
        .catch(() => {});
}
