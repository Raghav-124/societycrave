package com.oursociety.admin;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="societycrave_admin_action_audit",indexes=@Index(name="idx_sc_admin_audit_created",columnList="created_at"))
public class AdminActionAudit {
 @Id @GeneratedValue(strategy=GenerationType.UUID) @JdbcTypeCode(SqlTypes.CHAR) private UUID id;
 @JdbcTypeCode(SqlTypes.CHAR) @Column(name="actor_user_id",nullable=false,length=36) private UUID actorUserId;
 @Column(nullable=false,length=64) private String action;
 @Column(name="target_type",nullable=false,length=64) private String targetType;
 @Column(name="target_id",nullable=false,length=64) private String targetId;
 @Column(nullable=false,length=1000) private String detail;
 @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected AdminActionAudit(){}
 public AdminActionAudit(UUID actor,String action,String type,String target,String detail){this.actorUserId=actor;this.action=action;this.targetType=type;this.targetId=target;this.detail=detail;}
 public UUID getId(){return id;} public UUID getActorUserId(){return actorUserId;} public String getAction(){return action;} public String getTargetType(){return targetType;} public String getTargetId(){return targetId;} public String getDetail(){return detail;} public Instant getCreatedAt(){return createdAt;}
}
