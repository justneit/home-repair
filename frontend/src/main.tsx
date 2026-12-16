import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from '@/app/App';
import { installAuthInterceptors } from '@/features/auth/api/auth-interceptors';
import { apiClient } from '@/services/api-client';
import '@/styles/index.css';

installAuthInterceptors(apiClient);

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
