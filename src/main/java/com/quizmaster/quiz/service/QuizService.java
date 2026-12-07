package com.quizmaster.quiz.service;

import com.quizmaster.quiz.cache.QuizCacheEvictor;
import com.quizmaster.quiz.client.AuthServiceClient;
import com.quizmaster.quiz.client.GroupSummary;
import com.quizmaster.quiz.dto.request.CreateQuizRequest;
import com.quizmaster.quiz.dto.request.UpdateQuizRequest;
import com.quizmaster.quiz.dto.response.QuizResponse;
import com.quizmaster.quiz.dto.response.QuizResponse.AssignedGroupSummary;
import com.quizmaster.quiz.dto.response.SelectableQuizDto;
import com.quizmaster.quiz.entity.Category;
import com.quizmaster.quiz.entity.Quiz;
import com.quizmaster.quiz.entity.QuizGroupAssignment;
import com.quizmaster.quiz.entity.Tag;
import com.quizmaster.quiz.enums.QuizStatus;
import com.quizmaster.quiz.exception.BadRequestException;
import com.quizmaster.quiz.mapper.QuizMapper;
import com.quizmaster.quiz.repository.CategoryRepository;
import com.quizmaster.quiz.repository.QuizGroupAssignmentRepository;
import com.quizmaster.quiz.repository.QuizQuestionRepository;
import com.quizmaster.quiz.repository.QuizRepository;
import com.quizmaster.quiz.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class QuizService {

    private final QuizRepository quizRepository;
    private final CategoryRepository categoryRepository;
    private final TagRepository tagRepository;
    private final QuizGroupAssignmentRepository quizGroupAssignmentRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuizMapper quizMapper;
    private final AuthServiceClient authServiceClient;
    private final QuizCacheEvictor cacheEvictor;

    // ─── CREATE ─────────────────────────────────────────

    @Transactional
    public QuizResponse createQuiz(CreateQuizRequest request, String adminEmail, Long userId) {
        cacheEvictor.categories();
        Category category = null;
        if (request.getCategoryUuid() != null) {
            category = categoryRepository.findByUuidAndDeletedAtIsNull(request.getCategoryUuid())
                    .orElseThrow(() -> new BadRequestException("Category not found"));
        }

        Set<Tag> tags = resolveTags(request.getTagUuids());

        Quiz quiz = quizMapper.toEntity(request);
        quiz.setCreatedByUserId(userId);
        quiz.setCreatedByEmail(adminEmail);
        quiz.setCategory(category);
        quiz.setStatus(QuizStatus.DRAFT);
        quiz.setTags(tags);

        quiz = quizRepository.save(quiz);

        updateGroupAssignments(quiz, request.getGroupUuids(), userId);

        return toResponseWithGroups(quiz);
    }

    // ─── READ ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public QuizResponse getQuizById(UUID uuid) {
        Quiz quiz = quizRepository.findByUuidWithTagsAndCategory(uuid)
                .orElseThrow(() -> new BadRequestException("Quiz not found"));
        return toResponseWithGroups(quiz);
    }

    @Transactional(readOnly = true)
    public Page<QuizResponse> getAllQuizzes(Pageable pageable) {
        Page<Quiz> page = quizRepository.findByDeletedAtIsNull(pageable);
        return page.map(this::toResponseWithGroups);
    }

    @Transactional(readOnly = true)
    public Page<QuizResponse> getQuizzesByStatus(QuizStatus status, Pageable pageable) {
        Page<Quiz> page = quizRepository.findByStatusAndDeletedAtIsNull(status, pageable);
        return page.map(this::toResponseWithGroups);
    }

    @Transactional(readOnly = true)
    public List<SelectableQuizDto> getSelectableQuizzes() {
        List<QuizStatus> statuses = List.of(QuizStatus.DRAFT, QuizStatus.PUBLISHED);
        return quizRepository.findByStatusInAndDeletedAtIsNull(statuses).stream()
                .map(q -> new SelectableQuizDto(q.getUuid(), q.getTitle(), q.getStatus()))
                .collect(Collectors.toList());
    }

    // ─── UPDATE ─────────────────────────────────────────

    @Transactional
    public QuizResponse updateQuiz(UUID uuid, UpdateQuizRequest request, String adminEmail, Long userId) {
        cacheEvictor.quizSnapshot(uuid);
        cacheEvictor.categories();
        Quiz quiz = quizRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Quiz not found"));
        return doUpdateQuiz(quiz, request, userId);
    }

    private QuizResponse doUpdateQuiz(Quiz quiz, UpdateQuizRequest request, Long userId) {
        // MapStruct handles null-skipping for all scalar fields
        quizMapper.updateEntityFromRequest(request, quiz);

        // Category requires manual resolution (FK lookup)
        if (request.getCategoryUuid() != null) {
            Category category = categoryRepository.findByUuidAndDeletedAtIsNull(request.getCategoryUuid())
                    .orElseThrow(() -> new BadRequestException("Category not found"));
            quiz.setCategory(category);
        }

        // Tags require manual resolution (M2M lookup)
        if (request.getTagUuids() != null) {
            quiz.setTags(resolveTags(request.getTagUuids()));
        }

        // Bump version
        quiz.setVersion(quiz.getVersion() + 1);

        quiz = quizRepository.save(quiz);

        updateGroupAssignments(quiz, request.getGroupUuids(), userId);

        return toResponseWithGroups(quiz);
    }

    // ─── STATUS MANAGEMENT ──────────────────────────────

    @Transactional
    public QuizResponse updateStatus(UUID uuid, QuizStatus newStatus) {
        cacheEvictor.quizSnapshot(uuid);
        Quiz quiz = quizRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Quiz not found"));
        return doUpdateStatus(quiz, newStatus);
    }

    private QuizResponse doUpdateStatus(Quiz quiz, QuizStatus newStatus) {
        validateStatusTransition(quiz.getStatus(), newStatus);
        QuizStatus oldStatus = quiz.getStatus();
        quiz.setStatus(newStatus);
        quiz = quizRepository.save(quiz);

        // TODO(kafka): when the quiz transitions to PUBLISHED, publish a
        // QuizPublishedEvent(quizUuid, title, expiresAt, assignedGroupUuids)
        // to Kafka. notification-service consumes it, resolves group members
        // via auth-service, and fans out QUIZ_ASSIGNED notifications.
        // (This replaced the monolith's direct NotificationService call.)
        if (oldStatus != QuizStatus.PUBLISHED && newStatus == QuizStatus.PUBLISHED) {
            log.info("Quiz {} published — event publishing arrives with Kafka integration",
                    quiz.getUuid());
        }
        return toResponseWithGroups(quiz);
    }

    // ─── SOFT DELETE ────────────────────────────────────

    @Transactional
    public void softDeleteQuiz(UUID uuid) {
        cacheEvictor.quizSnapshot(uuid);
        cacheEvictor.categories();
        Quiz quiz = quizRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Quiz not found"));
        quiz.setDeletedAt(Instant.now());
        quiz.setStatus(QuizStatus.DELETED);
        quizRepository.save(quiz);
    }

    // ─── DUPLICATE ──────────────────────────────────────

    @Transactional
    public QuizResponse duplicateQuiz(UUID uuid, String adminEmail, Long userId) {
        cacheEvictor.categories();
        Quiz original = quizRepository.findByUuidWithTagsAndCategory(uuid)
                .orElseThrow(() -> new BadRequestException("Quiz not found"));
        Quiz copy = quizMapper.duplicate(original, adminEmail, userId);
        copy = quizRepository.save(copy);
        return toResponseWithGroups(copy);
    }

    // ─── HELPERS ────────────────────────────────────────

    private void validateStatusTransition(QuizStatus current, QuizStatus target) {
        boolean valid = switch (current) {
            case DRAFT -> target == QuizStatus.PUBLISHED;
            case PUBLISHED -> target == QuizStatus.ARCHIVED || target == QuizStatus.DRAFT;
            case ARCHIVED -> target == QuizStatus.DRAFT;
            case DELETED -> false;
        };
        if (!valid) {
            throw new BadRequestException(
                    "Invalid status transition: " + current + " → " + target);
        }
    }

    private Set<Tag> resolveTags(Set<UUID> tagUuids) {
        if (tagUuids == null || tagUuids.isEmpty())
            return Collections.emptySet();
        return tagRepository.findByUuidIn(tagUuids);
    }

    /**
     * Replaces this quiz's group assignments with the given group UUIDs.
     *
     * Group existence is NOT validated here anymore — groups live in
     * auth-service. TODO(feign): validate the UUIDs against auth-service's
     * internal group API before saving, so typos don't create dangling
     * assignments.
     */
    private void updateGroupAssignments(Quiz quiz, Set<UUID> groupUuids, Long userId) {
        quizGroupAssignmentRepository.deleteByQuizId(quiz.getId());

        if (groupUuids == null || groupUuids.isEmpty()) {
            return;
        }

        for (UUID groupUuid : groupUuids) {
            QuizGroupAssignment assignment = QuizGroupAssignment.builder()
                    .quiz(quiz)
                    .groupUuid(groupUuid)
                    .assignedByUserId(userId)
                    .build();
            quizGroupAssignmentRepository.save(assignment);
        }
    }

    private QuizResponse toResponseWithGroups(Quiz quiz) {
        QuizResponse response = quizMapper.toResponse(quiz);

        // We only store group UUIDs — names come from auth-service's
        // internal API. If the call fails, fall back to UUIDs with null
        // names instead of failing the whole response.
        List<String> groupUuids = quizGroupAssignmentRepository
                .findGroupUuidsByQuizId(quiz.getId()).stream()
                .map(UUID::toString)
                .collect(Collectors.toList());

        Map<String, String> namesByUuid = fetchGroupNames(groupUuids);

        Set<AssignedGroupSummary> assignedGroups = groupUuids.stream()
                .map(uuid -> AssignedGroupSummary.builder()
                        .uuid(uuid)
                        .name(namesByUuid.get(uuid))
                        .build())
                .collect(Collectors.toSet());

        response.setAssignedGroups(assignedGroups);
        // Derived field: how many questions are actually linked to this quiz.
        response.setQuestionCount(quizQuestionRepository.countByQuizId(quiz.getId()));
        return response;
    }

    /** Batch group-name lookup with graceful degradation. */
    private Map<String, String> fetchGroupNames(List<String> groupUuids) {
        if (groupUuids.isEmpty()) {
            return Map.of();
        }
        try {
            return authServiceClient.getGroupsByUuids(groupUuids).stream()
                    .collect(Collectors.toMap(GroupSummary::getUuid, GroupSummary::getName));
        } catch (Exception e) {
            log.warn("Could not fetch group names from auth-service: {}", e.getMessage());
            return Map.of();
        }
    }
}
