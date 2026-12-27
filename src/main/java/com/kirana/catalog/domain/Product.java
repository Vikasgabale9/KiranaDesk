package com.kirana.catalog.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 120)
    private String brand;

    @Column(length = 1000)
    private String description;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CatalogStatus status = CatalogStatus.ACTIVE;

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Product() {}

    public Product(UUID shopId, UUID actorId, UUID categoryId, String name,
                   String brand, String description, String imageUrl) {
        this.shopId = shopId;
        this.createdByUserId = actorId;
        update(categoryId, name, brand, description, imageUrl);
    }

    public void update(UUID categoryId, String name, String brand,
                       String description, String imageUrl) {
        if (name == null || name.isBlank() || name.trim().length() > 160) {
            throw new IllegalArgumentException("Product name is required and must not exceed 160 characters.");
        }
        this.categoryId = categoryId;
        this.name = name.trim();
        this.brand = normalize(brand);
        this.description = normalize(description);
        this.imageUrl = normalize(imageUrl);
        if (this.brand != null && this.brand.length() > 120) {
            throw new IllegalArgumentException("Brand must not exceed 120 characters.");
        }
        if (this.description != null && this.description.length() > 1000) {
            throw new IllegalArgumentException("Description must not exceed 1000 characters.");
        }
        if (this.imageUrl != null && this.imageUrl.length() > 1000) {
            throw new IllegalArgumentException("Image URL must not exceed 1000 characters.");
        }
    }

    public void archive() { this.status = CatalogStatus.ARCHIVED; }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID getId() { return id; }
    public UUID getShopId() { return shopId; }
    public UUID getCategoryId() { return categoryId; }
    public String getName() { return name; }
    public String getBrand() { return brand; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }
    public CatalogStatus getStatus() { return status; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
