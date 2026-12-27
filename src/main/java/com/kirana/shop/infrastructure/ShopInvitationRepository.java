package com.kirana.shop.infrastructure;

import com.kirana.shop.domain.InvitationStatus;
import com.kirana.shop.domain.ShopInvitation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopInvitationRepository extends JpaRepository<ShopInvitation, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ShopInvitation> findByTokenHash(String tokenHash);
    @EntityGraph(attributePaths={"shop","invitedBy"})
    List<ShopInvitation> findAllByShop_IdOrderByCreatedAtDesc(UUID shopId);
    @EntityGraph(attributePaths={"shop"})
    List<ShopInvitation> findAllByShop_IdAndStatus(UUID shopId, InvitationStatus status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ShopInvitation> findByIdAndShop_Id(UUID id, UUID shopId);
}
