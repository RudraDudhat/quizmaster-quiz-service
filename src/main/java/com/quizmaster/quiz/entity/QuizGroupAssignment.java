package com.quizmaster.quiz.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * Links a quiz to a student group.
 *
 * Groups live in auth-service (user domain), so we only store the group's
 * UUID here — never a JPA relation across service boundaries. Group names
 * and membership are fetched from auth-service when needed.
 */
@Entity
@Table(name = "quiz_group_assignments")
@IdClass(QuizGroupAssignment.QuizGroupAssignmentId.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuizGroupAssignment {

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quiz_id", nullable = false)
    private Quiz quiz;

    @Id
    @Column(name = "group_uuid", nullable = false)
    private UUID groupUuid;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "assigned_by_user_id", nullable = false)
    private Long assignedByUserId;

    @PrePersist
    public void prePersist() {
        if (assignedAt == null)
            assignedAt = Instant.now();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuizGroupAssignmentId implements Serializable {
        private Long quiz;
        private UUID groupUuid;
    }
}
