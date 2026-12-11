package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.GameHistoryItemDto;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.dto.JoinGameRequest;
import com.quiz.dto.JoinGameResponse;
import com.quiz.dto.LeaderboardEntryDto;
import com.quiz.dto.LobbyUpdateEvent;
import com.quiz.dto.PlayerAnswerSummaryDto;
import com.quiz.dto.QuestionPublicView;
import com.quiz.dto.ReconnectRequest;
import com.quiz.exception.QuizExceptions.DuplicateNicknameException;
import com.quiz.exception.QuizExceptions.GameNotFoundException;
import com.quiz.exception.QuizExceptions.IllegalGameStateException;
import com.quiz.exception.QuizExceptions.InvalidJoinCodeException;
import com.quiz.exception.QuizExceptions.InvalidReconnectTokenException;
import com.quiz.model.AnswerRecord;
import com.quiz.model.Game;
import com.quiz.model.GameState;
import com.quiz.model.Player;
import com.quiz.model.Question;
import com.quiz.repository.GameRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class PlayerSessionService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final class RateBucket {
        private final AtomicLong secondEpoch = new AtomicLong(-1);
        private final AtomicInteger counter = new AtomicInteger(0);
    }

    private final GameRepository gameRepository;
    private final ScoreboardService scoreboardService;
    private final SimpMessagingTemplate messagingTemplate;
    private final QuizProperties properties;
    private final Clock clock;
    private final QuizPersistencePort persistencePort;
    private final ConcurrentHashMap<String, RateBucket> rateBucketsByPlayer = new ConcurrentHashMap<>();

    public PlayerSessionService(
            GameRepository gameRepository,
            ScoreboardService scoreboardService,
            SimpMessagingTemplate messagingTemplate,
            QuizProperties properties,
            Clock clock
    ) {
        this(gameRepository, scoreboardService, messagingTemplate, properties, clock, QuizPersistencePort.NO_OP);
    }

    @Autowired
    public PlayerSessionService(
            GameRepository gameRepository,
            ScoreboardService scoreboardService,
            SimpMessagingTemplate messagingTemplate,
            QuizProperties properties,
            Clock clock,
            QuizPersistencePort persistencePort
    ) {
        this.gameRepository = gameRepository;
        this.scoreboardService = scoreboardService;
        this.messagingTemplate = messagingTemplate;
        this.properties = properties;
        this.clock = clock;
        this.persistencePort = persistencePort;
    }

    public JoinGameResponse joinGame(JoinGameRequest request) {
        Game game = gameRepository.findByJoinCode(request.joinCode())
                .orElseThrow(() -> new InvalidJoinCodeException("No active game found for join code: " + request.joinCode().toUpperCase(Locale.ROOT)));

        String nickname = request.nickname().trim();
        if (nickname.isEmpty()) {
            throw new IllegalArgumentException("Nickname cannot be blank");
        }
        String nicknameKey = nickname.toLowerCase(Locale.ROOT);
        String playerId = "p_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String reconnectToken = generateReconnectToken();

        long now;
        int playerCount;
        int answeredCount;
        GameState state;
        GameStateSnapshot snapshot;
        Player joinedPlayer;

        game.getAnswerStateLock().readLock().lock();
        try {
            if (game.getState() == GameState.FINISHED) {
                throw new IllegalGameStateException("This quiz has already finished");
            }

            String existingPlayerId = game.getPlayerIdByNicknameLower().putIfAbsent(nicknameKey, playerId);
            if (existingPlayerId != null) {
                throw new DuplicateNicknameException("Nickname '" + nickname + "' is already taken in this game");
            }

            now = clock.millis();
            joinedPlayer = new Player(playerId, game.getId(), nickname, reconnectToken, now);

            game.getPlayersById().put(playerId, joinedPlayer);
            game.getPlayerIdByReconnectToken().put(reconnectToken, playerId);
            gameRepository.indexReconnectToken(reconnectToken, game.getId());
            scoreboardService.registerPlayer(game.getId(), joinedPlayer);

            playerCount = game.getPlayersById().size();
            answeredCount = game.getCurrentQuestionAnsweredCount().get();
            state = game.getState();
            snapshot = buildSnapshot(game, joinedPlayer);
        } finally {
            game.getAnswerStateLock().readLock().unlock();
        }

        persistencePort.persistPlayerJoined(game.getId(), joinedPlayer);

        if (shouldPublishLobbyPulse(game, playerCount, now)) {
            LobbyUpdateEvent lobbyUpdate = LobbyUpdateEvent.of(
                    game.getId(),
                    state,
                    playerCount,
                    answeredCount,
                    recentPlayerNames(game),
                    now
            );
            messagingTemplate.convertAndSend("/topic/game/" + game.getId() + "/lobby", lobbyUpdate);
        }

        return new JoinGameResponse(
                game.getId(),
                game.getJoinCode(),
                game.getTitle(),
                playerId,
                reconnectToken,
                nickname,
                snapshot
        );
    }

    public GameStateSnapshot reconnect(ReconnectRequest request) {
        Game game;
        if (request.gameId() != null && !request.gameId().isBlank()) {
            game = gameRepository.findById(request.gameId())
                    .orElseThrow(() -> new GameNotFoundException("Game not found: " + request.gameId()));
        } else {
            game = gameRepository.findByReconnectToken(request.reconnectToken())
                    .orElseThrow(() -> new InvalidReconnectTokenException("Session not found or expired"));
        }

        String playerId = game.getPlayerIdByReconnectToken().get(request.reconnectToken());
        if (playerId == null) {
            throw new InvalidReconnectTokenException("Invalid reconnect token for this game");
        }

        Player player = game.getPlayersById().get(playerId);
        if (player == null) {
            throw new InvalidReconnectTokenException("Player session no longer exists");
        }

        return buildSnapshot(game, player);
    }

    public GameStateSnapshot getGameState(String gameId, String playerId) {
        return gameRepository.findById(gameId)
                .map(game -> buildSnapshot(game, playerId == null ? null : game.getPlayersById().get(playerId)))
                .or(() -> persistencePort.findFinishedSnapshot(gameId, playerId, properties.getLeaderboardTopN(), clock.millis()))
                .orElseThrow(() -> new GameNotFoundException("Game not found: " + gameId));
    }

    public List<GameHistoryItemDto> getRecentGames() {
        return persistencePort.findRecentGames(properties.getLeaderboardTopN());
    }

    public boolean isValidPlayerToken(String playerId, String reconnectToken) {
        if (playerId == null || playerId.isBlank() || reconnectToken == null || reconnectToken.isBlank()) {
            return false;
        }
        return gameRepository.findByReconnectToken(reconnectToken)
                .map(game -> playerId.equals(game.getPlayerIdByReconnectToken().get(reconnectToken)))
                .orElse(false);
    }

    public boolean allowAnswerRequest(String playerId) {
        int limit = properties.getRateLimitPerSecond();
        if (limit <= 0) {
            return true;
        }
        long currentSecond = clock.millis() / 1000L;
        RateBucket bucket = rateBucketsByPlayer.computeIfAbsent(playerId, ignored -> new RateBucket());
        long previousSecond = bucket.secondEpoch.get();
        if (previousSecond != currentSecond && bucket.secondEpoch.compareAndSet(previousSecond, currentSecond)) {
            bucket.counter.set(0);
        }
        return bucket.counter.incrementAndGet() <= limit;
    }

    public GameStateSnapshot buildSnapshot(Game game, Player player) {
        long now = clock.millis();
        GameState state = game.getState();
        Game.ActiveQuestionWindow window = game.getActiveWindow();

        QuestionPublicView currentQuestion = null;
        Integer correctIndex = null;
        List<Integer> optionCounts = null;
        boolean alreadyAnswered = false;
        PlayerAnswerSummaryDto myAnswer = null;

        if (window != null && (state == GameState.QUESTION_OPEN || state == GameState.QUESTION_CLOSED)) {
            Question question = window.question();
            currentQuestion = new QuestionPublicView(
                    question.id(),
                    window.questionIndex(),
                    game.getQuestions().size(),
                    question.text(),
                    question.options(),
                    question.durationMs(),
                    window.startedAtMs(),
                    window.deadlineAtMs()
            );
            if (state == GameState.QUESTION_CLOSED) {
                correctIndex = question.correctIndex();
                optionCounts = game.getLastRoundOptionCounts();
            }
            if (player != null) {
                AnswerRecord answer = player.getAnswerForQuestion(question.id());
                if (answer != null) {
                    alreadyAnswered = true;
                    // Never leak whether the answer was correct before the question closes
                    if (state == GameState.QUESTION_OPEN) {
                        myAnswer = new PlayerAnswerSummaryDto(question.id(), answer.selectedOption(), null, null);
                    } else {
                        myAnswer = new PlayerAnswerSummaryDto(question.id(), answer.selectedOption(), answer.correct(), answer.pointsAwarded());
                    }
                }
            }
        }

        List<LeaderboardEntryDto> topLeaderboard = (state == GameState.QUESTION_CLOSED || state == GameState.FINISHED)
                ? scoreboardService.getTopN(game.getId(), properties.getLeaderboardTopN())
                : List.of();

        Integer visibleScore = null;
        Integer myRank = null;
        Integer myStreak = null;
        Integer myBestStreak = null;
        String playerId = null;
        String nickname = null;

        if (player != null) {
            playerId = player.getId();
            nickname = player.getNickname();
            int score = player.getScore();
            if (state == GameState.QUESTION_OPEN && window != null) {
                AnswerRecord pending = player.getAnswerForQuestion(window.question().id());
                if (pending != null) {
                    score -= pending.pointsAwarded();
                }
            }
            visibleScore = score;
            myRank = scoreboardService.getRank(game.getId(), playerId);
            myStreak = player.getCurrentStreak();
            myBestStreak = player.getBestStreak();
        }

        return new GameStateSnapshot(
                game.getId(),
                game.getJoinCode(),
                game.getTitle(),
                state,
                game.getQuestions().size(),
                game.getCurrentQuestionIndex(),
                game.getPlayersById().size(),
                game.getCurrentQuestionAnsweredCount().get(),
                currentQuestion,
                correctIndex,
                optionCounts,
                topLeaderboard,
                recentPlayerNames(game),
                playerId,
                nickname,
                visibleScore,
                myRank,
                myStreak,
                myBestStreak,
                alreadyAnswered,
                myAnswer,
                now
        );
    }

    public List<String> recentPlayerNames(Game game) {
        return game.getPlayersById().values().stream()
                .sorted((a, b) -> Long.compare(b.getJoinedAtMs(), a.getJoinedAtMs()))
                .limit(25)
                .map(Player::getNickname)
                .toList();
    }

    public void cleanupRateLimiters(java.util.Collection<String> playerIds) {
        if (playerIds == null) {
            return;
        }
        for (String playerId : playerIds) {
            rateBucketsByPlayer.remove(playerId);
        }
    }

    public boolean shouldPublishLobbyPulse(Game game, int playerCount, long nowMs) {
        if (playerCount <= 50) {
            return true;
        }
        long prev = game.getLastLobbyBroadcastMs().get();
        return (nowMs - prev) >= 250L && game.getLastLobbyBroadcastMs().compareAndSet(prev, nowMs);
    }

    private String generateReconnectToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
