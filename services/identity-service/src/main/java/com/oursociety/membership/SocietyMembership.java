package com.oursociety.membership;

import com.oursociety.society.Society;
import com.oursociety.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/** Records the resident's self-declaration and active status for one society and unit. */
@Entity
@Table(
    name = "societycrave_memberships",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_sc_identity_membership_user_society",
        columnNames = {"user_id", "society_id"}
    )
)
public class SocietyMembership {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "user_id", nullable = false) private User user;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "society_id", nullable = false) private Society society;
    @Column(name = "unit_number", nullable = false, length = 128) private String unitNumber;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private Status status;
    @Column(name = "declaration_accepted_at", nullable = false) private Instant declarationAcceptedAt;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();

    protected SocietyMembership() {}

    public SocietyMembership(User user, Society society, String unitNumber) {
        this.user = user;
        this.society = society;
        this.unitNumber = unitNumber;
        this.status = Status.ACTIVE;
        this.declarationAcceptedAt = Instant.now();
    }

    public UUID getId(){return id;}
    public User getUser(){return user;}
    public String getUnitNumber(){return unitNumber;}
    public Status getStatus(){return status;}
    public Society getSociety(){return society;}
    public void setStatus(Status status){this.status = status; this.updatedAt = Instant.now();}
    public enum Status { PENDING, ACTIVE, REJECTED }
}
