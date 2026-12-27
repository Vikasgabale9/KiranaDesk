package com.kirana.catalog.infrastructure;

import com.kirana.catalog.domain.CatalogStatus;
import com.kirana.catalog.domain.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {
    Optional<Product> findByIdAndShopId(UUID id, UUID shopId);

    @Query(
        value = """
            select distinct p from Product p
            where p.shopId = :shopId
              and (:categoryId is null or p.categoryId = :categoryId)
              and (:includeArchived = true or p.status = :activeStatus)
              and (
                    :term = ''
                    or lower(p.name) like lower(concat('%', :term, '%'))
                    or lower(coalesce(p.brand, '')) like lower(concat('%', :term, '%'))
                    or exists (
                        select s.id from Sku s
                        where s.shopId = :shopId and s.productId = p.id
                          and (:includeArchived = true or s.status = :activeStatus)
                          and (lower(s.skuCode) like lower(concat('%', :term, '%'))
                               or lower(s.displayName) like lower(concat('%', :term, '%')))
                    )
                    or exists (
                        select b.id from SkuBarcode b
                        where b.shopId = :shopId and b.active = true
                          and lower(b.barcode) like lower(concat('%', :term, '%'))
                          and b.skuId in (
                              select s2.id from Sku s2
                              where s2.shopId = :shopId and s2.productId = p.id
                          )
                    )
              )
            """,
        countQuery = """
            select count(distinct p.id) from Product p
            where p.shopId = :shopId
              and (:categoryId is null or p.categoryId = :categoryId)
              and (:includeArchived = true or p.status = :activeStatus)
              and (
                    :term = ''
                    or lower(p.name) like lower(concat('%', :term, '%'))
                    or lower(coalesce(p.brand, '')) like lower(concat('%', :term, '%'))
                    or exists (
                        select s.id from Sku s
                        where s.shopId = :shopId and s.productId = p.id
                          and (:includeArchived = true or s.status = :activeStatus)
                          and (lower(s.skuCode) like lower(concat('%', :term, '%'))
                               or lower(s.displayName) like lower(concat('%', :term, '%')))
                    )
                    or exists (
                        select b.id from SkuBarcode b
                        where b.shopId = :shopId and b.active = true
                          and lower(b.barcode) like lower(concat('%', :term, '%'))
                          and b.skuId in (
                              select s2.id from Sku s2
                              where s2.shopId = :shopId and s2.productId = p.id
                          )
                    )
              )
            """
    )
    Page<Product> searchCatalog(
            @Param("shopId") UUID shopId,
            @Param("categoryId") UUID categoryId,
            @Param("includeArchived") boolean includeArchived,
            @Param("activeStatus") CatalogStatus activeStatus,
            @Param("term") String term,
            Pageable pageable
    );
}
