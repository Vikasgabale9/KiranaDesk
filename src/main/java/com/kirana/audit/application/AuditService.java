package com.kirana.audit.application;

import com.kirana.audit.domain.AuditEvent;
import com.kirana.audit.infrastructure.AuditEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class AuditService {
    private final AuditEventRepository repository;
    public AuditService(AuditEventRepository repository) { this.repository = repository; }
    public void record(UUID shopId, UUID actorId, String action, String entityType, UUID entityId, String details) {
        repository.save(new AuditEvent(shopId, actorId, action, entityType, entityId, details));
    }
    public Page<AuditEvent> history(UUID shopId, Pageable pageable) {
        return repository.findAllByShopIdOrderByCreatedAtDesc(shopId, pageable);
    }
}
