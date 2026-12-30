package com.techoliver.users.adapters.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

    boolean existsByEmailOrDocument(String email, String document);
}
