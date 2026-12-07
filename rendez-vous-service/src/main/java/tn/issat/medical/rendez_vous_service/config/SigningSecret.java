package tn.issat.medical.rendez_vous_service.config;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

/** Decodes the shared HS256 signing secret and refuses to start with a weak or malformed one. */
public final class SigningSecret {

    private static final int MIN_BYTES = 32; // 256 bits

    private SigningSecret() {
    }

    public static SecretKey hmacKey(String secretBase64) {
        if (secretBase64 == null || secretBase64.isBlank()) {
            throw new IllegalStateException("jwt.secret is missing");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(secretBase64);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("jwt.secret must be Base64-encoded");
        }
        if (bytes.length < MIN_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret must decode to at least " + MIN_BYTES + " bytes (256 bits), got " + bytes.length);
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}