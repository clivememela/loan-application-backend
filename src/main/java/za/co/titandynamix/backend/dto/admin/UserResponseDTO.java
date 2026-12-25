package za.co.titandynamix.backend.dto.admin;

import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;

public record UserResponseDTO(Long id, String fullName, String email, Role role) {
    public static UserResponseDTO from(User user) {
        return new UserResponseDTO(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }
}
