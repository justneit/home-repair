export type Role = 'CUSTOMER' | 'WORKER' | 'ADMIN';

/** Roles that can be chosen on the public registration form. */
export type RegistrableRole = Exclude<Role, 'ADMIN'>;

export type AccountStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED';

/** Worker verification status; independent of the account status. */
export type VerificationStatus = 'UNVERIFIED' | 'PENDING' | 'APPROVED' | 'REJECTED' | 'REVOKED';

export interface AuthUser {
  id: number;
  fullName: string;
  avatarUrl?: string | null;
  createdAt?: string;
  googleOnly?: boolean;
  email: string;
  phoneNumber: string;
  role: Role;
  status: AccountStatus;
  /** Only for workers. Read from the database by the backend; may be outdated until refreshed. */
  workerVerificationStatus?: VerificationStatus;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  user: AuthUser;
}

export interface LoginPayload {
  email: string;
  password: string;
}

/** Plain registration is for customers only; workers use the verification wizard. */
export interface RegisterPayload {
  fullName: string;
  email: string;
  phoneNumber: string;
  password: string;
  role: Extract<RegistrableRole, 'CUSTOMER'>;
  /** From verifying the email code; required by the backend. */
  emailVerificationToken: string;
}

export interface SendEmailCodePayload {
  email: string;
  /** Optional: lets the backend report a taken phone number before the code is sent. */
  phoneNumber?: string;
}

export interface EmailCodeSent {
  email: string;
  expiresInSeconds: number;
  resendAfterSeconds: number;
}

export interface EmailVerified {
  verificationToken: string;
  expiresInSeconds: number;
}

export type GoogleLoginResponse =
  | { result: 'SIGNED_IN'; auth: AuthResponse }
  | { result: 'REGISTRATION_REQUIRED'; email: string; fullName?: string };

export interface GoogleRegisterPayload {
  idToken: string;
  fullName: string;
  phoneNumber: string;
}

/** Error body returned by the backend for every failed request. */
export interface ApiErrorResponse {
  status: number;
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
}
