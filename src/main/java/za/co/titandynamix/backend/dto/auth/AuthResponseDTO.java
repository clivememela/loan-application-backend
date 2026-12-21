package za.co.titandynamix.backend.dto.auth;

public record AuthResponseDTO(
        String token,
        String email,
        String fullName,
        String role
) {}