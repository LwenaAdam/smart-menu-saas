package com.smartmenu.repository;

import com.smartmenu.model.User;
import com.smartmenu.model.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * User Repository - Database access for User entity
 *
 * JpaRepository provides CRUD methods automatically:
 *  - save()
 *  - findById()
 *  - findAll()
 *  - deleteById()
 *  - etc.
 *
 * You can also define custom query methods by following naming conventions
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    
    /**
     * Find user by username (for login)
     * Spring auto-implements this based on method name!
     */
    Optional<User> findByUsername(String username);
    
    /**
     * Find user by email (alternative login method)
     */
    Optional<User> findByEmail(String email);
    
    /**
     * Check if username already exists (for registration)
     */
    boolean existsByUsername(String username);
    
    /**
     * Check if email already exists (for registration)
     */
    boolean existsByEmail(String email);

    // Platform owner analytics queries
    long countByRole(UserRole role);

    long countByRoleAndActiveTrue(UserRole role);

    long countByRoleAndCreatedAtAfter(UserRole role, LocalDateTime date);

    List<User> findByRoleOrderByCreatedAtDesc(UserRole role);

    List<User> findByRoleAndCreatedAtBetweenOrderByCreatedAtAsc(UserRole role, LocalDateTime start, LocalDateTime end);
}
