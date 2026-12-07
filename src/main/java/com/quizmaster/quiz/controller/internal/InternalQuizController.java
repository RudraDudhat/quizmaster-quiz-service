package com.quizmaster.quiz.controller.internal;

import com.quizmaster.quiz.dto.internal.QuizSnapshotResponse;
import com.quizmaster.quiz.service.QuizSnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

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

    private final QuizSnapshotService quizSnapshotService;

    /**
     * Full quiz definition for attempt-service to snapshot and grade against.
     * Served from Redis when cached (see QuizSnapshotService).
     */
    @GetMapping("/quizzes/{uuid}/snapshot")
    public ResponseEntity<QuizSnapshotResponse> getQuizSnapshot(@PathVariable String uuid) {
        return ResponseEntity.ok(quizSnapshotService.getSnapshot(UUID.fromString(uuid)));
    }
}
