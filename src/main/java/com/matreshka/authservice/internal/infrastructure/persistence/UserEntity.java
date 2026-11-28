package com.matreshka.authservice.internal.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

@Table(name = "users")
@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class UserEntity {

    @Id
    private String id;

    @Column(unique = true)
    private String email;

    private char[] password;

    private String name;

    private String phone;

    @Builder.Default
    private String description = "";

    @Builder.Default
    @Column(name = "email_verified", nullable = false)
    @ColumnDefault("false")
    private boolean emailVerified = false;

    @Builder.Default
    @Column(name = "phone_verified", nullable = false)
    @ColumnDefault("false")
    private boolean phoneVerified = false;

    @Builder.Default
    @Column(name = "is_verified", nullable = false)
    @ColumnDefault("false")
    private boolean verified = false;
}
