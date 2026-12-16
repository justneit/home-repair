import { useMutation, useQueryClient } from '@tanstack/react-query';
import { verificationKeys } from '@/features/worker-verification/api/worker-verification-api';
import { profileKeys } from './worker-profile-api';

export function useProfileMutation<Values>(mutationFn: (values: Values) => Promise<unknown>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: () =>
      Promise.all([
        client.invalidateQueries({ queryKey: profileKeys.mine }),
        client.invalidateQueries({ queryKey: profileKeys.publicAll }),
        client.invalidateQueries({ queryKey: verificationKeys.profile }),
      ]),
  });
}
