package za.co.titandynamix.backend.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "a-very-long-and-secure-jwt-signing-secret-key-for-tests-1234567890";
    private static final long EXPIRATION_MS = 86_400_000L;

    private final JwtService jwtService = new JwtService(SECRET, EXPIRATION_MS);

    private final UserDetails userDetails = org.springframework.security.core.userdetails.User
            .withUsername("client@example.com")
            .password("encoded-password")
            .authorities("ROLE_CUSTOMER")
            .build();

    @Test
    void constructor_rejectsSigningSecretShorterThan256Bits() {
        assertThrows(WeakKeyException.class, () -> new JwtService("too-short", EXPIRATION_MS));
    }

    @Test
    void constructor_rejectsBlankSecretAndNonPositiveExpiration() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService(null, EXPIRATION_MS));
        assertThrows(IllegalArgumentException.class, () -> new JwtService("   ", EXPIRATION_MS));
        assertThrows(IllegalArgumentException.class, () -> new JwtService(SECRET, 0L));
        assertThrows(IllegalArgumentException.class, () -> new JwtService(SECRET, -1L));
    }

    @Test
    void generateToken_extractsUsernameAndIsValidForMatchingUser() {
        String token = jwtService.generateToken(userDetails, "CUSTOMER");

        assertEquals("client@example.com", jwtService.extractUsername(token));
        assertTrue(jwtService.isTokenValid(token, userDetails));
    }

    @Test
    void isTokenValid_returnsFalseForDifferentUserMissingSubjectAndExpiredToken() {
        UserDetails otherUser = org.springframework.security.core.userdetails.User
                .withUsername("other@example.com")
                .password("encoded-password")
                .authorities("ROLE_CUSTOMER")
                .build();
        String token = jwtService.generateToken(userDetails, "CUSTOMER");

        assertFalse(jwtService.isTokenValid(token, otherUser));

        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String tokenWithoutSubject = Jwts.builder()
                .claim("role", "CUSTOMER")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + EXPIRATION_MS))
                .signWith(key)
                .compact();
        assertNull(jwtService.extractUsername(tokenWithoutSubject));
        assertFalse(jwtService.isTokenValid(tokenWithoutSubject, userDetails));

        String expiredToken = Jwts.builder()
                .subject("client@example.com")
                .claim("role", "CUSTOMER")
                .issuedAt(new Date(System.currentTimeMillis() - 10_000))
                .expiration(new Date(System.currentTimeMillis() - 1_000))
                .signWith(key)
                .compact();
        assertFalse(jwtService.isTokenValid(expiredToken, userDetails));
    }
}
