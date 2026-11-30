package com.onboarding.controller;

import com.onboarding.model.ActivityLog;
import com.onboarding.service.ActivityLogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Who did what, newest first (Administrator only). */
@RestController
@RequestMapping("/api/activity")
public class ActivityController {

    private final ActivityLogService service;

    public ActivityController(ActivityLogService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<ActivityLog>> latest(@RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(service.latest(limit));
    }
}
