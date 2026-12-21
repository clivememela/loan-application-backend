package za.co.titandynamix.backend.security;

import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    @Test
    void constructor_rejectsSigningSecretShorterThan256Bits() {
        assertThrows(WeakKeyException.class, () -> new JwtService("too-short", 86_400_000));
    }
}