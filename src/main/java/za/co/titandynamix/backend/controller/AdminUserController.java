package za.co.titandynamix.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import za.co.titandynamix.backend.dto.admin.UserRequestDTO;
import za.co.titandynamix.backend.dto.admin.UserResponseDTO;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import za.co.titandynamix.backend.repository.UserRepository;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_USER')")
public class AdminUserController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @GetMapping
    public List<UserResponseDTO> listUsers() {
        return userRepository.findAll().stream()
                .filter(user -> user.getRole() != Role.SUPER_USER)
                .map(UserResponseDTO::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponseDTO createUser(@Valid @RequestBody UserRequestDTO request) {
        if (request.role() == null || request.role() == Role.SUPER_USER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be CUSTOMER or BANKER");
        }
        if (request.password() == null || request.password().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }

        User user = User.builder()
                .fullName(request.fullName())
                .email(request.email().trim().toLowerCase())
                .password(passwordEncoder.encode(request.password()))
                .role(request.role())
                .build();
        return UserResponseDTO.from(userRepository.save(user));
    }

    @PutMapping("/{id}")
    public UserResponseDTO updateUser(@PathVariable Long id, @Valid @RequestBody UserRequestDTO request) {
        if (request.role() == null || request.role() == Role.SUPER_USER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role must be CUSTOMER or BANKER");
        }
        if (request.password() != null && !request.password().isBlank() && request.password().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters");
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (user.getRole() == Role.SUPER_USER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Super-user accounts cannot be modified here");
        }
        userRepository.findByEmail(request.email().trim().toLowerCase())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
                });

        user.setFullName(request.fullName());
        user.setEmail(request.email().trim().toLowerCase());
        if (user.getRole() != Role.SUPER_USER) {
            user.setRole(request.role());
        }
        if (request.password() != null && !request.password().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.password()));
        }
        return UserResponseDTO.from(userRepository.save(user));
    }
}
