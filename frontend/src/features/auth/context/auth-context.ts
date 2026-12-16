import { createContext } from 'react';
import type { AuthStatus } from '@/features/auth/session/auth-store';
import type { AuthResponse, AuthUser, LoginPayload } from '@/features/auth/types/auth';

export interface AuthContextValue {
  status: AuthStatus;
  user: AuthUser | null;
  passwordChangedEmail?: string;
  login: (payload: LoginPayload) => Promise<AuthUser>;
  /** Adopts a session obtained another way (e.g. Google sign-in). */
  startSession: (response: AuthResponse) => void;
  endSession: (passwordChangedEmail?: string) => void;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);
