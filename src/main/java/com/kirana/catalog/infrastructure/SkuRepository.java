package com.kirana.catalog.infrastructure;

import com.kirana.catalog.domain.CatalogStatus;
import com.kirana.catalog.domain.Sku;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkuRepository extends JpaRepository<Sku, UUID> {
    Optional<Sku> findByIdAndShopId(UUID id, UUID shopId);
    List<Sku> findAllByShopIdAndProductIdOrderBySkuCodeAsc(UUID shopId, UUID productId);
    Page<Sku> findAllByShopIdAndProductIdOrderBySkuCodeAsc(
            UUID shopId, UUID productId, Pageable pageable);
    Page<Sku> findAllByShopIdAndProductIdAndStatusOrderBySkuCodeAsc(
            UUID shopId, UUID productId, CatalogStatus status, Pageable pageable);
    boolean existsByShopIdAndSkuCodeIgnoreCase(UUID shopId, String skuCode);
}
