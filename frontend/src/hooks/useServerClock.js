import { useCallback, useRef } from 'react';

/**
 * Maintains server clock offset (serverNow - clientNow) so all clients
 * render synchronized countdowns regardless of local clock skew or message delay.
 */
export function useServerClock() {
  const offsetMsRef = useRef(0);

  const syncClock = useCallback((serverNow, rttMs = 0) => {
    if (typeof serverNow !== 'number' || Number.isNaN(serverNow)) {
      return;
    }
    const estimatedServerNow = serverNow + Math.round(rttMs / 2);
    offsetMsRef.current = estimatedServerNow - Date.now();
  }, []);

  const getServerNow = useCallback(() => {
    return Date.now() + offsetMsRef.current;
  }, []);

  const getRemainingMs = useCallback((deadlineAt) => {
    if (typeof deadlineAt !== 'number') {
      return 0;
    }
    return Math.max(0, deadlineAt - (Date.now() + offsetMsRef.current));
  }, []);

  return { syncClock, getServerNow, getRemainingMs };
}
