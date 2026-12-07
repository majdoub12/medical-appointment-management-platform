package tn.issat.medical.rendez_vous_service.support;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Builds REAL signed tokens (and deliberately broken ones) for security tests.
 * TEST VALUES ONLY: never use the real JWT_SECRET here.
 */
public final class TestJwt {

    /** Must equal the jwt.secret test property of the service under test (41 bytes once decoded). */
    public static final String SECRET_BASE64 = "dGVzdC1zZWNyZXQta2V5LXRoYXQtaXMtYXQtbGVhc3QtMzItYnl0ZXM=";

    private static final String OTHER_SECRET_BASE64 = Base64.getEncoder()
            .encodeToString("a-completely-different-secret-key-32b!".getBytes(StandardCharsets.UTF_8));

    private static final UUID DEFAULT_SUB = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String DEFAULT_EMAIL = "user@example.test";
    private static final String DEFAULT_NAME = "Test User";

    private TestJwt() {
    }

    /** A valid token for the default test identity. */
    public static String valid(String role) {
        return valid(DEFAULT_SUB, DEFAULT_EMAIL, DEFAULT_NAME, role);
    }

    public static String valid(UUID sub, String email, String name, String role) {
        Instant now = Instant.now();
        return sign(SECRET_BASE64, claims(sub, email, name, role, now, now.plus(Duration.ofHours(1))).build());
    }

    /** Expired 5 minutes ago: well beyond the 60 s clock skew that Spring tolerates. */
    public static String expired(String role) {
        Instant now = Instant.now();
        return sign(SECRET_BASE64, claims(DEFAULT_SUB, DEFAULT_EMAIL, DEFAULT_NAME, role,
                now.minus(Duration.ofMinutes(10)), now.minus(Duration.ofMinutes(5))).build());
    }

    public static String notYetValid(String role) {
        Instant now = Instant.now();
        return sign(SECRET_BASE64, claims(DEFAULT_SUB, DEFAULT_EMAIL, DEFAULT_NAME, role,
                now, now.plus(Duration.ofHours(1)))
                .notBefore(now.plus(Duration.ofMinutes(10)))
                .build());
    }

    public static String signedWithWrongSecret(String role) {
        Instant now = Instant.now();
        return sign(OTHER_SECRET_BASE64, claims(DEFAULT_SUB, DEFAULT_EMAIL, DEFAULT_NAME, role,
                now, now.plus(Duration.ofHours(1))).build());
    }

    /** Valid signature, but no "role" claim at all. */
    public static String withoutRole() {
        return valid(null);
    }

    /** Privilege escalation attempt: forged payload, ORIGINAL signature. */
    public static String tamperedRole(String originalRole, String forgedRole) {
        String[] parts = valid(originalRole).split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String forged = payload.replace("\"" + originalRole + "\"", "\"" + forgedRole + "\"");
        if (forged.equals(payload)) {
            throw new IllegalStateException("Role not found in payload: the test helper is broken");
        }
        return parts[0] + "." + b64(forged) + "." + parts[2];
    }

    /** Classic attack: header {"alg":"none"} and an empty signature. */
    public static String algNone(String role) {
        long exp = Instant.now().plus(Duration.ofHours(1)).getEpochSecond();
        String header = b64("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = b64("{\"sub\":\"" + DEFAULT_SUB + "\",\"email\":\"" + DEFAULT_EMAIL
                + "\",\"name\":\"" + DEFAULT_NAME + "\",\"role\":\"" + role + "\",\"exp\":" + exp + "}");
        return header + "." + payload + ".";
    }

    /** One broken token per attack category (label -> token). All must be answered with 401. */
    public static Map<String, String> invalidTokens(String role) {
        Map<String, String> tokens = new LinkedHashMap<>();
        tokens.put("garbage", "abc");
        tokens.put("expired", expired(role));
        tokens.put("not yet valid", notYetValid(role));
        tokens.put("wrong secret", signedWithWrongSecret(role));
        tokens.put("tampered role", tamperedRole(role, "MEDECIN".equals(role) ? "PATIENT" : "MEDECIN"));
        tokens.put("alg none", algNone(role));
        return tokens;
    }

    private static JwtClaimsSet.Builder claims(UUID sub, String email, String name, String role,
                                               Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .subject(sub.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("email", email)
                .claim("name", name);
        if (role != null) {
            builder.claim("role", role);
        }
        return builder;
    }

    private static String sign(String secretBase64, JwtClaimsSet claims) {
        SecretKey key = new SecretKeySpec(Base64.getDecoder().decode(secretBase64), "HmacSHA256");
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static String b64(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}