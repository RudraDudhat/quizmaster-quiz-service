package com.quizmaster.quiz.service;

import com.quizmaster.quiz.client.AuthServiceClient;
import com.quizmaster.quiz.client.GroupSummary;
import com.quizmaster.quiz.dto.response.AvailableQuizResponse;
import com.quizmaster.quiz.entity.Quiz;
import com.quizmaster.quiz.enums.QuizStatus;
import com.quizmaster.quiz.exception.BadRequestException;
import com.quizmaster.quiz.exception.ResourceNotFoundException;
import com.quizmaster.quiz.repository.QuizGroupAssignmentRepository;
import com.quizmaster.quiz.repository.QuizQuestionRepository;
import com.quizmaster.quiz.repository.QuizRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Student-facing quiz catalog.
 *
 * Group membership lives in auth-service; we fetch the student's group
 * UUIDs through {@link AuthServiceClient} (Feign + Eureka) and include
 * quizzes assigned to any of them. If auth-service is unreachable we
 * degrade gracefully: only open (unassigned) quizzes are shown, and the
 * student sees a slightly smaller catalog instead of an error page.
 *
 * TODO(feign/attempt-service): re-attach per-student fields
 * (attemptsUsed, attemptsRemaining, studentBestScore, isPassed,
 * quizStatus=COMPLETED/MAX_ATTEMPTS_REACHED) once attempt-service exists.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class StudentDashboardService {

    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuizGroupAssignmentRepository quizGroupAssignmentRepository;
    private final AuthServiceClient authServiceClient;

    // ─── Public API ──────────────────────────────────────

    public Page<AvailableQuizResponse> getAvailableQuizzes(Long studentUserId, Pageable pageable) {
        Instant now = Instant.now();
        Set<UUID> memberGroupUuids = fetchStudentGroupUuids(studentUserId);

        Page<Quiz> quizPage = quizRepository.findAvailableQuizzes(now, pageable);

        List<AvailableQuizResponse> responses = quizPage.getContent().stream()
                .filter(quiz -> isQuizAccessible(quiz.getId(), memberGroupUuids))
                .map(quiz -> buildQuizResponse(quiz, now))
                .collect(Collectors.toList());

        return new PageImpl<>(responses, pageable, quizPage.getTotalElements());
    }

    public AvailableQuizResponse getQuizDetail(String quizUuid, Long studentUserId) {
        Quiz quiz = quizRepository.findByUuidAndDeletedAtIsNull(UUID.fromString(quizUuid))
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found"));

        if (quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new BadRequestException("Quiz is not available");
        }
        if (!isQuizAccessible(quiz.getId(), fetchStudentGroupUuids(studentUserId))) {
            throw new BadRequestException("Quiz not accessible");
        }

        return buildQuizResponse(quiz, Instant.now());
    }

    // ─── Helpers ─────────────────────────────────────────

    /**
     * The student's group UUIDs, from auth-service's internal API.
     * Returns an empty set when the call fails — catalog degrades to
     * open quizzes only rather than erroring.
     */
    private Set<UUID> fetchStudentGroupUuids(Long studentUserId) {
        try {
            return authServiceClient.getUserGroups(studentUserId).stream()
                    .map(GroupSummary::getUuid)
                    .map(UUID::fromString)
                    .collect(Collectors.toSet());
        } catch (Exception e) {
            log.warn("Could not fetch groups for user {} from auth-service: {} - showing open quizzes only",
                    studentUserId, e.getMessage());
            return Set.of();
        }
    }

    /**
     * A quiz is accessible when it has no group assignments (open to all)
     * OR it is assigned to at least one group the student belongs to.
     */
    private boolean isQuizAccessible(Long quizId, Set<UUID> memberGroupUuids) {
        List<UUID> assignedGroupUuids = quizGroupAssignmentRepository.findGroupUuidsByQuizId(quizId);
        if (assignedGroupUuids.isEmpty()) {
            return true;
        }
        return assignedGroupUuids.stream().anyMatch(memberGroupUuids::contains);
    }

    private AvailableQuizResponse buildQuizResponse(Quiz quiz, Instant now) {
        String quizStatus;
        if (quiz.getStartsAt() != null && now.isBefore(quiz.getStartsAt())) {
            quizStatus = "UPCOMING";
        } else if (quiz.getExpiresAt() != null && now.isAfter(quiz.getExpiresAt())) {
            quizStatus = "EXPIRED";
        } else {
            quizStatus = "AVAILABLE";
        }

        return AvailableQuizResponse.builder()
                .uuid(quiz.getUuid().toString())
                .title(quiz.getTitle())
                .description(quiz.getDescription())
                .categoryName(quiz.getCategory() != null ? quiz.getCategory().getName() : null)
                .difficulty(quiz.getDifficulty() != null ? quiz.getDifficulty().name() : null)
                .quizType(quiz.getQuizType() != null ? quiz.getQuizType().name() : null)
                .timeLimitSeconds(quiz.getTimeLimitSeconds())
                .totalMarks(quiz.getTotalMarks())
                .passMarks(quiz.getPassMarks())
                .questionCount((int) quizQuestionRepository.countByQuizId(quiz.getId()))
                .maxAttempts(quiz.getMaxAttempts())
                .startsAt(quiz.getStartsAt())
                .expiresAt(quiz.getExpiresAt())
                .quizStatus(quizStatus)
                .requiresAccessCode(quiz.getAccessCode() != null && !quiz.getAccessCode().isBlank())
                .shuffleQuestions(quiz.getShuffleQuestions())
                .showCorrectAnswers(quiz.getShowCorrectAnswers())
                .showLeaderboard(quiz.getShowLeaderboard())
                .assignedGroupUuids(quizGroupAssignmentRepository.findGroupUuidsByQuizId(quiz.getId())
                        .stream().map(UUID::toString).collect(Collectors.toList()))
                .build();
    }
}
