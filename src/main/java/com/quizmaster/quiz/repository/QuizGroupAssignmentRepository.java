package com.quizmaster.quiz.repository;

import com.quizmaster.quiz.entity.QuizGroupAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface QuizGroupAssignmentRepository
        extends JpaRepository<QuizGroupAssignment, QuizGroupAssignment.QuizGroupAssignmentId> {

    boolean existsByQuizId(Long quizId);

    boolean existsByQuizIdAndGroupUuid(Long quizId, UUID groupUuid);

    List<QuizGroupAssignment> findByQuizId(Long quizId);

    @Modifying
    @Query("DELETE FROM QuizGroupAssignment a WHERE a.quiz.id = :quizId")
    void deleteByQuizId(@Param("quizId") Long quizId);

    /** All group UUIDs a quiz is assigned to (empty = open to everyone). */
    @Query("""
            SELECT a.groupUuid FROM QuizGroupAssignment a
            WHERE a.quiz.id = :quizId
            """)
    List<UUID> findGroupUuidsByQuizId(@Param("quizId") Long quizId);
}
