package com.quizmaster.quiz.controller.internal;

import com.quizmaster.quiz.dto.internal.QuizSnapshotResponse;
import com.quizmaster.quiz.entity.Quiz;
import com.quizmaster.quiz.entity.QuizQuestion;
import com.quizmaster.quiz.exception.ResourceNotFoundException;
import com.quizmaster.quiz.repository.QuizQuestionRepository;
import com.quizmaster.quiz.repository.QuizRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * INTERNAL service-to-service API.
 *
 * Consumed by attempt-service (over the internal network via Eureka + Feign)
 * to snapshot a quiz definition at attempt start. NOT routed by the
 * api-gateway, so it is unreachable from the public internet — which is why
 * it is safe to expose option correctness here.
 *
 * Convention: everything under /api/internal/** is trusted-network-only.
 * Never add a gateway route for these paths.
 */
@RestController
@RequestMapping("/api/internal")
@RequiredArgsConstructor
public class InternalQuizController {

    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;

    /** Full quiz definition for attempt-service to snapshot and grade against. */
    @GetMapping("/quizzes/{uuid}/snapshot")
    public ResponseEntity<QuizSnapshotResponse> getQuizSnapshot(@PathVariable String uuid) {
        Quiz quiz = quizRepository.findByUuidAndDeletedAtIsNull(UUID.fromString(uuid))
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

        List<QuizQuestion> quizQuestions =
                quizQuestionRepository.findByQuizIdWithQuestionsAndOptions(quiz.getId());

        List<QuizSnapshotResponse.SnapshotQuestion> questions = quizQuestions.stream()
                .map(this::toSnapshotQuestion)
                .collect(Collectors.toList());

        QuizSnapshotResponse snapshot = QuizSnapshotResponse.builder()
                .quizUuid(quiz.getUuid())
                .title(quiz.getTitle())
                .status(quiz.getStatus() != null ? quiz.getStatus().name() : null)
                .startsAt(quiz.getStartsAt())
                .expiresAt(quiz.getExpiresAt())
                .timerMode(quiz.getTimerMode() != null ? quiz.getTimerMode().name() : null)
                .timeLimitSeconds(quiz.getTimeLimitSeconds())
                .gracePeriodSeconds(quiz.getGracePeriodSeconds())
                .perQuestionSeconds(quiz.getPerQuestionSeconds())
                .maxAttempts(quiz.getMaxAttempts())
                .cooldownHours(quiz.getCooldownHours())
                .totalMarks(quiz.getTotalMarks())
                .passMarks(quiz.getPassMarks())
                .negativeMarkingFactor(quiz.getNegativeMarkingFactor())
                .accessCode(quiz.getAccessCode())
                .questionsToServe(quiz.getQuestionsToServe())
                .shuffleQuestions(quiz.getShuffleQuestions())
                .shuffleOptions(quiz.getShuffleOptions())
                .showCorrectAnswers(quiz.getShowCorrectAnswers())
                .questions(questions)
                .build();

        return ResponseEntity.ok(snapshot);
    }

    private QuizSnapshotResponse.SnapshotQuestion toSnapshotQuestion(QuizQuestion qq) {
        var question = qq.getQuestion();

        List<QuizSnapshotResponse.SnapshotOption> options = question.getOptions().stream()
                .sorted(Comparator.comparingInt(o -> o.getOptionOrder() == null ? 0 : o.getOptionOrder()))
                .map(o -> QuizSnapshotResponse.SnapshotOption.builder()
                        .uuid(o.getUuid())
                        .optionText(o.getOptionText())
                        .optionOrder(o.getOptionOrder())
                        .isCorrect(o.getIsCorrect())
                        .mediaUrl(o.getMediaUrl())
                        .matchPairKey(o.getMatchPairKey())
                        .matchPairVal(o.getMatchPairVal())
                        .build())
                .collect(Collectors.toList());

        return QuizSnapshotResponse.SnapshotQuestion.builder()
                .quizQuestionId(qq.getId())
                .quizQuestionUuid(qq.getUuid())
                .questionUuid(question.getUuid())
                .questionType(question.getQuestionType() != null ? question.getQuestionType().name() : null)
                .questionText(question.getQuestionText())
                .difficulty(question.getDifficulty() != null ? question.getDifficulty().name() : null)
                .marks(qq.getMarks())
                .negativeMarks(qq.getNegativeMarks())
                .perQuestionSecs(qq.getPerQuestionSecs())
                .displayOrder(qq.getDisplayOrder())
                .hintText(question.getHintText())
                .hintMarkDeduction(question.getHintMarkDeduction())
                .mediaUrl(question.getMediaUrl())
                .codeContent(question.getCodeContent())
                .codeLanguage(question.getCodeLanguage())
                .explanation(question.getExplanation())
                .options(options)
                .build();
    }
}
