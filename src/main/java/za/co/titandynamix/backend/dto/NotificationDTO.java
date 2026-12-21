package za.co.titandynamix.backend.dto;

import za.co.titandynamix.backend.entity.Notification;
import java.time.LocalDateTime;

public record NotificationDTO(
        Long id,
        Long loanApplicationId,
        String applicationNumber,
        String message,
        boolean isRead,
        LocalDateTime createdAt
) {
    public static NotificationDTO fromEntity(Notification n) {
        return new NotificationDTO(
                n.getId(),
                n.getLoanApplication().getId(),
                n.getLoanApplication().getApplicationNumber(),
                n.getMessage(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}
