package tn.issat.medical.auth_service.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.issat.medical.auth_service.dto.*;
import tn.issat.medical.auth_service.exception.EmailAlreadyUsedException;
import tn.issat.medical.auth_service.exception.InvalidCredentialsException;
import tn.issat.medical.auth_service.exception.InvalidInviteCodeException;
import tn.issat.medical.auth_service.model.Role;
import tn.issat.medical.auth_service.model.User;
import tn.issat.medical.auth_service.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final long expirationMinutes;
    private final String doctorInviteCode;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${jwt.expiration-minutes}") long expirationMinutes,
            @Value("${doctor.invite-code}") String doctorInviteCode
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.expirationMinutes = expirationMinutes;
        this.doctorInviteCode = doctorInviteCode;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        return createUser(request.email(), request.password(), request.fullName(), Role.PATIENT);
    }

    @Transactional
    public UserResponse registerDoctor(DoctorRegisterRequest request) {
        byte[] provided = request.inviteCode().getBytes(StandardCharsets.UTF_8);
        byte[] expected = doctorInviteCode.getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(provided, expected)) {
            throw new InvalidInviteCodeException();
        }

        return createUser(request.email(), request.password(), request.fullName(), Role.MEDECIN);
    }

    private UserResponse createUser(String rawEmail, String rawPassword, String rawFullName, Role role) {
        String normalizedEmail = rawEmail.trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyUsedException(normalizedEmail);
        }

        User user = new User(
                normalizedEmail,
                passwordEncoder.encode(rawPassword),
                rawFullName.trim(),
                role
        );

        User savedUser = userRepository.save(user);
        return UserResponse.fromEntity(savedUser);
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        String token = jwtService.generateToken(user);
        long expiresInSeconds = expirationMinutes * 60;

        return new LoginResponse(token, expiresInSeconds);
    }
}
