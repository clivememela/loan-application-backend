package za.co.titandynamix.backend.entity;

import org.junit.jupiter.api.Test;
import za.co.titandynamix.backend.dto.auth.LoginRequestDTO;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityLifecycleTest {

    @Test
    void onCreate_setsTimestampsAndRegeneratesBlankApplicationNumber() {
        LoanApplication application = LoanApplication.builder().applicationNumber("").build();
        LoanAuditLog auditLog = new LoanAuditLog();
        LoanDocument document = new LoanDocument();
        Notification notification = new Notification();

        application.onCreate();
        auditLog.onCreate();
        document.onCreate();
        notification.onCreate();

        assertTrue(application.getApplicationNumber().startsWith("LN-"));
        assertNotNull(application.getCreatedAt());
        assertNotNull(auditLog.getCreatedAt());
        assertNotNull(document.getUploadedAt());
        assertNotNull(notification.getCreatedAt());
    }

    @Test
    void role_getAuthorityReturnsSpringSecurityAuthority() {
        assertEquals("ROLE_CUSTOMER", Role.CUSTOMER.getAuthority());
        assertEquals("ROLE_BANKER", Role.BANKER.getAuthority());
    }

    @Test
    void loginRequest_recordExposesCredentials() {
        LoginRequestDTO request = new LoginRequestDTO("client@example.com", "password123");
        assertEquals("client@example.com", request.email());
        assertEquals("password123", request.password());
    }

    @Test
    void addExistingLoan_linksLoanBackToApplication() {
        LoanApplication application = LoanApplication.builder().existingLoans(new java.util.ArrayList<>()).build();
        ExistingLoan existingLoan = ExistingLoan.builder().lenderName("FNB").build();

        application.addExistingLoan(existingLoan);

        assertEquals(List.of(existingLoan), application.getExistingLoans());
        assertEquals(application, existingLoan.getLoanApplication());
    }
}
