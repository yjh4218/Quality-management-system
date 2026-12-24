/**
 * @fileoverview 프론트엔드 애플리케이션 엔트리포인트 (`main.jsx`)
 * @description 전역 에러 리스너 초기화, AG Grid 모듈 등록, MUI 테마(`Pretendard`/`Noto Sans KR`) 및
 * `LocalizationProvider`·`GlobalErrorBoundary`·`NavigationGuardProvider` 래핑, PWA Service Worker(`/sw.js`) 등록을 수행합니다.
 * @related ./App.jsx, ./context/NavigationGuardContext.jsx, ./components/common/GlobalErrorBoundary.jsx
 */
import './utils/globalErrorListener';
import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App.jsx';
import './index.css';
import { GlobalErrorBoundary } from './components/common/GlobalErrorBoundary.jsx';
import { NavigationGuardProvider } from './context/NavigationGuardContext.jsx';
import RecipientWarningDialog from './components/common/RecipientWarningDialog.jsx';
import { ModuleRegistry, AllCommunityModule, provideGlobalGridOptions } from 'ag-grid-community';
import 'ag-grid-community/styles/ag-grid.css';
import 'ag-grid-community/styles/ag-theme-alpine.css';

// MUI Core
import { ThemeProvider, createTheme, CssBaseline } from '@mui/material';
// MUI DatePickers
import { LocalizationProvider } from '@mui/x-date-pickers';
import { AdapterDayjs } from '@mui/x-date-pickers/AdapterDayjs';
// React-Toastify
import { ToastContainer } from 'react-toastify';
import 'react-toastify/dist/ReactToastify.css';

// AG-Grid 커뮤니티 전체 모듈 및 레거시 테마 옵션 전역 등록
ModuleRegistry.registerModules([AllCommunityModule]);
provideGlobalGridOptions({
  theme: 'legacy',
});

// MUI 전역 테마 설정 (Tailwind 미사용 — index.css / MUI sx / 인라인 style 전용)
const theme = createTheme({
  palette: {
    primary: {
      main: '#2c3e50',
    },
    secondary: {
      main: '#1890ff',
    },
    background: {
      default: '#f4f7f6',
    }
  },
  typography: {
    fontFamily: '"Pretendard", "Noto Sans KR", "Inter", sans-serif',
  }
});

// 루트 DOM에 MUI 테마·날짜 로캘·전역 에러 바운더리·이탈 방지 가드·토스트 컨테이너 마운트
ReactDOM.createRoot(document.getElementById('root')).render(
    <React.StrictMode>
        <ThemeProvider theme={theme}>
            <CssBaseline />
            <LocalizationProvider dateAdapter={AdapterDayjs}>
                <GlobalErrorBoundary>
                    <NavigationGuardProvider>
                        <App />
                        <RecipientWarningDialog />
                    </NavigationGuardProvider>
                </GlobalErrorBoundary>
                <ToastContainer position="bottom-center" autoClose={3000} hideProgressBar={false} />
            </LocalizationProvider>
        </ThemeProvider>
    </React.StrictMode>,
);

// PWA 오프라인/캐시 지원을 위한 Service Worker 등록 (미지원·실패 시 조용히 무시)
if ('serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  });
}
