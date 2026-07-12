package com.quizmaster.quiz.controller.student;

import com.quizmaster.quiz.dto.response.ApiResponse;
import com.quizmaster.quiz.dto.response.AvailableQuizResponse;
import com.quizmaster.quiz.service.StudentDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Student quiz catalog.
 *
 * Routes:
 *   GET /api/v1/student/quizzes
 *   GET /api/v1/student/quizzes/{quizUuid}
 *
 * NOTE (microservices split): GET /api/v1/student/dashboard (attempt
 * statistics) moved out of quiz-service — it belongs to attempt-service /
 * analytics-service, which own attempt data.
 */
@RestController
@RequestMapping("/api/v1/student")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentDashboardController {

    private final StudentDashboardService studentDashboardService;

    // ─── Available quizzes (paginated) ───────────────────

    @GetMapping("/quizzes")
    public ResponseEntity<ApiResponse<Page<AvailableQuizResponse>>> getAvailableQuizzes(
            @RequestHeader("X-User-Id") Long userId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {

        Page<AvailableQuizResponse> quizzes =
                studentDashboardService.getAvailableQuizzes(userId, pageable);
        return ResponseEntity.ok(ApiResponse.success("Available quizzes retrieved", quizzes));
    }

    // ─── Single quiz detail ──────────────────────────────

    @GetMapping("/quizzes/{quizUuid}")
    public ResponseEntity<ApiResponse<AvailableQuizResponse>> getQuizDetail(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable String quizUuid) {

        AvailableQuizResponse quiz =
                studentDashboardService.getQuizDetail(quizUuid, userId);
        return ResponseEntity.ok(ApiResponse.success("Quiz details retrieved", quiz));
    }
}
