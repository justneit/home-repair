import { useQuery } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { customerApi, type Address } from '@/features/customer/api/customer-api';

/** The signed-in customer's saved addresses (same cache as the address book page). */
export function useCustomerAddresses() {
  const { user } = useAuth();
  return useQuery({
    queryKey: ['customer', 'addresses', user?.id] as const,
    queryFn: customerApi.listAddresses,
  });
}

export function formatAddress(
  address: Pick<Address, 'streetAddress' | 'wardName' | 'provinceName'>,
) {
  return `${address.streetAddress}, ${address.wardName}, ${address.provinceName}`;
}
