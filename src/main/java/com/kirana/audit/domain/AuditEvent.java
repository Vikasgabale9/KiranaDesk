package com.kirana.audit.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_events")
public class AuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "shop_id") private UUID shopId;
    @Column(name = "actor_user_id", nullable = false) private UUID actorUserId;
    @Column(nullable = false, length = 80) private String action;
    @Column(name = "entity_type", nullable = false, length = 60) private String entityType;
    @Column(name = "entity_id") private UUID entityId;
    @Column(length = 1000) private String details;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected AuditEvent() {}
    public AuditEvent(UUID shopId, UUID actorUserId, String action, String entityType, UUID entityId, String details) {
        this.shopId=shopId; this.actorUserId=actorUserId; this.action=action; this.entityType=entityType; this.entityId=entityId; this.details=details;
    }
    @PrePersist void onCreate() { createdAt=Instant.now(); }
    public UUID getId(){return id;} public UUID getShopId(){return shopId;} public UUID getActorUserId(){return actorUserId;}
    public String getAction(){return action;} public String getEntityType(){return entityType;} public UUID getEntityId(){return entityId;}
    public String getDetails(){return details;} public Instant getCreatedAt(){return createdAt;}
}
