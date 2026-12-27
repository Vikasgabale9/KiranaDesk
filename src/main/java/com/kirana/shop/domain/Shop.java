package com.kirana.shop.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Entity
@Table(name = "shops")
public class Shop {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 15)
    private String phone;

    @Column(columnDefinition = "text")
    private String address;

    @Column(length = 15)
    private String gstin;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(nullable = false, length = 50)
    private String timezone = "Asia/Kolkata";

    @Column(name = "financial_year_start_month", nullable = false)
    private short financialYearStartMonth = 4;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShopStatus status = ShopStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Shop() {}

    public Shop(String name, String phone, String address, String gstin, String currency, String timezone, int financialYearStartMonth) {
        updateDetails(name, phone, address, gstin, currency, timezone, financialYearStartMonth);
        this.status = ShopStatus.ACTIVE;
    }

    @PrePersist
    void onCreate() { Instant now = Instant.now(); createdAt = now; updatedAt = now; }
    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public void updateDetails(String name, String phone, String address, String gstin, String currency, String timezone, int financialYearStartMonth) {
        if (name == null || name.isBlank() || name.trim().length() > 150) throw new IllegalArgumentException("Shop name is required and must be at most 150 characters");
        if (currency == null || !currency.matches("[A-Z]{3}")) throw new IllegalArgumentException("Currency must be a three-letter uppercase code");
        if (timezone == null || timezone.isBlank() || timezone.length() > 50) throw new IllegalArgumentException("Timezone is required");
        try { ZoneId.of(timezone); } catch (RuntimeException exception) { throw new IllegalArgumentException("Timezone must be a valid time-zone identifier"); }
        if (financialYearStartMonth < 1 || financialYearStartMonth > 12) throw new IllegalArgumentException("Financial year start month must be between 1 and 12");
        this.name = name.trim();
        this.phone = phone == null || phone.isBlank() ? null : phone.trim();
        this.address = address == null || address.isBlank() ? null : address.trim();
        this.gstin = gstin == null || gstin.isBlank() ? null : gstin.trim().toUpperCase();
        if (this.gstin != null && !this.gstin.matches("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]")) throw new IllegalArgumentException("GSTIN format is invalid");
        this.currency = currency;
        this.timezone = timezone;
        this.financialYearStartMonth = (short) financialYearStartMonth;
    }

    public void deactivate() { status = ShopStatus.INACTIVE; }
    public void activate() { status = ShopStatus.ACTIVE; }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getAddress() { return address; }
    public String getGstin() { return gstin; }
    public String getCurrency() { return currency; }
    public String getTimezone() { return timezone; }
    public short getFinancialYearStartMonth() { return financialYearStartMonth; }
    public ShopStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
