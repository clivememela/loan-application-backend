package za.co.titandynamix.backend.service;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.titandynamix.backend.dto.loan.CustomerRemarkDTO;
import za.co.titandynamix.backend.dto.loan.LoanRequestDTO;
import za.co.titandynamix.backend.dto.loan.LoanResponseDTO;
import za.co.titandynamix.backend.dto.loan.StatusUpdateDTO;
import za.co.titandynamix.backend.entity.*;
import za.co.titandynamix.backend.enums.ApplicationStatus;
import za.co.titandynamix.backend.repository.LoanApplicationRepository;
import za.co.titandynamix.backend.repository.LoanAuditLogRepository;
import za.co.titandynamix.backend.repository.NotificationRepository;
import za.co.titandynamix.backend.repository.UserRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LoanApplicationService {

    private final LoanApplicationRepository loanApplicationRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final LoanAuditLogRepository loanAuditLogRepository;

    @Transactional
    public LoanResponseDTO submitApplication(String customerEmail, LoanRequestDTO loanRequestDTO) {
        User customer = userRepository.findByEmail(customerEmail)
                                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));

        User assignedBanker = userRepository.findFirstByRoleOrderByIdAsc(Role.BANKER).orElse(null);

        LoanApplication loanApplication = LoanApplication.builder()
                                      .customer(customer)
                                      .assignedBanker(assignedBanker)
                                      .idNumber(loanRequestDTO.idNumber())
                                      .phoneNumber(loanRequestDTO.phoneNumber())
                                      .employmentStatus(loanRequestDTO.employmentStatus())
                                      .employerName(loanRequestDTO.employerName())
                                      .monthlyIncome(loanRequestDTO.monthlyIncome())
                                      .loanType(loanRequestDTO.loanType())
                                      .requestedAmount(loanRequestDTO.requestedAmount())
                                      .tenureMonths(loanRequestDTO.tenureMonths())
                                      .status(ApplicationStatus.SUBMITTED)
                                      .build();

        if (loanRequestDTO.existingLoans() != null) {
            loanRequestDTO.existingLoans().forEach(dto ->
                                                    loanApplication.addExistingLoan(ExistingLoan.builder()
                                                                                .lenderName(dto.lenderName())
                                                                                .loanType(dto.loanType())
                                                                                .outstandingBalance(dto.outstandingBalance())
                                                                                .monthlyInstallment(dto.monthlyInstallment())
                                                                                .build())
            );
        }

        LoanApplication savedLoanApplication = loanApplicationRepository.save(loanApplication);

        loanAuditLogRepository.save(LoanAuditLog.builder()
                                  .loanApplication(savedLoanApplication)
                                  .actorName(customer.getFullName())
                                  .actorRole(Role.CUSTOMER)
                                  .actionSummary("Submitted loan application → Passed to Banker for review")
                                  .remarks("Requested " + savedLoanApplication.getLoanType().replace("_", " ") + " of R" + savedLoanApplication.getRequestedAmount())
                                  .resultingStatus(ApplicationStatus.SUBMITTED)
                                  .nextResponsibleRole("BANKER")
                                  .build());

        if (assignedBanker != null) {
            notificationRepository.save(Notification.builder()
                                          .recipient(assignedBanker)
                                          .loanApplication(savedLoanApplication)
                                          .message("New " + savedLoanApplication.getLoanType().replace("_", " ") +
                                                           " application (" + savedLoanApplication.getApplicationNumber() +
                                                           ") submitted by " + customer.getFullName() + ". Action required.")
                                          .build());
        }

        return mapToResponse(savedLoanApplication);
    }

    @Transactional(readOnly = true)
    public List<LoanResponseDTO> getCustomerApplications(String customerEmail) {
        return loanApplicationRepository.findByCustomerEmailOrderByCreatedAtDesc(customerEmail)
                       .stream()
                       .map(this::mapToResponse)
                       .toList();
    }

    @Transactional(readOnly = true)
    public List<LoanResponseDTO> getBankerAssignedApplications(String bankerEmail) {
        return loanApplicationRepository.findByAssignedBankerEmailOrAssignedBankerIsNullOrderByCreatedAtDesc(bankerEmail)
                       .stream()
                       .map(this::mapToResponse)
                       .toList();
    }

    @Transactional
    public LoanResponseDTO addCustomerRemark(Long loanId, String customerEmail, CustomerRemarkDTO request) {
        LoanApplication app = loanApplicationRepository.findById(loanId)
                .orElseThrow(() -> new EntityNotFoundException("Application not found"));

        if (!app.getCustomer().getEmail().equals(customerEmail)) {
            throw new AccessDeniedException("You can only add remarks to your own application");
        }

        if (app.getStatus() == ApplicationStatus.APPROVED || app.getStatus() == ApplicationStatus.REJECTED) {
            throw new IllegalStateException("Remarks can only be added to active applications");
        }

        User customer = userRepository.findByEmail(customerEmail)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));

        String responsibleRole = switch (app.getStatus()) {
            case DOCS_REQUIRED -> "CUSTOMER";
            case SUBMITTED, UNDER_REVIEW -> "BANKER";
            case APPROVED, REJECTED -> "COMPLETED";
        };

        loanAuditLogRepository.save(LoanAuditLog.builder()
                .loanApplication(app)
                .actorName(customer.getFullName())
                .actorRole(Role.CUSTOMER)
                .actionSummary("Added a remark")
                .remarks(request.remarks().trim())
                .resultingStatus(app.getStatus())
                .nextResponsibleRole(responsibleRole)
                .build());

        if (app.getAssignedBanker() != null) {
            notificationRepository.save(Notification.builder()
                    .recipient(app.getAssignedBanker())
                    .loanApplication(app)
                    .message("Customer " + customer.getFullName() + " added a remark on "
                            + app.getApplicationNumber() + ".")
                    .build());
        }

        return mapToResponse(app);
    }

    @Transactional
    public LoanResponseDTO updateWorkflowStatus(Long loanId, String bankerEmail, StatusUpdateDTO update) {
        LoanApplication app = loanApplicationRepository.findById(loanId)
                                      .orElseThrow(() -> new EntityNotFoundException("Application not found"));

        User banker = userRepository.findByEmail(bankerEmail)
                              .orElseThrow(() -> new EntityNotFoundException("Banker not found"));

        if (app.getAssignedBanker() != null && !app.getAssignedBanker().getEmail().equals(bankerEmail)) {
            throw new AccessDeniedException("You are not assigned to this application");
        }

        validateStateTransition(app.getStatus(), update.status());
        if (app.getAssignedBanker() == null) {
            app.setAssignedBanker(banker);
        }
        app.setStatus(update.status());
        app.setBankerRemarks(update.remarks());

        LoanApplication updatedApp = loanApplicationRepository.save(app);

        String nextOwner = (updatedApp.getStatus() == ApplicationStatus.DOCS_REQUIRED)
                                   ? "CUSTOMER"
                                   : (updatedApp.getStatus() == ApplicationStatus.APPROVED || updatedApp.getStatus() == ApplicationStatus.REJECTED)
                                             ? "COMPLETED"
                                             : "BANKER";

        String handoffLabel = switch (updatedApp.getStatus()) {
            case DOCS_REQUIRED -> "Requested supporting documents → Passed to Customer";
            case UNDER_REVIEW -> "Placed application under review → Retained by Banker";
            case APPROVED -> "Approved loan application → Workflow Completed";
            case REJECTED -> "Rejected loan application → Workflow Closed";
            default -> "Updated status to " + updatedApp.getStatus();
        };

        loanAuditLogRepository.save(LoanAuditLog.builder()
                                  .loanApplication(updatedApp)
                                  .actorName(banker.getFullName())
                                  .actorRole(Role.BANKER)
                                  .actionSummary(handoffLabel)
                                  .remarks(update.remarks())
                                  .resultingStatus(updatedApp.getStatus())
                                  .nextResponsibleRole(nextOwner)
                                  .build());

        // Clear all pending banker alerts once the banker saves a response and notifies the customer
        List<Notification> bankerAlerts = notificationRepository
                                                  .findByLoanApplicationIdAndRecipientRoleAndIsReadFalse(updatedApp.getId(), Role.BANKER);
        bankerAlerts.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(bankerAlerts);

        // Send persistent status update alert to the customer
        notificationRepository.save(Notification.builder()
                                      .recipient(updatedApp.getCustomer())
                                      .loanApplication(updatedApp)
                                      .message("Application " + updatedApp.getApplicationNumber() +
                                                       " status updated to " + updatedApp.getStatus() +
                                                       (updatedApp.getBankerRemarks() != null ? ": " + updatedApp.getBankerRemarks() : ""))
                                      .build());

        return mapToResponse(updatedApp);
    }

    private LoanResponseDTO mapToResponse(LoanApplication app) {
        List<LoanAuditLog> logs = loanAuditLogRepository.findByLoanApplicationIdOrderByCreatedAtDesc(app.getId());
        return LoanResponseDTO.fromEntity(app, logs);
    }

    private void validateStateTransition(ApplicationStatus current, ApplicationStatus next) {
        boolean validTransition = switch (current) {
            case SUBMITTED -> next == ApplicationStatus.UNDER_REVIEW
                                      || next == ApplicationStatus.DOCS_REQUIRED
                                      || next == ApplicationStatus.REJECTED;
            case UNDER_REVIEW -> next == ApplicationStatus.DOCS_REQUIRED
                                         || next == ApplicationStatus.APPROVED
                                         || next == ApplicationStatus.REJECTED;
            case DOCS_REQUIRED, APPROVED, REJECTED -> false;
        };

        if (!validTransition) {
            throw new IllegalStateException("Cannot transition loan application from " + current + " to " + next);
        }
    }
}
