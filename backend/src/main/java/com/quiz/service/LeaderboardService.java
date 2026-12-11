package com.quiz.service;

import com.quiz.dto.LeaderboardEntryDto;
import com.quiz.model.Player;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
public class LeaderboardService implements ScoreboardService {

    private record ScoreEntry(
            String playerId,
            String nickname,
            int score,
            long totalResponseMs,
            long joinedAtMs
    ) {
    }

    private static final Comparator<ScoreEntry> ENTRY_COMPARATOR = Comparator
            .comparingInt(ScoreEntry::score).reversed()
            .thenComparingLong(ScoreEntry::totalResponseMs)
            .thenComparingLong(ScoreEntry::joinedAtMs)
            .thenComparing(ScoreEntry::playerId);

    private static final class GameBoard {
        private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
        private final Map<String, ScoreEntry> entriesByPlayer = new HashMap<>();
        private final TreeSet<ScoreEntry> sortedEntries = new TreeSet<>(ENTRY_COMPARATOR);
    }

    private final ConcurrentHashMap<String, GameBoard> boardsByGame = new ConcurrentHashMap<>();

    @Override
    public void registerPlayer(String gameId, Player player) {
        updatePlayerScore(gameId, player);
    }

    @Override
    public void updatePlayerScore(String gameId, Player player) {
        GameBoard board = boardsByGame.computeIfAbsent(gameId, ignored -> new GameBoard());
        ScoreEntry updated = new ScoreEntry(
                player.getId(),
                player.getNickname(),
                player.getScore(),
                player.getTotalResponseMs(),
                player.getJoinedAtMs()
        );
        board.lock.writeLock().lock();
        try {
            ScoreEntry existing = board.entriesByPlayer.put(player.getId(), updated);
            if (existing != null) {
                board.sortedEntries.remove(existing);
            }
            board.sortedEntries.add(updated);
        } finally {
            board.lock.writeLock().unlock();
        }
    }

    @Override
    public List<LeaderboardEntryDto> getTopN(String gameId, int limit) {
        GameBoard board = boardsByGame.get(gameId);
        if (board == null || limit <= 0) {
            return List.of();
        }
        board.lock.readLock().lock();
        try {
            List<LeaderboardEntryDto> top = new ArrayList<>(Math.min(limit, board.sortedEntries.size()));
            int rank = 1;
            for (ScoreEntry entry : board.sortedEntries) {
                if (rank > limit) {
                    break;
                }
                top.add(new LeaderboardEntryDto(rank, entry.playerId(), entry.nickname(), entry.score()));
                rank++;
            }
            return List.copyOf(top);
        } finally {
            board.lock.readLock().unlock();
        }
    }

    @Override
    public Integer getRank(String gameId, String playerId) {
        GameBoard board = boardsByGame.get(gameId);
        if (board == null || playerId == null) {
            return null;
        }
        board.lock.readLock().lock();
        try {
            if (!board.entriesByPlayer.containsKey(playerId)) {
                return null;
            }
            int rank = 1;
            for (ScoreEntry entry : board.sortedEntries) {
                if (entry.playerId().equals(playerId)) {
                    return rank;
                }
                rank++;
            }
            return null;
        } finally {
            board.lock.readLock().unlock();
        }
    }

    @Override
    public LeaderboardSnapshot snapshot(String gameId, int topLimit) {
        GameBoard board = boardsByGame.get(gameId);
        if (board == null) {
            return new LeaderboardSnapshot(List.of(), Map.of(), 0);
        }
        board.lock.readLock().lock();
        try {
            int total = board.sortedEntries.size();
            List<LeaderboardEntryDto> top = new ArrayList<>(Math.min(topLimit, total));
            Map<String, Integer> ranks = new HashMap<>(total * 2);
            int rank = 1;
            for (ScoreEntry entry : board.sortedEntries) {
                if (rank <= topLimit) {
                    top.add(new LeaderboardEntryDto(rank, entry.playerId(), entry.nickname(), entry.score()));
                }
                ranks.put(entry.playerId(), rank);
                rank++;
            }
            return new LeaderboardSnapshot(List.copyOf(top), Map.copyOf(ranks), total);
        } finally {
            board.lock.readLock().unlock();
        }
    }

    @Override
    public void removeGame(String gameId) {
        if (gameId != null) {
            boardsByGame.remove(gameId);
        }
    }
}
