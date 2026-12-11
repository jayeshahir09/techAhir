import { useCallback, useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { getWsUrl } from '../api/client';

/**
 * Manages a STOMP-over-WebSocket connection with exponential backoff + jitter
 * and reports connection status ('connected' | 'reconnecting' | 'offline' | 'disconnected').
 */
export function useStomp({ enabled, connectHeaders, subscriptions, onReconnect }) {
  const [status, setStatus] = useState('disconnected');
  const clientRef = useRef(null);
  const subscriptionsRef = useRef(subscriptions);
  const onReconnectRef = useRef(onReconnect);
  const activeSubsRef = useRef([]);
  const attemptRef = useRef(0);
  const hasConnectedOnceRef = useRef(false);

  subscriptionsRef.current = subscriptions;
  onReconnectRef.current = onReconnect;

  const headersKey = JSON.stringify(connectHeaders || {});

  useEffect(() => {
    if (!enabled) {
      setStatus('disconnected');
      return undefined;
    }

    let disposed = false;
    setStatus(navigator.onLine ? 'reconnecting' : 'offline');
    const parsedHeaders = JSON.parse(headersKey);

    const client = new Client({
      brokerURL: getWsUrl(),
      connectHeaders: parsedHeaders,
      reconnectDelay: 750,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      debug: () => {}
    });

    const clearTopicSubs = () => {
      activeSubsRef.current.forEach((sub) => {
        try {
          sub.unsubscribe();
        } catch {
          // ignore unsubscribe errors on closed sockets
        }
      });
      activeSubsRef.current = [];
    };

    client.onConnect = () => {
      if (disposed) return;
      const wasReconnect = hasConnectedOnceRef.current;
      hasConnectedOnceRef.current = true;
      attemptRef.current = 0;
      client.reconnectDelay = 750;
      setStatus('connected');

      clearTopicSubs();
      const entries = Object.entries(subscriptionsRef.current || {});
      entries.forEach(([destination, handler]) => {
        if (!handler) return;
        const sub = client.subscribe(destination, (frame) => {
          try {
            const payload = JSON.parse(frame.body);
            handler(payload);
          } catch {
            // ignore malformed payloads
          }
        });
        activeSubsRef.current.push(sub);
      });

      if (wasReconnect && onReconnectRef.current) {
        onReconnectRef.current();
      }
    };

    client.onWebSocketClose = () => {
      if (disposed) return;
      if (!navigator.onLine) {
        setStatus('offline');
        return;
      }
      attemptRef.current += 1;
      const base = Math.min(8000, 500 * Math.pow(2, Math.min(attemptRef.current, 4)));
      const jitter = Math.floor(Math.random() * 400);
      client.reconnectDelay = base + jitter;
      setStatus('reconnecting');
    };

    client.onStompError = () => {
      if (!disposed) {
        setStatus(navigator.onLine ? 'reconnecting' : 'offline');
      }
    };

    const handleOffline = async () => {
      if (disposed) return;
      setStatus('offline');
      try {
        await client.deactivate({ force: true });
      } catch {
        // ignore errors closing offline socket
      }
    };

    const handleOnline = () => {
      if (disposed) return;
      setStatus('reconnecting');
      attemptRef.current = 0;
      client.reconnectDelay = 500;
      if (!client.active) {
        client.activate();
      }
    };

    window.addEventListener('offline', handleOffline);
    window.addEventListener('online', handleOnline);

    if (navigator.onLine) {
      client.activate();
    }
    clientRef.current = client;

    return () => {
      disposed = true;
      window.removeEventListener('offline', handleOffline);
      window.removeEventListener('online', handleOnline);
      clearTopicSubs();
      clientRef.current = null;
      client.deactivate();
      setStatus('disconnected');
    };
  }, [enabled, headersKey]);

  const publish = useCallback((destination, body) => {
    const client = clientRef.current;
    if (!client || !client.connected) {
      return false;
    }
    client.publish({
      destination,
      body: JSON.stringify(body)
    });
    return true;
  }, []);

  return { status, publish };
}
