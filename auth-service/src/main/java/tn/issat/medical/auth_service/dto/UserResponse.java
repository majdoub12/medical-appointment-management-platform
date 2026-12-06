package tn.issat.medical.auth_service.dto;

import tn.issat.medical.auth_service.model.Role;
import tn.issat.medical.auth_service.model.User;

import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String fullName,
        Role role
) {
    public static UserResponse fromEntity(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole()
        );
    }
}
