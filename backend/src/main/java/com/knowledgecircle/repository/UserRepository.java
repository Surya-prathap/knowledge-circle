package com.knowledgecircle.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.knowledgecircle.entity.User;

/**
 * Database access for users.
 * Spring Data JPA writes the queries from the method names.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
