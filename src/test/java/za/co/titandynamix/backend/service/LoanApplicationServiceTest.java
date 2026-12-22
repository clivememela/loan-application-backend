package za.co.titandynamix.backend.service;

import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import za.co.titandynamix.backend.dto.loan.ExistingLoanDTO;
import za.co.titandynamix.backend.dto.loan.LoanRequestDTO;
import za.co.titandynamix.backend.dto.loan.LoanResponseDTO;
import za.co.titandynamix.backend.dto.loan.StatusUpdateDTO;
import za.co.titandynamix.backend.enums.ApplicationStatus;
import za.co.titandynamix.backend.entity.*;
import za.co.titandynamix.backend.repository.LoanApplicationRepository;
import za.co.titandynamix.backend.repository.LoanAuditLogRepository;
import za.co.titandynamix.backend.repository.NotificationRepository;
import za.co.titandynamix.backend.repository.UserRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanApplicationServiceTest {

    @Mock
    private LoanApplicationRepository loanRepo;

    @Mock
    private UserRepository userRepo;

    @Mock
    private NotificationRepository notificationRepo;

    @Mock
    private LoanAuditLogRepository auditLogRepo;

    @InjectMocks
    private LoanApplicationService loanService;

    @Test
    void submitApplication_linksMultipleExistingLoansCalculatesTotalDebtAndNotifiesBanker() {
        User customer = User.builder()
                                .id(1L)
                                .fullName("Thabo Mokoena")
                                .email("thabo@test.com")
                                .role(Role.CUSTOMER)
                                .build();

        User banker = User.builder()
                              .id(2L)
                              .fullName("Sarah Khumalo")
                              .email("sarah@test.com")
                              .role(Role.BANKER)
                              .build();

        when(userRepo.findByEmail("thabo@test.com")).thenReturn(Optional.of(customer));
        when(userRepo.findFirstByRoleOrderByIdAsc(Role.BANKER)).thenReturn(Optional.of(banker));
        when(loanRepo.save(any(LoanApplication.class))).thenAnswer(inv -> {
            LoanApplication saved = inv.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        LoanRequestDTO request = new LoanRequestDTO(
                "9001015000081",
                "0821234567",
                "PERMANENT",
                "Acme Corp",
                new BigDecimal("40000"),
                "HOME_LOAN",
                new BigDecimal("800000"),
                240,
                List.of(
                        new ExistingLoanDTO(null, "FNB", "Auto", new BigDecimal("100000"), new BigDecimal("3500")),
                        new ExistingLoanDTO(null, "ABSA", "Credit Card", new BigDecimal("20000"), new BigDecimal("1500"))
                )
        );

        LoanResponseDTO response = loanService.submitApplication("thabo@test.com", request);

        assertEquals(2, response.existingLoans().size());
        assertEquals(new BigDecimal("5000"), response.totalExistingMonthlyDebt());
        assertEquals("Sarah Khumalo", response.assignedBankerName());
        assertEquals(ApplicationStatus.SUBMITTED, response.status());
        assertEquals("BANKER", response.currentResponsibleRole());
        verify(auditLogRepo).save(any(LoanAuditLog.class));
        verify(notificationRepo).save(any(Notification.class));
    }

    @Test
    void updateWorkflowStatus_clearsBankerAlertsAndNotifiesCustomer() {
        User customer = User.builder()
                                .id(1L)
                                .fullName("Thabo Mokoena")
                                .email("thabo@test.com")
                                .role(Role.CUSTOMER)
                                .build();

        User banker = User.builder()
                              .id(2L)
                              .fullName("Sarah Khumalo")
                              .email("sarah@test.com")
                              .role(Role.BANKER)
                              .build();

        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .applicationNumber("LN-1010")
                                      .customer(customer)
                                      .assignedBanker(banker)
                                      .status(ApplicationStatus.SUBMITTED)
                                      .build();

        Notification pendingBankerAlert = Notification.builder()
                                                  .id(50L)
                                                  .recipient(banker)
                                                  .loanApplication(app)
                                                  .isRead(false)
                                                  .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("sarah@test.com")).thenReturn(Optional.of(banker));
        when(loanRepo.save(any(LoanApplication.class))).thenAnswer(inv -> inv.getArgument(0));
        when(notificationRepo.findByLoanApplicationIdAndRecipientRoleAndIsReadFalse(10L, Role.BANKER))
                .thenReturn(List.of(pendingBankerAlert));

        StatusUpdateDTO update = new StatusUpdateDTO(ApplicationStatus.DOCS_REQUIRED, "Upload PDF payslip");
        LoanResponseDTO response = loanService.updateWorkflowStatus(10L, "sarah@test.com", update);

        assertEquals(ApplicationStatus.DOCS_REQUIRED, response.status());
        assertEquals("Upload PDF payslip", response.bankerRemarks());
        assertEquals("CUSTOMER", response.currentResponsibleRole());
        assertTrue(pendingBankerAlert.isRead());
        verify(auditLogRepo).save(any(LoanAuditLog.class));
        verify(notificationRepo).saveAll(List.of(pendingBankerAlert));
        verify(notificationRepo).save(argThat(n -> n.getRecipient().equals(customer) && !n.isRead()));
    }

    @Test
    void updateWorkflowStatus_whenAlreadyRejected_throwsIllegalStateException() {
        User banker = User.builder()
                              .id(2L)
                              .fullName("Sarah Khumalo")
                              .email("sarah@test.com")
                              .role(Role.BANKER)
                              .build();

        LoanApplication rejectedApp = LoanApplication.builder()
                                              .id(10L)
                                              .assignedBanker(banker)
                                              .status(ApplicationStatus.REJECTED)
                                              .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(rejectedApp));
        when(userRepo.findByEmail("sarah@test.com")).thenReturn(Optional.of(banker));

        StatusUpdateDTO attemptReopen = new StatusUpdateDTO(ApplicationStatus.APPROVED, "Reopening rejected loan");

        assertThrows(IllegalStateException.class,
                () -> loanService.updateWorkflowStatus(10L, "sarah@test.com", attemptReopen));
    }

    @ParameterizedTest
    @CsvSource({
            "SUBMITTED, APPROVED",
            "DOCS_REQUIRED, UNDER_REVIEW",
            "APPROVED, REJECTED"
    })
    void updateWorkflowStatus_whenTransitionIsNotAllowed_throwsIllegalStateException(
            ApplicationStatus currentStatus, ApplicationStatus requestedStatus) {
        User banker = User.builder()
                              .id(2L)
                              .fullName("Sarah Khumalo")
                              .email("sarah@test.com")
                              .role(Role.BANKER)
                              .build();
        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .assignedBanker(banker)
                                      .status(currentStatus)
                                      .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("sarah@test.com")).thenReturn(Optional.of(banker));

        StatusUpdateDTO update = new StatusUpdateDTO(requestedStatus, "Attempted invalid transition");

        assertThrows(IllegalStateException.class,
                () -> loanService.updateWorkflowStatus(10L, "sarah@test.com", update));
        assertEquals(currentStatus, app.getStatus());
        verify(loanRepo, never()).save(any(LoanApplication.class));
        verify(auditLogRepo, never()).save(any(LoanAuditLog.class));
        verify(notificationRepo, never()).save(any(Notification.class));
    }

    @Test
    void updateWorkflowStatus_whenDifferentBankerAssigned_throwsAccessDeniedException() {
        User assignedBanker = User.builder()
                                      .id(2L)
                                      .email("sarah@test.com")
                                      .role(Role.BANKER)
                                      .build();

        User otherBanker = User.builder()
                                   .id(3L)
                                   .email("other.banker@test.com")
                                   .role(Role.BANKER)
                                   .build();

        LoanApplication app = LoanApplication.builder()
                                      .id(10L)
                                      .assignedBanker(assignedBanker)
                                      .status(ApplicationStatus.SUBMITTED)
                                      .build();

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("other.banker@test.com")).thenReturn(Optional.of(otherBanker));

        StatusUpdateDTO update = new StatusUpdateDTO(ApplicationStatus.UNDER_REVIEW, "Checking");

        assertThrows(AccessDeniedException.class,
                () -> loanService.updateWorkflowStatus(10L, "other.banker@test.com", update));
    }

    @Test
    void updateWorkflowStatus_whenApplicationMissing_throwsEntityNotFoundException() {
        when(loanRepo.findById(999L)).thenReturn(Optional.empty());

        StatusUpdateDTO update = new StatusUpdateDTO(ApplicationStatus.APPROVED, "Approved");

        assertThrows(EntityNotFoundException.class,
                () -> loanService.updateWorkflowStatus(999L, "sarah@test.com", update));
    }

    @Test
    void submitApplication_withoutExistingLoansOrAssignedBanker_doesNotNotifyBanker() {
        User customer = User.builder()
                .id(1L)
                .fullName("Thabo Mokoena")
                .email("thabo@test.com")
                .role(Role.CUSTOMER)
                .build();
        when(userRepo.findByEmail("thabo@test.com")).thenReturn(Optional.of(customer));
        when(userRepo.findFirstByRoleOrderByIdAsc(Role.BANKER)).thenReturn(Optional.empty());
        when(loanRepo.save(any(LoanApplication.class))).thenAnswer(inv -> {
            LoanApplication saved = inv.getArgument(0);
            saved.setId(100L);
            return saved;
        });
        when(auditLogRepo.findByLoanApplicationIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());

        LoanRequestDTO request = new LoanRequestDTO(
                "9001015000081", "0821234567", "PERMANENT", "Acme Corp",
                new BigDecimal("40000"), "PERSONAL_LOAN", new BigDecimal("80000"), 24, null);

        LoanResponseDTO response = loanService.submitApplication("thabo@test.com", request);

        assertEquals("Unassigned", response.assignedBankerName());
        assertTrue(response.existingLoans().isEmpty());
        assertEquals("Application submitted by Thabo Mokoena → Passed to BANKER", response.lastActionSummary());
        verify(notificationRepo, never()).save(any(Notification.class));
    }

    @Test
    void submitApplication_whenCustomerMissing_throwsEntityNotFoundException() {
        when(userRepo.findByEmail("ghost@test.com")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> loanService.submitApplication("ghost@test.com", new LoanRequestDTO(
                        "9001015000081", "0821234567", "PERMANENT", "Acme Corp",
                        new BigDecimal("40000"), "PERSONAL_LOAN", new BigDecimal("80000"), 24, List.of())));
    }

    @Test
    void getCustomerApplications_andGetBankerAssignedApplications_mapEntitiesAndAuditTrail() {
        User customer = User.builder().fullName("Thabo Mokoena").email("thabo@test.com").role(Role.CUSTOMER).build();
        User banker = User.builder().fullName("Sarah Khumalo").email("sarah@test.com").role(Role.BANKER).build();
        LoanApplication app = LoanApplication.builder()
                .id(10L)
                .applicationNumber("LN-1010")
                .customer(customer)
                .assignedBanker(banker)
                .status(ApplicationStatus.UNDER_REVIEW)
                .build();
        LoanAuditLog log = LoanAuditLog.builder()
                .id(77L)
                .actorName("Sarah Khumalo")
                .actorRole(Role.BANKER)
                .actionSummary("Placed application under review → Retained by Banker")
                .remarks("Checking affordability")
                .resultingStatus(ApplicationStatus.UNDER_REVIEW)
                .nextResponsibleRole("BANKER")
                .build();
        when(loanRepo.findByCustomerEmailOrderByCreatedAtDesc("thabo@test.com")).thenReturn(List.of(app));
        when(loanRepo.findByAssignedBankerEmailOrAssignedBankerIsNullOrderByCreatedAtDesc("sarah@test.com"))
                .thenReturn(List.of(app));
        when(auditLogRepo.findByLoanApplicationIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(log));

        List<LoanResponseDTO> customerApps = loanService.getCustomerApplications("thabo@test.com");
        List<LoanResponseDTO> bankerApps = loanService.getBankerAssignedApplications("sarah@test.com");

        assertEquals(1, customerApps.size());
        assertEquals(1, bankerApps.size());
        assertEquals("Placed application under review → Retained by Banker", customerApps.getFirst().lastActionSummary());
        assertEquals("Sarah Khumalo", bankerApps.getFirst().auditTrail().getFirst().actorName());
        assertEquals("BANKER", bankerApps.getFirst().auditTrail().getFirst().nextResponsibleRole());
    }

    @Test
    void addCustomerRemark_savesTrimmedAuditLogAndNotifiesAssignedBanker() {
        User customer = User.builder().fullName("Thabo Mokoena").email("thabo@test.com").role(Role.CUSTOMER).build();
        User banker = User.builder().fullName("Sarah Khumalo").email("sarah@test.com").role(Role.BANKER).build();
        LoanApplication app = LoanApplication.builder()
                .id(10L)
                .applicationNumber("LN-1010")
                .customer(customer)
                .assignedBanker(banker)
                .status(ApplicationStatus.UNDER_REVIEW)
                .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("thabo@test.com")).thenReturn(Optional.of(customer));
        when(auditLogRepo.findByLoanApplicationIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());

        LoanResponseDTO response = loanService.addCustomerRemark(
                10L, "thabo@test.com", new za.co.titandynamix.backend.dto.loan.CustomerRemarkDTO("  Please call me.  "));

        assertEquals(ApplicationStatus.UNDER_REVIEW, response.status());
        verify(auditLogRepo).save(argThat(log ->
                "Added a remark".equals(log.getActionSummary())
                        && "Please call me.".equals(log.getRemarks())
                        && "BANKER".equals(log.getNextResponsibleRole())));
        verify(notificationRepo).save(argThat(n -> n.getRecipient().equals(banker)));
    }

    @Test
    void addCustomerRemark_withoutAssignedBanker_skipsNotificationAndUsesStatusResponsibleRole() {
        User customer = User.builder().fullName("Thabo Mokoena").email("thabo@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                .id(10L)
                .applicationNumber("LN-1010")
                .customer(customer)
                .status(ApplicationStatus.DOCS_REQUIRED)
                .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("thabo@test.com")).thenReturn(Optional.of(customer));
        when(auditLogRepo.findByLoanApplicationIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());

        loanService.addCustomerRemark(10L, "thabo@test.com",
                new za.co.titandynamix.backend.dto.loan.CustomerRemarkDTO("Documents uploaded"));

        verify(auditLogRepo).save(argThat(log -> "CUSTOMER".equals(log.getNextResponsibleRole())));
        verify(notificationRepo, never()).save(any(Notification.class));
    }

    @Test
    void addCustomerRemark_rejectsMissingOwnershipAndClosedApplications() {
        User customer = User.builder().fullName("Thabo Mokoena").email("thabo@test.com").role(Role.CUSTOMER).build();
        User otherCustomer = User.builder().email("other@test.com").role(Role.CUSTOMER).build();
        LoanApplication app = LoanApplication.builder()
                .id(10L)
                .customer(customer)
                .status(ApplicationStatus.APPROVED)
                .build();
        var request = new za.co.titandynamix.backend.dto.loan.CustomerRemarkDTO("Hello");

        when(loanRepo.findById(999L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> loanService.addCustomerRemark(999L, "thabo@test.com", request));

        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        assertThrows(AccessDeniedException.class, () -> loanService.addCustomerRemark(10L, "other@test.com", request));
        assertThrows(IllegalStateException.class, () -> loanService.addCustomerRemark(10L, "thabo@test.com", request));

        when(userRepo.findByEmail("thabo@test.com")).thenReturn(Optional.empty());
        app.setStatus(ApplicationStatus.SUBMITTED);
        assertThrows(EntityNotFoundException.class, () -> loanService.addCustomerRemark(10L, "thabo@test.com", request));
    }

    @ParameterizedTest
    @CsvSource({
            "SUBMITTED, UNDER_REVIEW, BANKER",
            "SUBMITTED, DOCS_REQUIRED, CUSTOMER",
            "SUBMITTED, REJECTED, COMPLETED",
            "UNDER_REVIEW, DOCS_REQUIRED, CUSTOMER",
            "UNDER_REVIEW, APPROVED, COMPLETED",
            "UNDER_REVIEW, REJECTED, COMPLETED"
    })
    void updateWorkflowStatus_forValidTransitions_assignsBankerAndRecordsHandoff(
            ApplicationStatus currentStatus, ApplicationStatus nextStatus, String expectedResponsibleRole) {
        User customer = User.builder().fullName("Thabo Mokoena").email("thabo@test.com").role(Role.CUSTOMER).build();
        User banker = User.builder().fullName("Sarah Khumalo").email("sarah@test.com").role(Role.BANKER).build();
        LoanApplication app = LoanApplication.builder()
                .id(10L)
                .applicationNumber("LN-1010")
                .customer(customer)
                .status(currentStatus)
                .build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("sarah@test.com")).thenReturn(Optional.of(banker));
        when(loanRepo.save(any(LoanApplication.class))).thenAnswer(inv -> inv.getArgument(0));
        when(auditLogRepo.findByLoanApplicationIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());

        LoanResponseDTO response = loanService.updateWorkflowStatus(
                10L, "sarah@test.com", new StatusUpdateDTO(nextStatus, null));

        assertEquals(nextStatus, response.status());
        assertEquals("Sarah Khumalo", response.assignedBankerName());
        assertEquals(expectedResponsibleRole, response.currentResponsibleRole());
        verify(notificationRepo).save(argThat(n ->
                n.getRecipient().equals(customer) && n.getMessage().equals("Application LN-1010 status updated to " + nextStatus)));
    }

    @Test
    void updateWorkflowStatus_whenBankerMissing_throwsEntityNotFoundException() {
        LoanApplication app = LoanApplication.builder().id(10L).status(ApplicationStatus.SUBMITTED).build();
        when(loanRepo.findById(10L)).thenReturn(Optional.of(app));
        when(userRepo.findByEmail("sarah@test.com")).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> loanService.updateWorkflowStatus(10L, "sarah@test.com",
                        new StatusUpdateDTO(ApplicationStatus.UNDER_REVIEW, "Checking")));
    }
}
