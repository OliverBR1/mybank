package com.techoliver.users.adapters.out.persistence;

import com.techoliver.users.domain.Cpf;
import com.techoliver.users.domain.Email;
import com.techoliver.users.domain.FullName;
import com.techoliver.users.domain.User;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "users")
class UserEntity {

    @Id
    private UUID id;
    private String name;
    private String email;
    private String document;
    private LocalDate birthDate;

    protected UserEntity() {
        // Required by JPA
    }

    UserEntity(User user) {
        this.id = user.id();
        this.name = user.name().value();
        this.email = user.email().value();
        this.document = user.document().value();
        this.birthDate = user.birthDate();
    }

    User toDomain() {
        return new User(id, new FullName(name), new Email(email), new Cpf(document), birthDate);
    }
}
