package za.co.titandynamix.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import za.co.titandynamix.backend.config.SecurityConfig;
import za.co.titandynamix.backend.entity.Role;
import za.co.titandynamix.backend.entity.User;
import za.co.titandynamix.backend.exception.GlobalExceptionHandler;
import za.co.titandynamix.backend.repository.UserRepository;
import za.co.titandynamix.backend.security.CustomUserDetailsService;
import za.co.titandynamix.backend.security.JwtService;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @Test
    void register_withBankerRoleRequested_createsCustomerAccount() throws Exception {
        UserDetails userDetails = org.springframework.security.core.userdetails.User
                .withUsername("client@example.com")
                .password("encoded-password")
                .authorities("ROLE_CUSTOMER")
                .build();

        when(userRepository.existsByEmail("client@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userDetailsService.loadUserByUsername("client@example.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails, "CUSTOMER")).thenReturn("test-token");

        mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "fullName": "Test Customer",
                                          "email": "client@example.com",
                                          "password": "password123",
                                          "role": "BANKER"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));

        verify(userRepository).save(org.mockito.ArgumentMatchers.argThat(user -> user.getRole() == Role.CUSTOMER));
    }

    @Test
    void register_withExistingEmail_returns409Conflict() throws Exception {
        when(userRepository.existsByEmail("client@example.com")).thenReturn(true);

        mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "fullName": "Test Customer",
                                          "email": "client@example.com",
                                          "password": "password123"
                                        }
                                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Email is already registered"));

        verify(userRepository, org.mockito.Mockito.never()).save(any(User.class));
    }

    @Test
    void register_withInvalidPayload_returns400ValidationProblemDetail() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "fullName": "",
                                          "email": "not-an-email",
                                          "password": "123"
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void login_withValidCredentials_returnsToken() throws Exception {
        User banker = User.builder()
                .fullName("Sarah Khumalo")
                .email("banker@example.com")
                .password("encoded")
                .role(Role.BANKER)
                .build();
        UserDetails userDetails = org.springframework.security.core.userdetails.User
                .withUsername("banker@example.com")
                .password("encoded")
                .authorities("ROLE_BANKER")
                .build();

        when(userRepository.findByEmail("banker@example.com")).thenReturn(Optional.of(banker));
        when(userDetailsService.loadUserByUsername("banker@example.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails, "BANKER")).thenReturn("banker-token");

        mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "banker@example.com",
                                          "password": "password123"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("banker-token"))
                .andExpect(jsonPath("$.email").value("banker@example.com"))
                .andExpect(jsonPath("$.fullName").value("Sarah Khumalo"))
                .andExpect(jsonPath("$.role").value("BANKER"));

        verify(authenticationManager).authenticate(any());
    }

    @Test
    void login_withBadCredentials_returns401() throws Exception {
        org.mockito.Mockito.doThrow(new BadCredentialsException("Invalid credentials"))
                .when(authenticationManager).authenticate(any());

        mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "banker@example.com",
                                          "password": "wrong-password"
                                        }
                                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Authentication Failed"));
    }

    @Test
    void login_whenUserMissingAfterAuthentication_returns401() throws Exception {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "email": "ghost@example.com",
                                          "password": "password123"
                                        }
                                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid credentials"));
    }
}