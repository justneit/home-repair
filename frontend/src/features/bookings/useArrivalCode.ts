import { useEffect, useState } from 'react';

export function useArrivalCode(expiresAt?: string | null) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (!expiresAt) return;
    const timer = window.setTimeout(
      () => setNow(Date.now()),
      Math.max(0, Date.parse(expiresAt) - Date.now() + 100),
    );
    return () => window.clearTimeout(timer);
  }, [expiresAt]);
  return !!expiresAt && Date.parse(expiresAt) > now;
}
