package com.kirana.shop.infrastructure;

import com.kirana.shop.domain.Shop;
import com.kirana.shop.domain.ShopStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface ShopRepository extends JpaRepository<Shop, UUID> {
    Optional<Shop> findByIdAndStatus(UUID id, ShopStatus status);
}
