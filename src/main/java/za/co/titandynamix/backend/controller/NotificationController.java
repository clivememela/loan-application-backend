package za.co.titandynamix.backend.controller;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import za.co.titandynamix.backend.dto.NotificationDTO;
import za.co.titandynamix.backend.entity.Notification;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.repository.NotificationRepository;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepo;

    @GetMapping("/unread")
    @Transactional(readOnly = true)
    public ResponseEntity<List<NotificationDTO>> getUnread(Authentication auth) {
        List<NotificationDTO> list = notificationRepo
                                             .findByRecipientEmailAndIsReadFalseOrderByCreatedAtDesc(auth.getName())
                                             .stream()
                                             .map(NotificationDTO::fromEntity)
                                             .toList();
        return ResponseEntity.ok(list);
    }

    @PatchMapping("/{id}/confirm-read")
    @Transactional
    public ResponseEntity<Void> confirmAsRead(@PathVariable Long id, Authentication auth) {
        Notification notification = notificationRepo.findById(id)
                                            .orElseThrow(() -> new EntityNotFoundException("Notification not found"));

        if (!notification.getRecipient().getEmail().equals(auth.getName())) {
            throw new AccessDeniedException("Cannot dismiss another user's notification");
        }

        if (notification.getRecipient().getRole() == Role.CUSTOMER) {
            notification.setRead(true);
            notificationRepo.save(notification);
        }

        return ResponseEntity.noContent().build();
    }
}
