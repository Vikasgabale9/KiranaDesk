package com.kirana.shop.infrastructure;

import com.kirana.shop.domain.MembershipStatus;
import com.kirana.shop.domain.ShopMembership;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopMembershipRepository extends JpaRepository<ShopMembership, UUID> {
    @EntityGraph(attributePaths = {"shop", "user"})
    List<ShopMembership> findAllByUser_IdAndStatusOrderByJoinedAtAsc(UUID userId, MembershipStatus status);

    @EntityGraph(attributePaths = {"shop", "user"})
    List<ShopMembership> findAllByShop_IdOrderByJoinedAtAsc(UUID shopId);

    @EntityGraph(attributePaths = {"shop", "user"})
    Optional<ShopMembership> findByShop_IdAndUser_Id(UUID shopId, UUID userId);

    @EntityGraph(attributePaths = {"shop", "user"})
    Optional<ShopMembership> findByShop_IdAndUser_IdAndStatus(UUID shopId, UUID userId, MembershipStatus status);

    @EntityGraph(attributePaths = {"shop", "user"})
    Optional<ShopMembership> findByIdAndShop_Id(UUID membershipId, UUID shopId);

    long countByShop_IdAndRoleAndStatus(UUID shopId, com.kirana.shop.domain.ShopRole role, MembershipStatus status);
}
