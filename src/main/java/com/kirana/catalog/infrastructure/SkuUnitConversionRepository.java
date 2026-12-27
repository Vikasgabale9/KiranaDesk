package com.kirana.catalog.infrastructure;

import com.kirana.catalog.domain.SkuUnitConversion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkuUnitConversionRepository extends JpaRepository<SkuUnitConversion, UUID> {
    List<SkuUnitConversion> findAllByShopIdAndSkuIdAndActiveTrueOrderByDefaultUnitDescUnitCodeAsc(
            UUID shopId, UUID skuId);
    Optional<SkuUnitConversion> findByIdAndShopIdAndSkuIdAndActiveTrue(
            UUID id, UUID shopId, UUID skuId);
    boolean existsByShopIdAndSkuIdAndUnitCodeAndActiveTrue(
            UUID shopId, UUID skuId, String unitCode);
}
