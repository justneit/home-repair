import { vi } from 'vitest';

/** Factory for `vi.mock('@/features/auth/api/auth-api', mockAuthApiModule)`. */
export function mockAuthApiModule() {
  return {
    authApi: {
      register: vi.fn(),
      login: vi.fn(),
      refresh: vi.fn(),
      logout: vi.fn(),
      me: vi.fn(),
      sendEmailCode: vi.fn(),
      verifyEmailCode: vi.fn(),
      googleLogin: vi.fn(),
      googleRegister: vi.fn(),
    },
  };
}
