package com.quiz.service;

import com.quiz.config.QuizProperties;
import com.quiz.dto.AnswerSubmissionRequest;
import com.quiz.dto.CreateGameRequest;
import com.quiz.dto.CreateGameResponse;
import com.quiz.dto.GameStateSnapshot;
import com.quiz.dto.LeaderboardBroadcastEvent;
import com.quiz.dto.LobbyUpdateEvent;
import com.quiz.dto.PersonalQueueEvent;
import com.quiz.dto.QuestionBroadcastEvent;
import com.quiz.dto.QuestionClosedEvent;
import com.quiz.dto.QuestionInput;
import com.quiz.exception.QuizExceptions.ForbiddenHostActionException;
import com.quiz.exception.QuizExceptions.GameNotFoundException;
import com.quiz.exception.QuizExceptions.IllegalGameStateException;
import com.quiz.model.AnswerRecord;
import com.quiz.model.AnswerStatus;
import com.quiz.model.Game;
import com.quiz.model.GameState;
import com.quiz.model.Player;
import com.quiz.model.Question;
import com.quiz.repository.GameRepository;
import com.quiz.service.ScoreboardService.LeaderboardSnapshot;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class GameService {

    private static final String JOIN_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public record AnswerOutcome(
            AnswerStatus status,
            String message,
            int pointsAwarded,
            int totalScore
    ) {
    }

    private final GameRepository gameRepository;
    private final ScoringService scoringService;
    private final ScoreboardService scoreboardService;
    private final QuestionTimerService timerService;
    private final PlayerSessionService sessionService;
    private final SimpMessagingTemplate messagingTemplate;
    private final QuizProperties properties;
    private final Clock clock;
    private final QuizPersistencePort persistencePort;

    public GameService(
            GameRepository gameRepository,
            ScoringService scoringService,
            ScoreboardService scoreboardService,
            QuestionTimerService timerService,
            PlayerSessionService sessionService,
            SimpMessagingTemplate messagingTemplate,
            QuizProperties properties,
            Clock clock
    ) {
        this(
                gameRepository,
                scoringService,
                scoreboardService,
                timerService,
                sessionService,
                messagingTemplate,
                properties,
                clock,
                QuizPersistencePort.NO_OP
        );
    }

    @Autowired
    public GameService(
            GameRepository gameRepository,
            ScoringService scoringService,
            ScoreboardService scoreboardService,
            QuestionTimerService timerService,
            PlayerSessionService sessionService,
            SimpMessagingTemplate messagingTemplate,
            QuizProperties properties,
            Clock clock,
            QuizPersistencePort persistencePort
    ) {
        this.gameRepository = gameRepository;
        this.scoringService = scoringService;
        this.scoreboardService = scoreboardService;
        this.timerService = timerService;
        this.sessionService = sessionService;
        this.messagingTemplate = messagingTemplate;
        this.properties = properties;
        this.clock = clock;
        this.persistencePort = persistencePort;
    }

    public CreateGameResponse createGame(CreateGameRequest request) {
        String gameId = "g_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String joinCode = generateUniqueJoinCode();
        String hostSecret = "h_" + UUID.randomUUID().toString().replace("-", "");

        List<Question> questions = new ArrayList<>(request.questions().size());
        for (int i = 0; i < request.questions().size(); i++) {
            QuestionInput input = request.questions().get(i);
            long durationMs = input.timeLimitSeconds() != null
                    ? input.timeLimitSeconds() * 1000L
                    : properties.getQuestionDurationMs();
            questions.add(new Question(
                    "q_" + (i + 1) + "_" + UUID.randomUUID().toString().substring(0, 6),
                    i,
                    input.text().trim(),
                    input.options().stream().map(String::trim).toList(),
                    input.correctIndex(),
                    durationMs
            ));
        }

        long now = clock.millis();
        Game game = new Game(gameId, joinCode, request.title().trim(), hostSecret, questions, now);
        gameRepository.save(game);
        persistencePort.persistGameCreated(game);

        return new CreateGameResponse(
                game.getId(),
                game.getJoinCode(),
                game.getTitle(),
                game.getHostSecret(),
                questions.size(),
                game.getState(),
                now
        );
    }

    public GameStateSnapshot startGame(String gameId, String hostSecret) {
        Game game = findGameOrThrow(gameId);
        verifyHostSecret(game, hostSecret);

        QuestionBroadcastEvent broadcast;
        synchronized (game.getStateLock()) {
            game.getAnswerStateLock().writeLock().lock();
            try {
                if (game.getState() != GameState.WAITING) {
                    throw new IllegalGameStateException("Game can only be started from WAITING state (current: " + game.getState() + ")");
                }
                if (game.getQuestions().isEmpty()) {
                    throw new IllegalGameStateException("Cannot start a game with zero questions");
                }
                broadcast = openQuestionLocked(game, 0);
            } finally {
                game.getAnswerStateLock().writeLock().unlock();
            }
        }

        publishQuestionOpen(game, broadcast);
        persistencePort.persistGameState(game.getId(), GameState.QUESTION_OPEN);
        return sessionService.buildSnapshot(game, null);
    }

    public GameStateSnapshot closeQuestionNow(String gameId, String hostSecret) {
        Game game = findGameOrThrow(gameId);
        verifyHostSecret(game, hostSecret);

        int questionIndexToClose;
        synchronized (game.getStateLock()) {
            if (game.getState() != GameState.QUESTION_OPEN) {
                throw new IllegalGameStateException("No open question to close (current: " + game.getState() + ")");
            }
            questionIndexToClose = game.getCurrentQuestionIndex();
            timerService.cancelPendingClose(game);
        }

        closeQuestionIfOpen(gameId, questionIndexToClose);
        return sessionService.buildSnapshot(game, null);
    }

    public GameStateSnapshot nextQuestion(String gameId, String hostSecret) {
        Game game = findGameOrThrow(gameId);
        verifyHostSecret(game, hostSecret);

        QuestionBroadcastEvent broadcast = null;
        boolean finishedNow = false;

        synchronized (game.getStateLock()) {
            game.getAnswerStateLock().writeLock().lock();
            try {
                if (game.getState() != GameState.QUESTION_CLOSED) {
                    throw new IllegalGameStateException("Cannot advance to next question from state: " + game.getState());
                }
                int nextIndex = game.getCurrentQuestionIndex() + 1;
                if (nextIndex < game.getQuestions().size()) {
                    broadcast = openQuestionLocked(game, nextIndex);
                } else {
                    game.setState(GameState.FINISHED);
                    game.setActiveWindow(null);
                    finishedNow = true;
                }
            } finally {
                game.getAnswerStateLock().writeLock().unlock();
            }
        }

        if (broadcast != null) {
            publishQuestionOpen(game, broadcast);
            persistencePort.persistGameState(game.getId(), GameState.QUESTION_OPEN);
        } else if (finishedNow) {
            publishGameFinished(game);
            sessionService.cleanupRateLimiters(game.getPlayersById().keySet());
        }
        return sessionService.buildSnapshot(game, null);
    }

    public GameStateSnapshot endGame(String gameId, String hostSecret) {
        Game game = findGameOrThrow(gameId);
        verifyHostSecret(game, hostSecret);

        Game.ActiveQuestionWindow openWindowBeforeEnd = null;
        synchronized (game.getStateLock()) {
            game.getAnswerStateLock().writeLock().lock();
            try {
                if (game.getState() == GameState.FINISHED) {
                    throw new IllegalGameStateException("Game is already FINISHED");
                }
                if (game.getState() == GameState.QUESTION_OPEN) {
                    openWindowBeforeEnd = game.getActiveWindow();
                }
                timerService.cancelPendingClose(game);
                game.setState(GameState.FINISHED);
                game.setActiveWindow(null);
            } finally {
                game.getAnswerStateLock().writeLock().unlock();
            }
        }

        if (openWindowBeforeEnd != null) {
            persistRoundAnswers(game, openWindowBeforeEnd.question().id());
        }
        publishGameFinished(game);
        sessionService.cleanupRateLimiters(game.getPlayersById().keySet());
        return sessionService.buildSnapshot(game, null);
    }

    /**
     * Closes the active question if it still matches expectedQuestionIndex.
     * Uses writeLock on answerStateLock so no in-flight answer can commit after close.
     */
    public void closeQuestionIfOpen(String gameId, int expectedQuestionIndex) {
        Game game = gameRepository.findById(gameId).orElse(null);
        if (game == null) {
            return;
        }

        Game.ActiveQuestionWindow closedWindow;
        int answeredCount;
        int playerCount;
        boolean hasNext;

        synchronized (game.getStateLock()) {
            game.getAnswerStateLock().writeLock().lock();
            try {
                if (game.getState() != GameState.QUESTION_OPEN || game.getCurrentQuestionIndex() != expectedQuestionIndex) {
                    return;
                }
                closedWindow = game.getActiveWindow();
                game.setState(GameState.QUESTION_CLOSED);
                game.setPendingCloseFuture(null);
                answeredCount = game.getCurrentQuestionAnsweredCount().get();
                playerCount = game.getPlayersById().size();
                hasNext = (expectedQuestionIndex + 1) < game.getQuestions().size();
            } finally {
                game.getAnswerStateLock().writeLock().unlock();
            }
        }

        if (closedWindow == null) {
            return;
        }

        long now = clock.millis();
        Question question = closedWindow.question();
        LeaderboardSnapshot lbSnapshot = scoreboardService.snapshot(game.getId(), properties.getLeaderboardTopN());

        int[] counts = new int[4];
        for (Player player : game.getPlayersById().values()) {
            AnswerRecord answer = player.getAnswerForQuestion(question.id());
            if (answer != null && answer.selectedOption() >= 0 && answer.selectedOption() < 4) {
                counts[answer.selectedOption()]++;
            } else if (answer == null) {
                player.resetStreak();
            }
        }
        List<Integer> optionCounts = List.of(counts[0], counts[1], counts[2], counts[3]);
        game.setLastRoundOptionCounts(optionCounts);

        QuestionClosedEvent closedEvent = QuestionClosedEvent.of(
                game.getId(),
                question.id(),
                closedWindow.questionIndex(),
                game.getQuestions().size(),
                question.correctIndex(),
                hasNext,
                answeredCount,
                playerCount,
                optionCounts,
                now
        );
        messagingTemplate.convertAndSend("/topic/game/" + game.getId() + "/closed", closedEvent);

        LeaderboardBroadcastEvent lbEvent = LeaderboardBroadcastEvent.of(
                game.getId(),
                GameState.QUESTION_CLOSED,
                lbSnapshot.totalPlayers(),
                lbSnapshot.topEntries(),
                now
        );
        messagingTemplate.convertAndSend("/topic/game/" + game.getId() + "/leaderboard", lbEvent);

        for (Player player : game.getPlayersById().values()) {
            AnswerRecord answer = player.getAnswerForQuestion(question.id());
            Integer selectedOption = answer == null ? null : answer.selectedOption();
            boolean correct = answer != null && answer.correct();
            int pointsAwarded = answer == null ? 0 : answer.pointsAwarded();
            int rank = lbSnapshot.rankByPlayerId().getOrDefault(player.getId(), lbSnapshot.totalPlayers());

            PersonalQueueEvent personalEvent = PersonalQueueEvent.questionResult(
                    game.getId(),
                    question.id(),
                    selectedOption,
                    correct,
                    question.correctIndex(),
                    pointsAwarded,
                    player.getScore(),
                    rank,
                    player.getCurrentStreak(),
                    lbSnapshot.totalPlayers(),
                    now
            );
            messagingTemplate.convertAndSendToUser(player.getId(), "/queue/me", personalEvent);
        }

        persistRoundAnswers(game, question.id());
    }

    /**
     * Thread-safe, idempotent answer ingestion.
     * Holds shared readLock across state check and atomic putIfAbsent so question close
     * wait-free barriers never interleave with score updates.
     */
    public AnswerOutcome submitAnswer(AnswerSubmissionRequest request, String authenticatedPlayerId) {
        long receivedAtMs = clock.millis();

        Game game = gameRepository.findById(request.gameId()).orElse(null);
        if (game == null) {
            return new AnswerOutcome(AnswerStatus.INVALID, "Game not found", 0, 0);
        }

        String playerId = (authenticatedPlayerId != null && !authenticatedPlayerId.isBlank())
                ? authenticatedPlayerId
                : request.playerId();

        Player player = game.getPlayersById().get(playerId);
        if (player == null) {
            return new AnswerOutcome(AnswerStatus.INVALID, "Player is not registered in this game", 0, 0);
        }

        if (authenticatedPlayerId == null && (request.reconnectToken() == null
                || !request.reconnectToken().equals(player.getReconnectToken()))) {
            return new AnswerOutcome(AnswerStatus.INVALID, "Invalid player credentials", 0, player.getScore());
        }

        String compositeKey = Game.answerKey(game.getId(), request.questionId(), playerId);

        if (game.getAnswersByCompositeKey().containsKey(compositeKey)) {
            AnswerOutcome outcome = new AnswerOutcome(
                    AnswerStatus.ALREADY_ANSWERED,
                    "You have already answered this question",
                    0,
                    visibleScoreForPlayer(game, player)
            );
            sendAck(playerId, game, request.questionId(), null, outcome, receivedAtMs);
            return outcome;
        }

        if (!sessionService.allowAnswerRequest(playerId)) {
            AnswerOutcome outcome = new AnswerOutcome(
                    AnswerStatus.RATE_LIMITED,
                    "Too many requests; slow down",
                    0,
                    visibleScoreForPlayer(game, player)
            );
            sendAck(playerId, game, request.questionId(), null, outcome, receivedAtMs);
            return outcome;
        }

        int answeredCount;
        int playerCount;
        AnswerOutcome outcome;

        game.getAnswerStateLock().readLock().lock();
        try {
            Game.ActiveQuestionWindow window = game.getActiveWindow();
            GameState currentState = game.getState();

            if (currentState != GameState.QUESTION_OPEN || window == null || !window.question().id().equals(request.questionId())) {
                AnswerOutcome timeUp = new AnswerOutcome(
                        AnswerStatus.TIME_UP,
                        "Question is closed; answer rejected",
                        0,
                        visibleScoreForPlayer(game, player)
                );
                sendAck(playerId, game, request.questionId(), null, timeUp, receivedAtMs);
                return timeUp;
            }

            if (receivedAtMs > window.effectiveDeadlineAtMs()) {
                AnswerOutcome timeUp = new AnswerOutcome(
                        AnswerStatus.TIME_UP,
                        "Time is up; answer arrived after deadline",
                        0,
                        visibleScoreForPlayer(game, player)
                );
                sendAck(playerId, game, request.questionId(), null, timeUp, receivedAtMs);
                return timeUp;
            }

            Question question = window.question();
            if (request.selectedOption() < 0 || request.selectedOption() >= question.options().size()) {
                AnswerOutcome invalid = new AnswerOutcome(
                        AnswerStatus.INVALID,
                        "Invalid option index",
                        0,
                        visibleScoreForPlayer(game, player)
                );
                sendAck(playerId, game, request.questionId(), null, invalid, receivedAtMs);
                return invalid;
            }

            boolean isCorrect = request.selectedOption() == question.correctIndex();
            long remainingMs = scoringService.calculateRemainingMs(question.durationMs(), window.deadlineAtMs(), receivedAtMs);
            int points = scoringService.calculatePoints(isCorrect, question.durationMs(), window.deadlineAtMs(), receivedAtMs);
            long responseTimeMs = Math.max(0L, receivedAtMs - window.startedAtMs());

            AnswerRecord candidate = new AnswerRecord(
                    game.getId(),
                    question.id(),
                    playerId,
                    request.selectedOption(),
                    isCorrect,
                    points,
                    receivedAtMs,
                    remainingMs,
                    responseTimeMs
            );

            AnswerRecord previous = game.getAnswersByCompositeKey().putIfAbsent(compositeKey, candidate);
            if (previous != null) {
                AnswerOutcome dup = new AnswerOutcome(
                        AnswerStatus.ALREADY_ANSWERED,
                        "You have already answered this question",
                        0,
                        visibleScoreForPlayer(game, player)
                );
                sendAck(playerId, game, request.questionId(), null, dup, receivedAtMs);
                return dup;
            }

            player.addAnswerOutcome(question.id(), candidate);
            scoreboardService.updatePlayerScore(game.getId(), player);
            answeredCount = game.getCurrentQuestionAnsweredCount().incrementAndGet();
            playerCount = game.getPlayersById().size();
            outcome = new AnswerOutcome(
                    AnswerStatus.ACCEPTED,
                    "Answer locked in",
                    points,
                    visibleScoreForPlayer(game, player)
            );
        } finally {
            game.getAnswerStateLock().readLock().unlock();
        }

        sendAck(playerId, game, request.questionId(), request.selectedOption(), outcome, receivedAtMs);

        if (answeredCount == playerCount || sessionService.shouldPublishLobbyPulse(game, playerCount, receivedAtMs)) {
            LobbyUpdateEvent progressEvent = LobbyUpdateEvent.of(
                    game.getId(),
                    game.getState(),
                    playerCount,
                    answeredCount,
                    List.of(),
                    receivedAtMs
            );
            messagingTemplate.convertAndSend("/topic/game/" + game.getId() + "/lobby", progressEvent);
        }

        return outcome;
    }

    private QuestionBroadcastEvent openQuestionLocked(Game game, int questionIndex) {
        Question question = game.getQuestions().get(questionIndex);
        long startedAt = clock.millis();
        long deadlineAt = startedAt + question.durationMs();
        long effectiveDeadlineAt = deadlineAt + properties.getAnswerGraceMs();

        game.setCurrentQuestionIndex(questionIndex);
        game.getCurrentQuestionAnsweredCount().set(0);
        game.setLastRoundOptionCounts(null);
        game.setActiveWindow(new Game.ActiveQuestionWindow(
                question,
                questionIndex,
                startedAt,
                deadlineAt,
                effectiveDeadlineAt
        ));
        game.setState(GameState.QUESTION_OPEN);

        long closeDelayMs = Math.max(0L, effectiveDeadlineAt - startedAt);
        timerService.scheduleQuestionClose(game, closeDelayMs, () -> closeQuestionIfOpen(game.getId(), questionIndex));

        return QuestionBroadcastEvent.of(
                game.getId(),
                question.id(),
                questionIndex,
                game.getQuestions().size(),
                question.text(),
                question.options(),
                question.durationMs(),
                startedAt,
                deadlineAt,
                startedAt
        );
    }

    private void publishQuestionOpen(Game game, QuestionBroadcastEvent event) {
        messagingTemplate.convertAndSend("/topic/game/" + game.getId() + "/question", event);
        messagingTemplate.convertAndSend(
                "/topic/game/" + game.getId() + "/lobby",
                LobbyUpdateEvent.of(game.getId(), GameState.QUESTION_OPEN, game.getPlayersById().size(), 0, List.of(), event.serverNow())
        );
    }

    private void publishGameFinished(Game game) {
        long now = clock.millis();
        LeaderboardSnapshot lbSnapshot = scoreboardService.snapshot(game.getId(), properties.getLeaderboardTopN());

        LeaderboardBroadcastEvent lbEvent = LeaderboardBroadcastEvent.of(
                game.getId(),
                GameState.FINISHED,
                lbSnapshot.totalPlayers(),
                lbSnapshot.topEntries(),
                now
        );
        messagingTemplate.convertAndSend("/topic/game/" + game.getId() + "/leaderboard", lbEvent);
        messagingTemplate.convertAndSend(
                "/topic/game/" + game.getId() + "/lobby",
                LobbyUpdateEvent.of(game.getId(), GameState.FINISHED, lbSnapshot.totalPlayers(), game.getCurrentQuestionAnsweredCount().get(), List.of(), now)
        );

        for (Player player : game.getPlayersById().values()) {
            int rank = lbSnapshot.rankByPlayerId().getOrDefault(player.getId(), lbSnapshot.totalPlayers());
            messagingTemplate.convertAndSendToUser(
                    player.getId(),
                    "/queue/me",
                    PersonalQueueEvent.finalSummary(game.getId(), player.getScore(), rank, player.getBestStreak(), lbSnapshot.totalPlayers(), now)
            );
        }

        persistencePort.persistGameFinished(
                game.getId(),
                GameState.FINISHED,
                now,
                List.copyOf(game.getPlayersById().values()),
                lbSnapshot.rankByPlayerId()
        );
    }

    private void persistRoundAnswers(Game game, String questionId) {
        List<AnswerRecord> roundAnswers = new ArrayList<>();
        List<Player> players = List.copyOf(game.getPlayersById().values());
        for (Player player : players) {
            AnswerRecord rec = player.getAnswerForQuestion(questionId);
            if (rec != null) {
                roundAnswers.add(rec);
            }
        }
        persistencePort.persistRoundClosed(game.getId(), roundAnswers, players);
    }

    private void sendAck(
            String playerId,
            Game game,
            String questionId,
            Integer selectedOption,
            AnswerOutcome outcome,
            long serverNow
    ) {
        PersonalQueueEvent ack = PersonalQueueEvent.ack(
                game.getId(),
                questionId,
                outcome.status(),
                outcome.message(),
                selectedOption,
                outcome.totalScore(),
                game.getPlayersById().size(),
                serverNow
        );
        messagingTemplate.convertAndSendToUser(playerId, "/queue/me", ack);
    }

    private int visibleScoreForPlayer(Game game, Player player) {
        int total = player.getScore();
        Game.ActiveQuestionWindow window = game.getActiveWindow();
        if (game.getState() == GameState.QUESTION_OPEN && window != null) {
            AnswerRecord pending = player.getAnswerForQuestion(window.question().id());
            if (pending != null) {
                total -= pending.pointsAwarded();
            }
        }
        return total;
    }

    private Game findGameOrThrow(String gameId) {
        return gameRepository.findById(gameId)
                .orElseThrow(() -> new GameNotFoundException("Game not found: " + gameId));
    }

    private void verifyHostSecret(Game game, String hostSecret) {
        if (hostSecret != null && !hostSecret.isBlank() && !game.getHostSecret().equals(hostSecret)) {
            throw new ForbiddenHostActionException("Invalid host secret");
        }
    }

    private String generateUniqueJoinCode() {
        for (int attempt = 0; attempt < 50; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(JOIN_CODE_ALPHABET.charAt(SECURE_RANDOM.nextInt(JOIN_CODE_ALPHABET.length())));
            }
            String code = sb.toString();
            if (!gameRepository.existsByJoinCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Unable to allocate unique join code");
    }
}
