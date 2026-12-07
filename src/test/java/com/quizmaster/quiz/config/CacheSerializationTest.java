package com.quizmaster.quiz.config;

import com.quizmaster.quiz.dto.internal.QuizSnapshotResponse;
import com.quizmaster.quiz.dto.response.CategoryResponse;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The values stored in Redis must survive a write/read round trip unchanged.
 * Pure unit test: no Redis and no Spring context needed.
 */
class CacheSerializationTest {

    @Test
    void quizSnapshotSurvivesRoundTrip() {
        QuizSnapshotResponse original = QuizSnapshotResponse.builder()
                .quizUuid(UUID.randomUUID())
                .title("Java basics")
                .status("PUBLISHED")
                .startsAt(Instant.parse("2026-01-01T09:00:00Z"))
                .expiresAt(Instant.parse("2026-01-31T18:30:00Z"))
                .timerMode("GLOBAL")
                .timeLimitSeconds(1800)
                .totalMarks(new BigDecimal("10.50"))
                .passMarks(new BigDecimal("4.00"))
                .negativeMarkingFactor(new BigDecimal("0.25"))
                .shuffleQuestions(true)
                .questions(List.of(QuizSnapshotResponse.SnapshotQuestion.builder()
                        .quizQuestionId(7L)
                        .quizQuestionUuid(UUID.randomUUID())
                        .questionUuid(UUID.randomUUID())
                        .questionType("MCQ_SINGLE")
                        .questionText("What does JVM stand for?")
                        .marks(new BigDecimal("2.00"))
                        .options(List.of(
                                QuizSnapshotResponse.SnapshotOption.builder()
                                        .uuid(UUID.randomUUID()).optionText("Java Virtual Machine")
                                        .optionOrder(1).isCorrect(true).build(),
                                QuizSnapshotResponse.SnapshotOption.builder()
                                        .uuid(UUID.randomUUID()).optionText("Java Vendor Module")
                                        .optionOrder(2).isCorrect(false).build()))
                        .build()))
                .build();

        RedisSerializer<QuizSnapshotResponse> serializer = CacheConfig.quizSnapshotSerializer();
        QuizSnapshotResponse restored = serializer.deserialize(serializer.serialize(original));

        assertThat(restored).isEqualTo(original);
    }

    @Test
    void categoryListSurvivesRoundTrip() {
        List<CategoryResponse> original = List.of(
                CategoryResponse.builder()
                        .uuid(UUID.randomUUID()).name("Programming").slug("programming")
                        .quizCount(3L).displayOrder(1)
                        .createdAt(Instant.parse("2026-02-03T04:05:06Z"))
                        .build(),
                CategoryResponse.builder()
                        .uuid(UUID.randomUUID()).name("Databases").slug("databases")
                        .quizCount(0L).parentUuid(UUID.randomUUID()).parentName("Programming")
                        .build());

        RedisSerializer<List<CategoryResponse>> serializer = CacheConfig.categoryListSerializer();
        List<CategoryResponse> restored = serializer.deserialize(serializer.serialize(original));

        assertThat(restored).isEqualTo(original);
    }
}
