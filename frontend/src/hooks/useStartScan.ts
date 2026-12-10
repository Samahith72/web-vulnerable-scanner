import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { ApiError, api } from '../api/client';
import { queryKeys } from '../api/queries';
import type { ScanProfile } from '../api/types';
import { useToast } from '../components/Toast';
import { formatSeconds } from '../lib/format';

/**
 * Starts a scan and opens its live progress page. Rate limits and a busy scanner are shown as
 * toasts with the server's retry hint.
 */
export function useStartScan() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const toast = useToast();

  return useMutation({
    mutationFn: ({ targetName, profile }: { targetName: string; profile?: ScanProfile }) =>
      api.startScan(targetName, profile),
    onSuccess: async (accepted) => {
      await queryClient.invalidateQueries({ queryKey: queryKeys.allScans });
      await navigate(`/scans/${accepted.id}`);
    },
    onError: (error) => {
      if (error instanceof ApiError && error.isRateLimited) {
        toast.show({
          kind: 'warning',
          title: 'Rate limit reached',
          message:
            error.retryAfterSeconds !== null
              ? `You can start another scan in ${formatSeconds(error.retryAfterSeconds)}.`
              : 'Please wait before starting another scan.',
        });
      } else if (error instanceof ApiError && error.isBusy) {
        toast.show({
          kind: 'warning',
          title: 'Scanner busy',
          message:
            error.retryAfterSeconds !== null
              ? `Other scans are running. Try again in ${formatSeconds(error.retryAfterSeconds)}.`
              : 'Other scans are running. Try again shortly.',
        });
      } else {
        toast.show({ kind: 'error', title: 'Could not start the scan', message: error.message });
      }
    },
  });
}
