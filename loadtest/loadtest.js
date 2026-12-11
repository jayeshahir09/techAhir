import { Client } from '@stomp/stompjs';
import WebSocket from 'ws';

globalThis.WebSocket = WebSocket;

const BASE_URL = (process.env.BASE_URL || process.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '');
const WS_URL = process.env.WS_URL || process.env.VITE_WS_URL || 'ws://localhost:8080/ws';
const BOT_COUNT = parseInt(process.env.BOT_COUNT || process.argv[2] || '2000', 10);
const QUESTION_SECONDS = parseInt(process.env.QUESTION_SECONDS || '10', 10);
const QUESTION_COUNT = parseInt(process.env.QUESTION_COUNT || '2', 10);
const BATCH_SIZE = 80;

const metrics = {
  connected: 0,
  connectFailed: 0,
  reconnectAttempts: 0,
  reconnectSucceeded: 0,
  answersSent: 0,
  accepted: 0,
  duplicatesBlocked: 0,
  lateBlocked: 0,
  rateLimited: 0,
  otherRejected: 0,
  latenciesMs: []
};

async function api(path, method = 'GET', body = null, headers = {}) {
  const res = await fetch(`${BASE_URL}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json', ...headers },
    body: body ? JSON.stringify(body) : undefined
  });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new Error(`${method} ${path} -> ${res.status}: ${data?.message || text}`);
  }
  return data;
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.floor((p / 100) * sorted.length));
  return sorted[idx];
}

function createBot(index, gameId, joinCode) {
  return {
    index,
    nickname: `Bot_${index}_${Math.random().toString(36).slice(2, 6)}`,
    gameId,
    joinCode,
    playerId: null,
    reconnectToken: null,
    client: null,
    pendingSentAtByKey: new Map(),
    droppedThisRound: false
  };
}

function connectStompBot(bot, onQuestionOpen, onQuestionClosed, isReconnect = false) {
  return new Promise((resolve) => {
    let settled = false;
    const client = new Client({
      brokerURL: WS_URL,
      connectHeaders: {
        playerId: bot.playerId,
        reconnectToken: bot.reconnectToken
      },
      reconnectDelay: 0,
      heartbeatIncoming: 0,
      heartbeatOutgoing: 0,
      debug: () => {}
    });

    client.onConnect = () => {
      if (!settled) {
        settled = true;
        if (!isReconnect) {
          metrics.connected += 1;
        }
        resolve(true);
      }

      client.subscribe(`/topic/game/${bot.gameId}/question`, (frame) => {
        const q = JSON.parse(frame.body);
        onQuestionOpen(bot, q);
      });

      client.subscribe(`/topic/game/${bot.gameId}/closed`, (frame) => {
        const closed = JSON.parse(frame.body);
        onQuestionClosed(bot, closed);
      });

      client.subscribe('/user/queue/me', (frame) => {
        const evt = JSON.parse(frame.body);
        if (evt.type === 'ANSWER_ACK') {
          const queue = bot.pendingSentAtByKey.get(evt.questionId);
          if (queue && queue.length > 0) {
            const sentAt = queue.shift();
            metrics.latenciesMs.push(Date.now() - sentAt);
          }
          if (evt.status === 'ACCEPTED') metrics.accepted += 1;
          else if (evt.status === 'ALREADY_ANSWERED') metrics.duplicatesBlocked += 1;
          else if (evt.status === 'TIME_UP') metrics.lateBlocked += 1;
          else if (evt.status === 'RATE_LIMITED') metrics.rateLimited += 1;
          else metrics.otherRejected += 1;
        }
      });
    };

    client.onStompError = () => {
      if (!settled) {
        settled = true;
        metrics.connectFailed += 1;
        resolve(false);
      }
    };

    client.onWebSocketError = () => {
      if (!settled) {
        settled = true;
        metrics.connectFailed += 1;
        resolve(false);
      }
    };

    bot.client = client;
    client.activate();

    setTimeout(() => {
      if (!settled) {
        settled = true;
        metrics.connectFailed += 1;
        resolve(false);
      }
    }, 15000);
  });
}

async function main() {
  console.log(`Starting Live Quiz Load Test: ${BOT_COUNT} bots -> ${BASE_URL}`);

  const questions = Array.from({ length: QUESTION_COUNT }, (_, i) => ({
    text: `Load Test Question #${i + 1}`,
    options: ['Alpha', 'Beta', 'Gamma', 'Delta'],
    correctIndex: i % 4,
    timeLimitSeconds: QUESTION_SECONDS
  }));

  const game = await api('/api/games', 'POST', {
    title: `Load Test (${BOT_COUNT} Bots)`,
    questions
  });
  console.log(`Created game ${game.gameId} (code: ${game.joinCode})`);

  const bots = Array.from({ length: BOT_COUNT }, (_, i) => createBot(i + 1, game.gameId, game.joinCode));

  let roundClosedCount = 0;
  let resolveRoundClosed = null;

  const handleQuestionOpen = (bot, q) => {
    const isDuplicateTester = bot.index % 33 === 0; // ~3%
    const isLateTester = bot.index % 50 === 0; // ~2%
    const isDropReconnectTester = bot.index % 20 === 0; // ~5%

    const sendAnswer = () => {
      if (!bot.client || !bot.client.connected) return;
      const option = Math.floor(Math.random() * 4);
      const qQueue = bot.pendingSentAtByKey.get(q.questionId) || [];
      qQueue.push(Date.now());
      bot.pendingSentAtByKey.set(q.questionId, qQueue);
      metrics.answersSent += 1;
      bot.client.publish({
        destination: '/app/answer',
        body: JSON.stringify({
          gameId: bot.gameId,
          questionId: q.questionId,
          playerId: bot.playerId,
          reconnectToken: bot.reconnectToken,
          selectedOption: option
        })
      });
    };

    if (isDropReconnectTester && !bot.droppedThisRound) {
      bot.droppedThisRound = true;
      const dropDelay = 800 + Math.floor(Math.random() * 1500);
      setTimeout(async () => {
        metrics.reconnectAttempts += 1;
        try {
          await bot.client.deactivate();
          await sleep(1000);
          await api('/api/games/reconnect', 'POST', {
            gameId: bot.gameId,
            reconnectToken: bot.reconnectToken
          });
          const ok = await connectStompBot(bot, handleQuestionOpen, handleQuestionClosed, true);
          if (ok) {
            metrics.reconnectSucceeded += 1;
            sendAnswer();
          }
        } catch {
          // reconnect failure counted by attempts - succeeded
        }
      }, dropDelay);
      return;
    }

    const delayMs = isLateTester
      ? (QUESTION_SECONDS * 1000) + 450 + Math.floor(Math.random() * 300)
      : 300 + Math.floor(Math.random() * Math.max(500, (QUESTION_SECONDS * 1000) - 1200));

    setTimeout(() => {
      sendAnswer();
      if (isDuplicateTester) {
        setTimeout(() => sendAnswer(), 30);
      }
    }, delayMs);
  };

  const handleQuestionClosed = (bot) => {
    bot.droppedThisRound = false;
    if (bot.index === 1 && resolveRoundClosed) {
      roundClosedCount += 1;
      resolveRoundClosed();
      resolveRoundClosed = null;
    }
  };

  // Join and connect bots in batches
  for (let start = 0; start < bots.length; start += BATCH_SIZE) {
    const batch = bots.slice(start, start + BATCH_SIZE);
    await Promise.all(batch.map(async (bot) => {
      try {
        const joined = await api('/api/games/join', 'POST', {
          joinCode: bot.joinCode,
          nickname: bot.nickname
        });
        bot.playerId = joined.playerId;
        bot.reconnectToken = joined.reconnectToken;
        await connectStompBot(bot, handleQuestionOpen, handleQuestionClosed);
      } catch {
        metrics.connectFailed += 1;
      }
    }));
    await sleep(30);
  }

  console.log(`Connected ${metrics.connected}/${BOT_COUNT} bots (failed: ${metrics.connectFailed}). Starting quiz...`);

  for (let qIdx = 0; qIdx < QUESTION_COUNT; qIdx++) {
    const closedPromise = new Promise((resolve) => {
      resolveRoundClosed = resolve;
    });

    if (qIdx === 0) {
      await api(`/api/games/${game.gameId}/start`, 'POST', null, { 'X-Host-Secret': game.hostSecret });
    } else {
      await api(`/api/games/${game.gameId}/next`, 'POST', null, { 'X-Host-Secret': game.hostSecret });
    }

    await closedPromise;
    await sleep(1200);
  }

  await api(`/api/games/${game.gameId}/next`, 'POST', null, { 'X-Host-Secret': game.hostSecret });
  await sleep(600);

  const finalState = await api(`/api/games/${game.gameId}/state`);

  // Disconnect all bots cleanly
  await Promise.all(bots.map((b) => b.client ? b.client.deactivate().catch(() => {}) : Promise.resolve()));

  const totalAccounted =
    metrics.accepted +
    metrics.duplicatesBlocked +
    metrics.lateBlocked +
    metrics.rateLimited +
    metrics.otherRejected;

  const sortedLatencies = [...metrics.latenciesMs].sort((a, b) => a - b);
  console.log('\n=== LOAD TEST SUMMARY ===');
  console.log(`Bots requested:         ${BOT_COUNT}`);
  console.log(`Connections succeeded:  ${metrics.connected} (failed: ${metrics.connectFailed})`);
  console.log(`Reconnects (~5%):       ${metrics.reconnectSucceeded}/${metrics.reconnectAttempts}`);
  console.log(`Total answers sent:     ${metrics.answersSent}`);
  console.log(`Accepted answers:       ${metrics.accepted}`);
  console.log(`Duplicate blocked:      ${metrics.duplicatesBlocked}`);
  console.log(`Late answers blocked:   ${metrics.lateBlocked}`);
  console.log(`Rate limited:           ${metrics.rateLimited}`);
  console.log(`Other rejected:         ${metrics.otherRejected}`);
  console.log(`Accounted / Sent:       ${totalAccounted} / ${metrics.answersSent}`);
  console.log(`Final game state:       ${finalState.state} (players=${finalState.playerCount}, top1=${finalState.topLeaderboard?.[0]?.nickname}:${finalState.topLeaderboard?.[0]?.score || 0})`);
  console.log(`Answer ACK p50:         ${percentile(sortedLatencies, 50)} ms`);
  console.log(`Answer ACK p95:         ${percentile(sortedLatencies, 95)} ms`);
  console.log(`Answer ACK p99:         ${percentile(sortedLatencies, 99)} ms`);
  console.log(`Answer ACK max:         ${sortedLatencies[sortedLatencies.length - 1] || 0} ms`);
}

main().catch((err) => {
  console.error('Load test failed:', err);
  process.exit(1);
});
