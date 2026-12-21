package za.co.titandynamix.backend.dto.loan;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerRemarkDTO(
        @NotBlank(message = "Remark is required")
        @Size(max = 1000, message = "Remark must be 1000 characters or fewer")
        String remarks
) {}
