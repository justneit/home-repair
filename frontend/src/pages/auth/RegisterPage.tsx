import { useSearchParams } from 'react-router';
import { AuthLayout } from '@/features/auth/components/AuthLayout';
import { RegisterForm } from '@/features/auth/components/RegisterForm';

export function RegisterPage() {
  const [searchParams] = useSearchParams();
  const role = searchParams.get('role');
  const initialRole = role === 'worker' ? 'WORKER' : role === 'customer' ? 'CUSTOMER' : undefined;

  return (
    <AuthLayout>
      <RegisterForm initialRole={initialRole} />
    </AuthLayout>
  );
}
