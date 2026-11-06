package com.taskflow.notification.security;

/** The caller, taken from the verified token and never from the request. */
public record AuthenticatedUser(Long userId, String email, String role) {
}
