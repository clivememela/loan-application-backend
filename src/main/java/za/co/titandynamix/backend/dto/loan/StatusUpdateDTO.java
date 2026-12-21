package za.co.titandynamix.backend.dto.loan;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import za.co.titandynamix.backend.enums.ApplicationStatus;

public record StatusUpdateDTO(
        @NotNull(message = "Target application status is required")
        ApplicationStatus status,

        @NotBlank(message = "Banker remarks are required for audit trail")
        String remarks
) {}

