package tn.issat.medical.auth_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.issat.medical.auth_service.model.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
}
