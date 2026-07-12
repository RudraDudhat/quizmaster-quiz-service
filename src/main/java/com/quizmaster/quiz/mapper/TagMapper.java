package com.quizmaster.quiz.mapper;

import com.quizmaster.quiz.dto.request.TagRequest;
import com.quizmaster.quiz.dto.response.TagResponse;
import com.quizmaster.quiz.entity.Tag;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface TagMapper {

    // ─── Entity → Response ──────────────────────────────

    TagResponse toResponse(Tag tag);

    // ─── Request → Entity (Create) ──────────────────────

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true) // auto-generated in @PrePersist
    @Mapping(target = "slug", ignore = true) // auto-generated in service
    @Mapping(target = "createdAt", ignore = true)
    Tag toEntity(TagRequest request);
}
