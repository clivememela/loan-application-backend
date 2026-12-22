package za.co.titandynamix.backend.dto.loan;

import org.junit.jupiter.api.Test;
import za.co.titandynamix.backend.entity.LoanApplication;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import za.co.titandynamix.backend.enums.ApplicationStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoanResponseDTOTest {

    @Test
    void fromEntity_withNullCollectionsAndNoAssignedBanker_usesDefaults() {
        LoanApplication app = LoanApplication.builder()
                .applicationNumber("LN-1010")
                .customer(User.builder().fullName("Thabo Mokoena").email("thabo@test.com").role(Role.CUSTOMER).build())
                .status(ApplicationStatus.SUBMITTED)
                .existingLoans(null)
                .build();

        LoanResponseDTO response = LoanResponseDTO.fromEntity(app, null);

        assertEquals("Unassigned", response.assignedBankerName());
        assertEquals("Application submitted by Thabo Mokoena → Passed to BANKER", response.lastActionSummary());
        assertTrue(response.existingLoans().isEmpty());
        assertTrue(response.auditTrail().isEmpty());
        assertEquals(ApplicationStatus.SUBMITTED, response.status());
    }
}
