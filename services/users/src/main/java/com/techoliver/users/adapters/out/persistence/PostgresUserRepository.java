package com.techoliver.users.adapters.out.persistence;

import com.techoliver.users.application.port.out.UserRepository;
import com.techoliver.users.domain.Cpf;
import com.techoliver.users.domain.Email;
import com.techoliver.users.domain.User;
import com.techoliver.users.domain.UserAlreadyExistsException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class PostgresUserRepository implements UserRepository {

    private final UserJpaRepository users;

    PostgresUserRepository(UserJpaRepository users) {
        this.users = users;
    }

    @Override
    public boolean existsByEmailOrDocument(Email email, Cpf document) {
        return users.existsByEmailOrDocument(email.value(), document.value());
    }

    @Override
    public void save(User user) {
        try {
            users.saveAndFlush(new UserEntity(user));
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violation
                    && violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE) {
                throw new UserAlreadyExistsException();
            }
            throw e;
        }
    }

    @Override
    public Optional<User> findById(UUID id) {
        return users.findById(id).map(UserEntity::toDomain);
    }
}
