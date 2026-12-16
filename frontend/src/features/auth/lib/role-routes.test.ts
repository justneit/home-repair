import { resolvePostLoginRedirect } from '@/features/auth/lib/role-routes';

const customer = { role: 'CUSTOMER' } as const;
const approvedWorker = { role: 'WORKER', workerVerificationStatus: 'APPROVED' } as const;

describe('resolvePostLoginRedirect', () => {
  it('uses the role home page by default', () => {
    expect(resolvePostLoginRedirect(undefined, customer)).toBe('/');
    expect(resolvePostLoginRedirect(undefined, approvedWorker)).toBe('/worker');
    expect(resolvePostLoginRedirect(undefined, { role: 'ADMIN' })).toBe('/admin');
  });

  it.each(['UNVERIFIED', 'PENDING', 'REJECTED', 'REVOKED', undefined] as const)(
    'sends workers with verification status %s to verification',
    (workerVerificationStatus) => {
      const worker = { role: 'WORKER', workerVerificationStatus } as const;
      expect(resolvePostLoginRedirect(undefined, worker)).toBe('/worker/verification');
      expect(resolvePostLoginRedirect('/worker', worker)).toBe('/worker/verification');
    },
  );

  it('preserves accessible destinations including query and hash', () => {
    expect(resolvePostLoginRedirect('/customer/requests?page=2#details', customer)).toBe(
      '/customer/requests?page=2#details',
    );
    for (const path of [
      '/customer/requests/new',
      '/customer/requests/7',
      '/customer/requests/7/edit',
    ]) {
      expect(resolvePostLoginRedirect(path, customer)).toBe(path);
    }
    expect(resolvePostLoginRedirect('/worker/verification?x=1', approvedWorker)).toBe(
      '/worker/verification?x=1',
    );
    expect(resolvePostLoginRedirect('/admin/worker-verifications/42', { role: 'ADMIN' })).toBe(
      '/admin/worker-verifications/42',
    );
  });

  it.each([
    '/admin',
    '/customer',
    '/customer/missing',
    '/customer/requests/../../admin',
    '/customer/%2e%2e/admin',
    '/customer/requests/../profile',
    '/customer/requests/abc',
    '/customer/requests/7/delete',
    '/login',
    '//evil.example/customer/profile',
    'https://evil.example/customer/profile',
    '/\\evil.example/customer/profile',
    42,
  ])('falls back to the homepage for %s', (requested) => {
    expect(resolvePostLoginRedirect(requested, customer)).toBe('/');
  });
});
