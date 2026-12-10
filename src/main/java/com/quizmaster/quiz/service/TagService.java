package com.quizmaster.quiz.service;

import com.quizmaster.quiz.dto.request.TagRequest;
import com.quizmaster.quiz.dto.response.TagResponse;
import com.quizmaster.quiz.entity.Tag;
import com.quizmaster.quiz.exception.BadRequestException;
import com.quizmaster.quiz.mapper.TagMapper;
import com.quizmaster.quiz.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TagService {

    private final TagRepository tagRepository;
    private final TagMapper tagMapper;

    // ─── CREATE ─────────────────────────────────────────

    @Transactional
    public TagResponse createTag(TagRequest request) {
        tagRepository.findByNameIgnoreCase(request.getName())
                .ifPresent(existing -> {
                    throw new BadRequestException("Tag already exists. Please use a different name.");
                });

        Tag tag = tagMapper.toEntity(request);
        String baseSlug = generateSlug(request.getName());
        String finalSlug = baseSlug;
        int counter = 1;

        while (tagRepository.existsBySlug(finalSlug)) {
            finalSlug = baseSlug + "-" + counter;
            counter++;
        }

        tag.setSlug(finalSlug);
        tag = tagRepository.save(tag);
        return tagMapper.toResponse(tag);
    }

    // ─── READ ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<TagResponse> getAllTags() {
        return tagRepository.findAll()
                .stream()
                .map(tag -> {
                    TagResponse response = tagMapper.toResponse(tag);
                    long quizCount = tagRepository.countQuizzesByTagId(tag.getId());
                    long questionCount = tagRepository.countQuestionsByTagId(tag.getId());
                    response.setQuizCount(quizCount);
                    response.setQuestionCount(questionCount);
                    return response;
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<TagResponse> searchTags(String keyword) {
        return tagRepository.findByNameContainingIgnoreCase(keyword)
                .stream()
                .map(tagMapper::toResponse)
                .collect(Collectors.toList());
    }

    // ─── UPDATE ─────────────────────────────────────────

    @Transactional
    public TagResponse updateTag(UUID uuid, TagRequest request) {
        Tag tag = tagRepository.findByUuid(uuid)
                .orElseThrow(() -> new BadRequestException("Tag not found"));
        String name = request.getName().trim();
        tagRepository.findByNameIgnoreCase(name)
                .filter(other -> !other.getId().equals(tag.getId()))
                .ifPresent(other -> {
                    throw new BadRequestException("Tag already exists. Please use a different name.");
                });
        if (!name.equalsIgnoreCase(tag.getName())) {
            String baseSlug = generateSlug(name);
            String finalSlug = baseSlug;
            int counter = 1;
            while (tagRepository.existsBySlug(finalSlug)) {
                finalSlug = baseSlug + "-" + counter;
                counter++;
            }
            tag.setSlug(finalSlug);
        }
        tag.setName(name);
        TagResponse response = tagMapper.toResponse(tagRepository.save(tag));
        response.setQuizCount(tagRepository.countQuizzesByTagId(tag.getId()));
        response.setQuestionCount(tagRepository.countQuestionsByTagId(tag.getId()));
        return response;
    }

    /** Quizzes and questions that use a tag, for the tag details window. */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getUsage(UUID uuid) {
        Tag tag = tagRepository.findByUuid(uuid)
                .orElseThrow(() -> new BadRequestException("Tag not found"));
        java.util.List<java.util.Map<String, Object>> quizzes = tagRepository.findQuizzesByTagId(tag.getId()).stream()
                .map(q -> java.util.Map.<String, Object>of("uuid", q.getUuid(), "title", String.valueOf(q.getTitle()), "status", String.valueOf(q.getStatus())))
                .collect(Collectors.toList());
        java.util.List<java.util.Map<String, Object>> questions = tagRepository
                .findQuestionsByTagId(tag.getId(), org.springframework.data.domain.PageRequest.of(0, 50)).stream()
                .map(q -> java.util.Map.<String, Object>of("uuid", q.getUuid(), "text", String.valueOf(q.getQuestionText())))
                .collect(Collectors.toList());
        return java.util.Map.of("quizzes", quizzes, "questions", questions);
    }

    // ─── DELETE ─────────────────────────────────────────

    @Transactional
    public void deleteTag(UUID uuid) {
        Tag tag = tagRepository.findByUuid(uuid)
                .orElseThrow(() -> new BadRequestException("Tag not found"));
        long quizCount = tagRepository.countQuizzesByTagId(tag.getId());
        long questionCount = tagRepository.countQuestionsByTagId(tag.getId());
        if (quizCount > 0 || questionCount > 0) {
            throw new BadRequestException(
                    "Cannot delete. This tag is used in " + quizCount + " quizzes and " + questionCount + " questions."
            );
        }
        tagRepository.delete(tag);
    }

    // ─── HELPERS ────────────────────────────────────────

    private String generateSlug(String name) {
        return name.trim()
                .toLowerCase()
                .replaceAll("\\+\\+", "-plus-plus")   // c++ → c-plus-plus
                .replaceAll("\\+", "-plus")           // c+  → c-plus
                .replaceAll("#", "-sharp")            // c#  → c-sharp
                .replaceAll("\\.", "-dot-")           // node.js → node-dot-js
                .replaceAll("[^a-z0-9\\s-]", "")      // remove remaining specials
                .replaceAll("\\s+", "-")              // spaces → hyphens
                .replaceAll("-{2,}", "-")             // collapse multiple hyphens
                .replaceAll("^-|-$", "");             // trim leading/trailing hyphens
    }
}
