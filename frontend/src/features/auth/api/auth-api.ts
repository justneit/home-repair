import { apiClient } from '@/services/api-client';
import type {
  AuthResponse,
  AuthUser,
  EmailCodeSent,
  EmailVerified,
  GoogleLoginResponse,
  GoogleRegisterPayload,
  LoginPayload,
  RegisterPayload,
  SendEmailCodePayload,
} from '@/features/auth/types/auth';

const AUTH_PATH = '/v1/auth';

/**
 * Cookie-based auth calls send credentials (the HttpOnly refresh cookie) and never trigger the
 * automatic token refresh themselves.
 */
const cookieRequest = { withCredentials: true, skipAuthRefresh: true } as const;

export const authApi = {
  register: (payload: RegisterPayload) =>
    apiClient
      .post<AuthUser>(`${AUTH_PATH}/register`, payload, { skipAuthRefresh: true })
      .then((response) => response.data),

  sendEmailCode: (payload: SendEmailCodePayload) =>
    apiClient
      .post<EmailCodeSent>(`${AUTH_PATH}/email-verification/send`, payload, {
        skipAuthRefresh: true,
      })
      .then((response) => response.data),

  verifyEmailCode: (payload: { email: string; code: string }) =>
    apiClient
      .post<EmailVerified>(`${AUTH_PATH}/email-verification/verify`, payload, {
        skipAuthRefresh: true,
      })
      .then((response) => response.data),

  /** Signs in with a Google ID token; sets the refresh cookie when the account exists. */
  googleLogin: (idToken: string) =>
    apiClient
      .post<GoogleLoginResponse>(`${AUTH_PATH}/google`, { idToken }, cookieRequest)
      .then((response) => response.data),

  googleRegister: (payload: GoogleRegisterPayload) =>
    apiClient
      .post<AuthResponse>(`${AUTH_PATH}/google/register`, payload, cookieRequest)
      .then((response) => response.data),

  login: (payload: LoginPayload) =>
    apiClient
      .post<AuthResponse>(`${AUTH_PATH}/login`, payload, cookieRequest)
      .then((response) => response.data),

  refresh: () =>
    apiClient
      .post<AuthResponse>(`${AUTH_PATH}/refresh`, undefined, cookieRequest)
      .then((response) => response.data),

  logout: () =>
    apiClient.post<void>(`${AUTH_PATH}/logout`, undefined, cookieRequest).then(() => undefined),

  me: () => apiClient.get<AuthUser>(`${AUTH_PATH}/me`).then((response) => response.data),
};
