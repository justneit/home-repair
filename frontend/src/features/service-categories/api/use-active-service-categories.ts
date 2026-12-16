import { useQuery } from '@tanstack/react-query';
import {
  serviceCategoriesApi,
  serviceCategoryKeys,
} from '@/features/service-categories/api/service-categories-api';

export function useActiveServiceCategories() {
  return useQuery({
    queryKey: serviceCategoryKeys.active,
    queryFn: serviceCategoriesApi.listActive,
    staleTime: 60_000,
  });
}
