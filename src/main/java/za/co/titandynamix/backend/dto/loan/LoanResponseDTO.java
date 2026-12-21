package za.co.titandynamix.backend.dto.loan;

import za.co.titandynamix.backend.dto.AuditLogDTO;
import za.co.titandynamix.backend.entity.LoanApplication;
import za.co.titandynamix.backend.entity.LoanAuditLog;
import za.co.titandynamix.backend.enums.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record LoanResponseDTO(
        Long id,
        String applicationNumber,
        String customerName,
        String customerEmail,
        String assignedBankerName,
        String idNumber,
        String phoneNumber,
        String employmentStatus,
        String employerName,
        BigDecimal monthlyIncome,
        String loanType,
        BigDecimal requestedAmount,
        Integer tenureMonths,
        ApplicationStatus status,
        String bankerRemarks,
        String currentResponsibleRole,
        String lastActionSummary,
        BigDecimal totalExistingMonthlyDebt,
        List<ExistingLoanDTO> existingLoans,
        List<AuditLogDTO> auditTrail,
        LocalDateTime createdAt
) {
    public static LoanResponseDTO fromEntity(LoanApplication app, List<LoanAuditLog> logs) {
        List<ExistingLoanDTO> existingLoanDTOs = app.getExistingLoans() == null
                                                         ? List.of()
                                                         : app.getExistingLoans().stream().map(ExistingLoanDTO::fromEntity).toList();

        BigDecimal totalDebt = existingLoanDTOs.stream()
                                       .map(ExistingLoanDTO::monthlyInstallment)
                                       .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<AuditLogDTO> auditDTOs = logs == null
                                              ? List.of()
                                              : logs.stream().map(AuditLogDTO::fromEntity).toList();

        String responsibleRole = switch (app.getStatus()) {
            case DOCS_REQUIRED -> "CUSTOMER";
            case SUBMITTED, UNDER_REVIEW -> "BANKER";
            case APPROVED, REJECTED -> "COMPLETED";
        };

        String lastSummary = auditDTOs.isEmpty()
                                     ? "Application submitted by " + app.getCustomer().getFullName() + " → Passed to BANKER"
                                     : auditDTOs.getFirst().actionSummary();

        return new LoanResponseDTO(
                app.getId(),
                app.getApplicationNumber(),
                app.getCustomer().getFullName(),
                app.getCustomer().getEmail(),
                app.getAssignedBanker() != null ? app.getAssignedBanker().getFullName() : "Unassigned",
                app.getIdNumber(),
                app.getPhoneNumber(),
                app.getEmploymentStatus(),
                app.getEmployerName(),
                app.getMonthlyIncome(),
                app.getLoanType(),
                app.getRequestedAmount(),
                app.getTenureMonths(),
                app.getStatus(),
                app.getBankerRemarks(),
                responsibleRole,
                lastSummary,
                totalDebt,
                existingLoanDTOs,
                auditDTOs,
                app.getCreatedAt()
        );
    }
}
