package com.quizmaster.quiz.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * Internal API of auth-service, resolved through Eureka by application
 * name and load-balanced — no URL configured anywhere.
 *
 * These calls bypass the api-gateway on purpose: service-to-service
 * traffic stays on the internal network, and /api/internal/** is never
 * routed by the gateway.
 */
@FeignClient(name = "quizmaster-auth-service", path = "/api/internal")
public interface AuthServiceClient {

    /** Groups the given user belongs to. */
    @GetMapping("/users/{userId}/groups")
    List<GroupSummary> getUserGroups(@PathVariable("userId") Long userId);

    /** Batch lookup of group names by UUID. */
    @GetMapping("/groups")
    List<GroupSummary> getGroupsByUuids(@RequestParam("uuids") List<String> uuids);
}
