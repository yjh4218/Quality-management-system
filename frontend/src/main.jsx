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

// Register AG Grid modules
ModuleRegistry.registerModules([AllCommunityModule]);
provideGlobalGridOptions({
  theme: 'legacy',
});

// MUI 전역 테마 설정 (Tailwind 미사용 — MUI + 순수 CSS/인라인 스타일 기반)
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

ReactDOM.createRoot(document.getElementById('root')).render(
    <React.StrictMode>
        <ThemeProvider theme={theme}>
            <CssBaseline />
            <LocalizationProvider dateAdapter={AdapterDayjs}>
                <GlobalErrorBoundary>
                    <NavigationGuardProvider>
                        <App />
                    </NavigationGuardProvider>
                </GlobalErrorBoundary>
                <ToastContainer position="top-right" autoClose={3000} hideProgressBar={false} />
            </LocalizationProvider>
        </ThemeProvider>
    </React.StrictMode>,
);

if ('serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  });
}
