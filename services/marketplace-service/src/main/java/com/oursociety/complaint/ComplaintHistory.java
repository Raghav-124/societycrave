package com.oursociety.complaint;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "societycrave_complaint_history", indexes = @Index(name = "idx_sc_complaint_history", columnList = "complaint_id,created_at"))
public class ComplaintHistory {
    @Id @GeneratedValue(strategy = GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR) private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "complaint_id", nullable = false)
    private Complaint complaint;
    @JdbcTypeCode(SqlTypes.CHAR) @Column(name = "actor_user_id", nullable = false, length = 36) private UUID actorUserId;
    @Column(name = "from_status", length = 32) private String fromStatus;
    @Column(name = "to_status", nullable = false, length = 32) private String toStatus;
    @Column(nullable = false, length = 4000) private String note;
    @Column(nullable = false) private Instant createdAt = Instant.now();
    protected ComplaintHistory() {}
    public ComplaintHistory(Complaint complaint, UUID actor, String fromStatus, String toStatus, String note) {
        this.complaint = complaint; this.actorUserId = actor; this.fromStatus = fromStatus;
        this.toStatus = toStatus; this.note = note;
    }
    public UUID getId() { return id; }
    public UUID getComplaintId() { return complaint.getId(); }
    public UUID getActorUserId() { return actorUserId; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
