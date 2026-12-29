import 'axios';

/** core 의 요청·응답 처리에서 읽는 추가 설정 */
declare module 'axios' {
    interface AxiosRequestConfig {
        skipToast?: boolean;
        skipCache?: boolean;
        skipLoading?: boolean;
        skipBugReport?: boolean;
        silentAuthCheck?: boolean;
    }
}
