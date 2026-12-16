package com.buckme.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

    @Id
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Column(name = "buck_tag", nullable = false, unique = true, length = 40)
    private String buckTag;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "avatar_color", nullable = false, length = 32)
    private String avatarColor;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected User() {
    }

    public User(UUID id, String fullName, String email, String buckTag, String passwordHash, String avatarColor, Instant createdAt) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.buckTag = buckTag;
        this.passwordHash = passwordHash;
        this.avatarColor = avatarColor;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getBuckTag() { return buckTag; }
    public String getPasswordHash() { return passwordHash; }
    public String getAvatarColor() { return avatarColor; }
    public Instant getCreatedAt() { return createdAt; }
}
