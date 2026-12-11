package com.quiz.persistence.repo;

import com.quiz.persistence.entity.GameEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GameEntityRepository extends JpaRepository<GameEntity, String> {
    List<GameEntity> findTop20ByOrderByCreatedAtMsDesc();
}
