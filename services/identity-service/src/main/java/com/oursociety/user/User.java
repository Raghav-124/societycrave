package com.oursociety.user;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Identity-owned person record; external services hold its UUID rather than a database relationship. */
@Entity @Table(name="societycrave_users", uniqueConstraints=@UniqueConstraint(name="uk_sc_identity_user_provider_subject", columnNames={"provider","provider_subject"}))
public class User {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(nullable=false, length=32) private String provider;
    @Column(name="provider_subject", nullable=false) private String providerSubject;
    @Column(nullable=false, length=320) private String email;
    private String displayName;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=32) private Role role = Role.RESIDENT;
    @Enumerated(EnumType.STRING) @Column(name="avatar_preference", nullable=false, length=16) private AvatarPreference avatarPreference = AvatarPreference.AUTO;
    @Column(nullable=false) private Instant createdAt = Instant.now();
    @Column(nullable=false) private Instant updatedAt = Instant.now();
    protected User() {}
    public User(String provider, String providerSubject, String email, String displayName) {
        this.provider=provider;
        this.providerSubject=providerSubject;
        this.email=email;
        this.displayName=displayName;
    }
    public UUID getId(){return id;}
    public String getProvider(){return provider;}
    public String getEmail(){return email;}
    public String getDisplayName(){return displayName;}
    public Role getRole(){return role;}
    public AvatarPreference getAvatarPreference(){return avatarPreference;}
    public void updateProfile(String email, String displayName) {
        this.email = email;
        this.displayName = displayName;
        this.updatedAt = Instant.now();
    }
    public void setRole(Role role) {
        this.role = role;
        this.updatedAt = Instant.now();
    }
    public void setAvatarPreference(AvatarPreference avatarPreference) {
        this.avatarPreference = avatarPreference;
        this.updatedAt = Instant.now();
    }
    public enum AvatarPreference { AUTO, INITIALS }
    public enum Role { RESIDENT, ADMIN, MARKETPLACE_ADMIN }
}
