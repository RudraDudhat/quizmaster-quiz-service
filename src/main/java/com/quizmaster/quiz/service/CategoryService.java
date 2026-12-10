package com.quizmaster.quiz.service;

import com.quizmaster.quiz.cache.QuizCacheEvictor;
import com.quizmaster.quiz.config.CacheConfig;
import com.quizmaster.quiz.dto.request.CreateCategoryRequest;
import com.quizmaster.quiz.dto.response.CategoryResponse;
import com.quizmaster.quiz.entity.Category;
import com.quizmaster.quiz.exception.BadRequestException;
import com.quizmaster.quiz.mapper.CategoryMapper;
import com.quizmaster.quiz.repository.CategoryRepository;
import com.quizmaster.quiz.repository.QuizRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final CategoryMapper categoryMapper;
    private final QuizRepository quizRepository;
    private final QuizCacheEvictor cacheEvictor;

    // ─── CREATE ─────────────────────────────────────────

    @Transactional
    public CategoryResponse createCategory(CreateCategoryRequest request, String adminEmail, Long userId) {
        cacheEvictor.categories();
        Category parent = resolveParent(request.getParentUuid());

        Category category = categoryMapper.toEntity(request);
        category.setCreatedByUserId(userId);
        category.setCreatedByEmail(adminEmail);
        category.setParent(parent);

        category = categoryRepository.save(category);
        return categoryMapper.toResponse(category);
    }

    // ─── READ ───────────────────────────────────────────

    // Cached in Redis (single entry). Evicted whenever a category or a quiz
    // changes, because each row carries its quiz count.
    @Cacheable(CacheConfig.CATEGORIES)
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findByDeletedAtIsNull()
                .stream()
                .map(category -> {
                    CategoryResponse response = categoryMapper.toResponse(category);
                    long quizCount = quizRepository.countByCategoryIdAndDeletedAtIsNull(category.getId());
                    response.setQuizCount(quizCount);
                    return response;
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CategoryResponse getCategoryById(UUID uuid) {
        Category category = categoryRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Category not found"));
        CategoryResponse response = categoryMapper.toResponse(category);
        long quizCount = quizRepository.countByCategoryIdAndDeletedAtIsNull(category.getId());
        response.setQuizCount(quizCount);
        return response;
    }

    // ─── UPDATE ─────────────────────────────────────────

    @Transactional
    public CategoryResponse updateCategory(UUID uuid, CreateCategoryRequest request) {
        cacheEvictor.categories();
        Category category = categoryRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Category not found"));
        return doUpdateCategory(category, request);
    }

    private CategoryResponse doUpdateCategory(Category category, CreateCategoryRequest request) {
        categoryMapper.updateEntityFromRequest(request, category);

        // Resolve parent FK if provided
        if (request.getParentUuid() != null) {
            category.setParent(resolveParent(request.getParentUuid()));
        }

        category = categoryRepository.save(category);
        return categoryMapper.toResponse(category);
    }

    /** Quizzes in a category, for the category details window. */
    @Transactional(readOnly = true)
    public java.util.List<java.util.Map<String, Object>> getQuizzes(UUID uuid) {
        Category category = categoryRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Category not found"));
        return quizRepository.findByCategoryIdAndDeletedAtIsNull(category.getId(),
                        org.springframework.data.domain.PageRequest.of(0, 100, org.springframework.data.domain.Sort.by("title")))
                .stream()
                .map(q -> java.util.Map.<String, Object>of("uuid", q.getUuid(), "title", String.valueOf(q.getTitle()), "status", String.valueOf(q.getStatus())))
                .collect(java.util.stream.Collectors.toList());
    }

    // ─── SOFT DELETE ────────────────────────────────────

    @Transactional
    public void softDeleteCategory(UUID uuid) {
        cacheEvictor.categories();
        Category category = categoryRepository.findByUuidAndDeletedAtIsNull(uuid)
                .orElseThrow(() -> new BadRequestException("Category not found"));
        long quizCount = quizRepository.countByCategoryIdAndDeletedAtIsNull(category.getId());
        if (quizCount > 0) {
            throw new BadRequestException(
                    "Cannot delete. This category is used in " + quizCount + " quizzes. Reassign those quizzes first."
            );
        }
        category.setDeletedAt(Instant.now());
        categoryRepository.save(category);
    }

    // ─── HELPERS ────────────────────────────────────────

    private Category resolveParent(UUID parentUuid) {
        if (parentUuid == null)
            return null;
        return categoryRepository.findByUuidAndDeletedAtIsNull(parentUuid)
                .orElseThrow(() -> new BadRequestException("Parent category not found"));
    }
}
