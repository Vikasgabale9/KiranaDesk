package com.kirana.catalog.infrastructure;

import com.kirana.catalog.domain.SkuPriceHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface SkuPriceHistoryRepository extends JpaRepository<SkuPriceHistory, UUID> {
    List<SkuPriceHistory> findAllByShopIdAndSkuIdOrderByEffectiveAtDesc(
            UUID shopId, UUID skuId);
}
