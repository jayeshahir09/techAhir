const API_BASE = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export function getWsUrl() {
  if (import.meta.env.VITE_WS_URL) {
    return import.meta.env.VITE_WS_URL;
  }
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${protocol}//${window.location.hostname}:8080/ws`;
}

async function request(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers || {})
    },
    ...options
  });

  const text = await response.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = { message: text };
    }
  }

  if (!response.ok) {
    const error = new Error(data?.message || `Request failed (${response.status})`);
    error.code = data?.code || 'HTTP_ERROR';
    error.status = response.status;
    throw error;
  }

  return data;
}

export const quizApi = {
  createGame(payload) {
    return request('/api/games', {
      method: 'POST',
      body: JSON.stringify(payload)
    });
  },

  startGame(gameId, hostSecret) {
    return request(`/api/games/${encodeURIComponent(gameId)}/start`, {
      method: 'POST',
      headers: hostSecret ? { 'X-Host-Secret': hostSecret } : {}
    });
  },

  closeQuestion(gameId, hostSecret) {
    return request(`/api/games/${encodeURIComponent(gameId)}/close`, {
      method: 'POST',
      headers: hostSecret ? { 'X-Host-Secret': hostSecret } : {}
    });
  },

  nextQuestion(gameId, hostSecret) {
    return request(`/api/games/${encodeURIComponent(gameId)}/next`, {
      method: 'POST',
      headers: hostSecret ? { 'X-Host-Secret': hostSecret } : {}
    });
  },

  endGame(gameId, hostSecret) {
    return request(`/api/games/${encodeURIComponent(gameId)}/end`, {
      method: 'POST',
      headers: hostSecret ? { 'X-Host-Secret': hostSecret } : {}
    });
  },

  getGameState(gameId, playerId) {
    const query = playerId ? `?playerId=${encodeURIComponent(playerId)}` : '';
    return request(`/api/games/${encodeURIComponent(gameId)}/state${query}`);
  },

  joinGame(joinCode, nickname) {
    return request('/api/games/join', {
      method: 'POST',
      body: JSON.stringify({ joinCode, nickname })
    });
  },

  reconnect(gameId, reconnectToken) {
    return request('/api/games/reconnect', {
      method: 'POST',
      body: JSON.stringify({ gameId, reconnectToken })
    });
  },

  getHistory() {
    return request('/api/games/history');
  }
};
