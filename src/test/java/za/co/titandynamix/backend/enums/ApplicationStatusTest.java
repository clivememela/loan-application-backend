package za.co.titandynamix.backend.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApplicationStatusTest {

    @Test
    void responsibleRole_mapsEveryStatusToWorkflowOwner() {
        assertEquals("BANKER", ApplicationStatus.SUBMITTED.responsibleRole());
        assertEquals("BANKER", ApplicationStatus.UNDER_REVIEW.responsibleRole());
        assertEquals("CUSTOMER", ApplicationStatus.DOCS_REQUIRED.responsibleRole());
        assertEquals("COMPLETED", ApplicationStatus.APPROVED.responsibleRole());
        assertEquals("COMPLETED", ApplicationStatus.REJECTED.responsibleRole());
    }
}
