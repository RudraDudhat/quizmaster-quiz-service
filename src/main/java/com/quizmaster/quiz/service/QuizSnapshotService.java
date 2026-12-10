package com.quizmaster.quiz.service;

import com.quizmaster.quiz.config.CacheConfig;
import com.quizmaster.quiz.dto.internal.QuizSnapshotResponse;
import com.quizmaster.quiz.entity.Quiz;
import com.quizmaster.quiz.entity.QuizQuestion;
import com.quizmaster.quiz.exception.ResourceNotFoundException;
import com.quizmaster.quiz.repository.QuizQuestionRepository;
import com.quizmaster.quiz.repository.QuizRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Builds the full quiz definition that attempt-service snapshots at attempt
 * start. This is the hottest read in the service: when an exam opens, every
 * student's "start attempt" asks for the same quiz within seconds.
 */
@Service
@RequiredArgsConstructor
public class QuizSnapshotService {

    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;

    /**
     * Cached in Redis under the quiz UUID.
     *
     * sync = true: when many requests miss at the same moment, one of them
     * loads from PostgreSQL and the others wait for that result instead of
     * all running the same query.
     *
     * Every write that changes a quiz's content must evict this entry; see
     * QuizCacheEvictor and its callers. A "quiz not found" is not cached.
     */
    @Cacheable(cacheNames = CacheConfig.QUIZ_SNAPSHOT, key = "#p0", sync = true)
    @Transactional(readOnly = true)
    public QuizSnapshotResponse getSnapshot(UUID quizUuid) {
        Quiz quiz = quizRepository.findByUuidAndDeletedAtIsNull(quizUuid)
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
                .showLeaderboard(quiz.getShowLeaderboard())
                .questions(questions)
                .build();

        return snapshot;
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
