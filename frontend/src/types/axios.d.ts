import 'axios';

/** core 의 요청·응답 처리에서 읽는 추가 설정 */
declare global {
    interface Navigator {
        msSaveOrOpenBlob?: (blob: Blob, fileName?: string) => boolean;
    }
}

declare module 'axios' {
    interface AxiosInstance {
        downloadBlob?: (response: any, defaultFileName: string, customMimeType?: string | null) => Promise<unknown>;
        getBaseURL?: () => string;
    }

    interface AxiosRequestConfig {
        skipToast?: boolean;
        skipCache?: boolean;
        skipLoading?: boolean;
        skipBugReport?: boolean;
        silentAuthCheck?: boolean;
        skipDedup?: boolean;
        silent?: boolean;
        showGlobalLoading?: boolean;
        _triggeredGlobalLoading?: boolean;
        _triggeredGlobalProgress?: boolean;
        metadata?: { startTime?: number; [key: string]: unknown };
    }
}
