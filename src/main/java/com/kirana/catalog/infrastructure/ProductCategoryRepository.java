package com.kirana.catalog.infrastructure;

import com.kirana.catalog.domain.CatalogStatus;
import com.kirana.catalog.domain.ProductCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface ProductCategoryRepository extends JpaRepository<ProductCategory, UUID> {
    Page<ProductCategory> findAllByShopIdOrderByNameAsc(UUID shopId, Pageable pageable);
    Page<ProductCategory> findAllByShopIdAndStatusOrderByNameAsc(
            UUID shopId, CatalogStatus status, Pageable pageable);
    Optional<ProductCategory> findByIdAndShopId(UUID id, UUID shopId);
    boolean existsByShopIdAndNameIgnoreCaseAndStatus(UUID shopId, String name, CatalogStatus status);
}
