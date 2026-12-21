package za.co.titandynamix.backend.dto;

import za.co.titandynamix.backend.entity.LoanAuditLog;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record AuditLogDTO(
        Long id,
        String actorName,
        Role actorRole,
        String actionSummary,
        String remarks,
        ApplicationStatus resultingStatus,
        String nextResponsibleRole,
        LocalDateTime createdAt
) {
    public static AuditLogDTO fromEntity(LoanAuditLog log) {
        return new AuditLogDTO(
                log.getId(),
                log.getActorName(),
                log.getActorRole(),
                log.getActionSummary(),
                log.getRemarks(),
                log.getResultingStatus(),
                log.getNextResponsibleRole(),
                log.getCreatedAt()
        );
    }
}
