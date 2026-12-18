import { useQueryClient } from '@tanstack/react-query';
import { financeKeys } from '@/features/finance/api';

/** Refreshes every finance query after an admin action. */
export function useAdminRefresh() {
  const client = useQueryClient();
  return () => client.invalidateQueries({ queryKey: financeKeys.all });
}
