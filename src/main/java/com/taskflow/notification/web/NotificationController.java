package com.taskflow.notification.web;

import com.taskflow.notification.security.AuthenticatedUser;
import com.taskflow.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Same two endpoints the in-process module in Core exposes, so the React client only changes its target. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    /** The caller's own notifications, newest first. The user comes from the token, not the URL. */
    @GetMapping
    public List<NotificationResponse> mine(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.listForUser(user.userId()).stream().map(NotificationResponse::from).toList();
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<Void> markRead(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        service.markRead(id, user.userId());
        return ResponseEntity.noContent().build();
    }
}
