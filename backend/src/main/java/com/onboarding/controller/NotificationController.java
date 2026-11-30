package com.onboarding.controller;

import com.onboarding.config.CurrentUser;
import com.onboarding.model.Notification;
import com.onboarding.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** In-app notices for the logged-in team (IT, HR). The Administrator sees all of them. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    // ?unread=true shows only the ones not yet read
    @GetMapping
    public ResponseEntity<List<Notification>> list(@RequestParam(defaultValue = "false") boolean unread,
                                                   @RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size,
                                                   Authentication authentication) {
        return Paging.of(service.listFor(CurrentUser.role(authentication), unread), page, size);
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<Notification> markRead(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(service.markRead(id, CurrentUser.role(authentication)));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<Map<String, Integer>> markAllRead(Authentication authentication) {
        return ResponseEntity.ok(Map.of("marked", service.markAllRead(CurrentUser.role(authentication))));
    }
}
