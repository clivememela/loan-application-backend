package za.co.titandynamix.backend.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoanApplicationTest {

    @Test
    void applicationNumber_isUniqueUuidAndIsNotRegeneratedOnPersist() {
        LoanApplication first = LoanApplication.builder().build();
        LoanApplication second = LoanApplication.builder().build();
        String firstApplicationNumber = first.getApplicationNumber();

        first.onCreate();

        assertTrue(firstApplicationNumber.matches("LN-[0-9a-fA-F-]{36}"));
        assertNotEquals(firstApplicationNumber, second.getApplicationNumber());
        assertEquals(firstApplicationNumber, first.getApplicationNumber());
    }
}