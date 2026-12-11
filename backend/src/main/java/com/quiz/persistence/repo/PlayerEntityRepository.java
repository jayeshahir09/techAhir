package com.quiz.persistence.repo;

import com.quiz.persistence.entity.PlayerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlayerEntityRepository extends JpaRepository<PlayerEntity, String> {
    List<PlayerEntity> findByGameIdOrderByScoreDescJoinedAtMsAsc(String gameId);
    List<PlayerEntity> findTop10ByGameIdOrderByScoreDescFinalRankAscJoinedAtMsAsc(String gameId);
}
