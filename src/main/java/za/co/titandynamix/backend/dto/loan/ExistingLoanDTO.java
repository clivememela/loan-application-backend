package za.co.titandynamix.backend.dto.loan;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import za.co.titandynamix.backend.entity.ExistingLoan;

import java.math.BigDecimal;

public record ExistingLoanDTO(
        Long id,

        @NotBlank(message = "Lender name is required")
        String lenderName,

        @NotBlank(message = "Existing loan type is required")
        String loanType,

        @NotNull(message = "Outstanding balance is required")
        @DecimalMin(value = "0.00", message = "Outstanding balance cannot be negative")
        BigDecimal outstandingBalance,

        @NotNull(message = "Monthly installment is required")
        @DecimalMin(value = "0.00", message = "Monthly installment cannot be negative")
        BigDecimal monthlyInstallment
) {
    public static ExistingLoanDTO fromEntity(ExistingLoan entity) {
        return new ExistingLoanDTO(
                entity.getId(),
                entity.getLenderName(),
                entity.getLoanType(),
                entity.getOutstandingBalance(),
                entity.getMonthlyInstallment()
        );
    }
}
