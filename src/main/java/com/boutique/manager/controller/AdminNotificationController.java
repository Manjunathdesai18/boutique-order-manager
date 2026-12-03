package com.boutique.manager.controller;

import com.boutique.manager.dto.NotificationDto;
import com.boutique.manager.dto.PagedResponse;
import com.boutique.manager.model.NotificationMessage;
import com.boutique.manager.model.NotificationStatus;
import com.boutique.manager.repository.NotificationMessageRepository;
import com.boutique.manager.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Owner/staff view of the automated email delivery log. */
@RestController
@RequestMapping("/api/admin/store/notifications")
public class AdminNotificationController {

    private final NotificationMessageRepository notificationRepository;
    private final NotificationService notificationService;

    public AdminNotificationController(NotificationMessageRepository notificationRepository,
                                       NotificationService notificationService) {
        this.notificationRepository = notificationRepository;
        this.notificationService = notificationService;
    }

    @GetMapping
    public PagedResponse<NotificationDto> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        Page<NotificationMessage> result = notificationRepository.findAllByOrderByCreatedAtDesc(
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100)));
        return new PagedResponse<>(
                result.getContent().stream().map(this::toDto).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages(), result.isLast());
    }

    @PostMapping("/{id}/retry")
    public NotificationDto retry(@PathVariable Long id) {
        NotificationMessage message = notificationRepository.findById(id)
                .orElseThrow(() -> new com.boutique.manager.exception.ResourceNotFoundException(
                        "Notification not found with ID: " + id));
        message.setStatus(NotificationStatus.PENDING);
        message.setAttempts(0);
        message.setLastError(null);
        message.setSentAt(null);
        return toDto(notificationRepository.save(message));
    }

    @PostMapping("/test")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<Map<String, Object>> sendTest(@RequestBody(required = false) Map<String, String> payload) {
        String to = payload == null ? null : payload.get("to");
        String sentTo = notificationService.sendTestEmail(to);
        return ResponseEntity.ok(Map.of(
                "sent", true,
                "message", "Test email sent to " + sentTo + ".",
                "to", sentTo));
    }

    private NotificationDto toDto(NotificationMessage m) {
        return new NotificationDto(
                m.getId(),
                m.getChannel() != null ? m.getChannel().name() : "",
                m.getRecipient(),
                m.getSubject(),
                m.getStatus() != null ? m.getStatus().name() : "",
                m.getAttempts(),
                m.getLastError(),
                m.getRelatedOrder(),
                m.getCreatedAt(),
                m.getSentAt());
    }
}
