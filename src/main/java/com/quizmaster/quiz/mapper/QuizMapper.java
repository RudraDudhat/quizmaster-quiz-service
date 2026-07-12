package com.quizmaster.quiz.mapper;

import com.quizmaster.quiz.dto.request.CreateQuizRequest;
import com.quizmaster.quiz.dto.request.UpdateQuizRequest;
import com.quizmaster.quiz.dto.response.QuizResponse;
import com.quizmaster.quiz.entity.Quiz;
import com.quizmaster.quiz.entity.Tag;
import org.mapstruct.*;

import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

@Mapper(componentModel = "spring")
public interface QuizMapper {

    // ─── Entity → Response ──────────────────────────────

    @Mapping(source = "category.uuid", target = "categoryUuid")
    @Mapping(source = "category.name", target = "categoryName")
    @Mapping(source = "createdBy.uuid", target = "createdByUuid")
    @Mapping(source = "createdBy.fullName", target = "createdByName")
    @Mapping(source = "tags", target = "tags", qualifiedByName = "tagsToNames")
    QuizResponse toResponse(Quiz quiz);

    // ─── Request → Entity (Create) ──────────────────────

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "tags", ignore = true)
    @Mapping(target = "allowedIpRange", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deletedAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    Quiz toEntity(CreateQuizRequest request);

    // ─── Request → Entity (Update) ──────────────────────

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "tags", ignore = true)
    @Mapping(target = "allowedIpRange", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deletedAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    void updateEntityFromRequest(UpdateQuizRequest request, @MappingTarget Quiz quiz);

    // ─── Duplicate Quiz ─────────────────────────────────

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)

    @Mapping(target = "title", expression = "java(original.getTitle() + \" (Copy)\")")
    @Mapping(target = "description", source = "description")
    @Mapping(target = "instructions", source = "instructions")
    @Mapping(target = "category", source = "category")

    @Mapping(target = "createdBy", ignore = true)
    @Mapping(target = "createdByUserId", source = "userId")
    @Mapping(target = "createdByEmail", source = "adminEmail")

    @Mapping(target = "status", constant = "DRAFT")

    @Mapping(target = "accessCode", ignore = true)
    @Mapping(target = "startsAt", ignore = true)
    @Mapping(target = "expiresAt", ignore = true)

    @Mapping(target = "isPinned", constant = "false")
    @Mapping(target = "displayOrder", constant = "0")

    @Mapping(target = "tags", expression = "java(copyTags(original.getTags()))")

    @Mapping(target = "allowedIpRange", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deletedAt", ignore = true)
    @Mapping(target = "version", ignore = true)
    Quiz duplicate(Quiz original, String adminEmail, Long userId);

    // ─── Helpers ────────────────────────────────────────

    @Named("tagsToNames")
    default Set<String> tagsToNames(Set<Tag> tags) {
        if (tags == null) {
            return Collections.emptySet();
        }
        return tags.stream()
                .map(Tag::getName)
                .collect(Collectors.toSet());
    }

    default Set<Tag> copyTags(Set<Tag> tags) {
        return tags == null ? Collections.emptySet() : Set.copyOf(tags);
    }
}
