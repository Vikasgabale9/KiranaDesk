package com.kirana.catalog.application;

import com.kirana.audit.application.AuditService;
import com.kirana.catalog.domain.CatalogStatus;
import com.kirana.catalog.infrastructure.*;
import com.kirana.common.exception.ConflictException;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.common.security.ShopScopeGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTests {
    @Mock ProductCategoryRepository categoryRepository;
    @Mock ProductRepository productRepository;
    @Mock SkuRepository skuRepository;
    @Mock SkuBarcodeRepository barcodeRepository;
    @Mock SkuUnitConversionRepository conversionRepository;
    @Mock SkuPriceHistoryRepository priceHistoryRepository;
    @Mock AuditService auditService;

    private CatalogService service;
    private UUID shopId;

    @BeforeEach
    void setUp() {
        shopId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        KiranaPrincipal principal = new KiranaPrincipal(
                userId, shopId, java.util.Set.of("OWNER")
        );
        var authentication = new UsernamePasswordAuthenticationToken(
                principal, "token", List.of(new SimpleGrantedAuthority("ROLE_OWNER"))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);

        service = new CatalogService(
                categoryRepository, productRepository, skuRepository,
                barcodeRepository, conversionRepository, priceHistoryRepository,
                new ShopScopeGuard(), auditService
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void duplicateActiveCategoryIsRejectedBeforeInsert() {
        when(categoryRepository.existsByShopIdAndNameIgnoreCaseAndStatus(
                shopId, "Grocery", CatalogStatus.ACTIVE)).thenReturn(true);

        assertThatThrownBy(() -> service.createCategory(
                UUID.randomUUID(),
                new com.kirana.catalog.api.CatalogRequests.CategoryRequest("Grocery", null)
        )).isInstanceOf(ConflictException.class)
          .hasMessageContaining("already exists");

        verify(categoryRepository, never()).save(any());
    }
}
