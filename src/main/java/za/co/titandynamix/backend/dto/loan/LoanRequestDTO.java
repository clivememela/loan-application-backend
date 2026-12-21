package za.co.titandynamix.backend.dto.loan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record LoanRequestDTO(
        @NotBlank(message = "ID or Passport number is required")
        String idNumber,

        @NotBlank(message = "Phone number is required")
        String phoneNumber,

        @NotBlank(message = "Employment status is required")
        String employmentStatus,

        @NotBlank(message = "Employer name is required")
        String employerName,

        @NotNull(message = "Monthly income is required")
        @DecimalMin(value = "1000.00", message = "Minimum monthly income is 1000.00")
        BigDecimal monthlyIncome,

        @NotBlank(message = "Loan type is required")
        String loanType,

        @NotNull(message = "Requested amount is required")
        @DecimalMin(value = "5000.00", message = "Minimum loan amount is 5000.00")
        BigDecimal requestedAmount,

        @NotNull(message = "Tenure in months is required")
        @Min(value = 6, message = "Minimum loan tenure is 6 months")
        Integer tenureMonths,

        @Valid
        List<ExistingLoanDTO> existingLoans
) {}
