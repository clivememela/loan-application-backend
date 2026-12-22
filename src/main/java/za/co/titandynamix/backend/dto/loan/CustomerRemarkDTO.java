package za.co.titandynamix.backend.dto.loan;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerRemarkDTO(
        @NotBlank(message = "Remark is required")
        @Size(max = MAX_REMARKS_LENGTH, message = "Remark must be 1000 characters or fewer")
        String remarks
) {
    public static final int MAX_REMARKS_LENGTH = 1000;
}
