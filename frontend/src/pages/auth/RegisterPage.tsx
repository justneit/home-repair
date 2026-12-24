import { Navigate, useLocation, useSearchParams } from 'react-router';
import { AuthLayout } from '@/features/auth/components/AuthLayout';
import { RegisterForm } from '@/features/auth/components/RegisterForm';

export function RegisterPage() {
  const [searchParams] = useSearchParams();
  const { state } = useLocation();
  if (searchParams.get('role') === 'worker') {
    return <Navigate replace to="/become-worker" state={state} />;
  }

  return (
    <AuthLayout>
      <RegisterForm />
    </AuthLayout>
  );
}
