package com.quizmaster.quiz.dto.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full quiz definition served over the INTERNAL API to attempt-service.
 *
 * Consumed by attempt-service at attempt start and stored as an immutable
 * JSON snapshot on the attempt. Because it is only ever reachable on the
 * trusted internal network (never gateway-routed), it deliberately includes
 * option correctness — attempt-service needs it to grade locally.
 *
 * Keep field names in sync with attempt-service's QuizSnapshot mirror.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuizSnapshotResponse {

    private UUID quizUuid;
    private String title;
    private String status;

    private Instant startsAt;
    private Instant expiresAt;

    private String timerMode;
    private Integer timeLimitSeconds;
    private Integer gracePeriodSeconds;
    private Integer perQuestionSeconds;

    private Integer maxAttempts;
    private Integer cooldownHours;

    private BigDecimal totalMarks;
    private BigDecimal passMarks;
    private BigDecimal negativeMarkingFactor;

    private String accessCode;

    private Integer questionsToServe;
    private Boolean shuffleQuestions;
    private Boolean shuffleOptions;
    private Boolean showCorrectAnswers;
    private Boolean showLeaderboard;

    private List<SnapshotQuestion> questions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SnapshotQuestion {
        private Long quizQuestionId;
        private UUID quizQuestionUuid;
        private UUID questionUuid;
        private String questionType;
        private String questionText;
        private String difficulty;
        private BigDecimal marks;
        private BigDecimal negativeMarks;
        private Integer perQuestionSecs;
        private Integer displayOrder;
        private String hintText;
        private BigDecimal hintMarkDeduction;
        private String mediaUrl;
        private String codeContent;
        private String codeLanguage;
        private String explanation;
        private List<SnapshotOption> options;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SnapshotOption {
        private UUID uuid;
        private String optionText;
        private Integer optionOrder;
        private Boolean isCorrect;
        private String mediaUrl;
        private String matchPairKey;
        private String matchPairVal;
    }
}
