package za.co.titandynamix.backend.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import za.co.titandynamix.backend.repository.UserRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomUserDetailsService userDetailsService;

    @Test
    void loadUserByUsername_returnsUserDetailsWithRoleAuthority() {
        when(userRepository.findByEmail("client@example.com")).thenReturn(Optional.of(
                User.builder()
                        .email("client@example.com")
                        .password("encoded-password")
                        .role(Role.CUSTOMER)
                        .build()));

        UserDetails details = userDetailsService.loadUserByUsername("client@example.com");

        assertEquals("client@example.com", details.getUsername());
        assertEquals("encoded-password", details.getPassword());
        assertEquals(1, details.getAuthorities().size());
        GrantedAuthority authority = details.getAuthorities().iterator().next();
        assertEquals(Role.CUSTOMER.getAuthority(), authority.getAuthority());
    }

    @Test
    void loadUserByUsername_whenMissing_throwsUsernameNotFoundException() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("missing@example.com"));
    }
}
