package com.kirana.catalog.infrastructure;

import com.kirana.catalog.domain.SkuBarcode;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkuBarcodeRepository extends JpaRepository<SkuBarcode, UUID> {
    List<SkuBarcode> findAllByShopIdAndSkuIdAndActiveTrueOrderByPrimaryDescBarcodeAsc(
            UUID shopId, UUID skuId);
    Optional<SkuBarcode> findByIdAndShopIdAndSkuId(UUID id, UUID shopId, UUID skuId);
    Optional<SkuBarcode> findByShopIdAndBarcodeAndActiveTrue(UUID shopId, String barcode);
    List<SkuBarcode> findAllByShopIdAndBarcodeContainingIgnoreCaseAndActiveTrue(
            UUID shopId, String term);
    boolean existsByShopIdAndBarcodeAndActiveTrue(UUID shopId, String barcode);
    Optional<SkuBarcode> findFirstByShopIdAndSkuIdAndPrimaryTrueAndActiveTrue(
            UUID shopId, UUID skuId);
}
