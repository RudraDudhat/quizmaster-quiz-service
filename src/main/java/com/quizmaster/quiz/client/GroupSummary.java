package com.quizmaster.quiz.client;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Mirror of auth-service's GroupSummaryResponse (internal API contract). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GroupSummary {
    private String uuid;
    private String name;
}
