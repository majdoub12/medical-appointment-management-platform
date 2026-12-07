package tn.issat.medical.calendrier_service.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

public class InternalKeyFilter extends OncePerRequestFilter {

    private static final String HEADER_NAME = "X-Internal-Key";
    private final byte[] expectedKeyBytes;

    public InternalKeyFilter(String expectedKey) {
        this.expectedKeyBytes = expectedKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/internal/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String providedKey = request.getHeader(HEADER_NAME);
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (providedKey != null && authHeader != null && !authHeader.isBlank()) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Internal key cannot be combined with a user token");
            return;
        }

        if (providedKey != null) {
            byte[] providedBytes = providedKey.getBytes(StandardCharsets.UTF_8);
            if (MessageDigest.isEqual(providedBytes, expectedKeyBytes)) {
                var auth = new UsernamePasswordAuthenticationToken(
                        "internal",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_INTERNAL"))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }

        filterChain.doFilter(request, response);
    }
}
