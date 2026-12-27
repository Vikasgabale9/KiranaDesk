package com.kirana.config;

import com.kirana.analytics.application.FinancialReportService;
import com.kirana.catalog.api.CatalogRequests;
import com.kirana.catalog.api.CatalogResponses;
import com.kirana.catalog.application.CatalogService;
import com.kirana.catalog.domain.BarcodeType;
import com.kirana.common.security.KiranaPrincipal;
import com.kirana.customer.api.CustomerRequests;
import com.kirana.customer.api.CustomerResponses;
import com.kirana.customer.application.CustomerService;
import com.kirana.expense.api.ExpenseRequests;
import com.kirana.expense.api.ExpenseResponses;
import com.kirana.expense.application.ExpenseService;
import com.kirana.identity.api.IdentityRequests;
import com.kirana.identity.api.IdentityResponses;
import com.kirana.identity.application.AuthService;
import com.kirana.inventory.api.InventoryRequests;
import com.kirana.inventory.application.InventoryService;
import com.kirana.procurement.api.ProcurementRequests;
import com.kirana.procurement.api.ProcurementResponses;
import com.kirana.procurement.application.ProcurementService;
import com.kirana.sales.api.SalesRequests;
import com.kirana.sales.application.SalesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class LocalDataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(LocalDataInitializer.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal TARGET_MIN_NET_PROFIT = new BigDecimal("4500.00");

    private final JdbcTemplate jdbc;
    private final AuthService authService;
    private final CatalogService catalogService;
    private final InventoryService inventoryService;
    private final CustomerService customerService;
    private final ProcurementService procurementService;
    private final SalesService salesService;
    private final ExpenseService expenseService;
    private final FinancialReportService reportService;

    public LocalDataInitializer(
            JdbcTemplate jdbc,
            AuthService authService,
            CatalogService catalogService,
            InventoryService inventoryService,
            CustomerService customerService,
            ProcurementService procurementService,
            SalesService salesService,
            ExpenseService expenseService,
            FinancialReportService reportService
    ) {
        this.jdbc = jdbc;
        this.authService = authService;
        this.catalogService = catalogService;
        this.inventoryService = inventoryService;
        this.customerService = customerService;
        this.procurementService = procurementService;
        this.salesService = salesService;
        this.expenseService = expenseService;
        this.reportService = reportService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ShopActor actor = resolveOrCreateShopActor();
            if (actor == null) return;

            var principal = new KiranaPrincipal(actor.userId(), actor.shopId(), Set.of("OWNER"), false, actor.tokenVersion());
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_OWNER")))
            );
            try {
                seedDataset(actor.userId(), actor.shopId());
            } finally {
                SecurityContextHolder.clearContext();
            }
        } catch (Exception ex) {
            log.warn("Demo dataset initializer skipped or partially completed: {}", ex.getMessage());
        }
    }

    private ShopActor resolveOrCreateShopActor() {
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT su.shop_id, su.user_id, u.token_version
                FROM shop_users su
                JOIN shops s ON s.id = su.shop_id
                JOIN users u ON u.id = su.user_id
                WHERE s.status = 'ACTIVE' AND su.status = 'ACTIVE' AND u.status = 'ACTIVE' AND su.role = 'OWNER'
                ORDER BY s.created_at ASC, su.joined_at ASC
                LIMIT 1
                """);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.getFirst();
            return new ShopActor(
                    (UUID) row.get("shop_id"),
                    (UUID) row.get("user_id"),
                    ((Number) row.get("token_version")).intValue()
            );
        }

        IdentityResponses.AuthView created = authService.register(new IdentityRequests.RegisterRequest(
                "Vikas Kirana Owner",
                "owner@kiranadesk.local",
                "+919876543210",
                "Kirana@123456",
                "Vikas Kirana",
                "+919876543211",
                "Hyderabad"
        ));
        return new ShopActor(created.activeShop().id(), created.user().id(), 0);
    }

    private void seedDataset(UUID userId, UUID shopId) {
        Map<String, CatalogResponses.SkuView> skusByCode = seedCatalogAndOpeningStock(userId, shopId);
        Map<String, UUID> customersByName = seedCustomers(userId, shopId);
        Map<String, UUID> suppliersByName = seedSuppliers(userId, shopId);
        seedPurchaseInvoices(userId, shopId, suppliersByName, skusByCode);
        seedSalesInvoices(userId, shopId, customersByName, skusByCode);
        seedExpenses(userId, shopId);
        seedCashbookAccountsIfMissing(userId, shopId);
        seedProfitableDemoOrders(userId, shopId, customersByName, skusByCode);
        log.info("Dataset KD-DEMO-2026-12-B check completed for shop {} (skus={}, customers={}, suppliers={}).",
                shopId, skusByCode.size(), customersByName.size(), suppliersByName.size());
    }

    private Map<String, CatalogResponses.SkuView> seedCatalogAndOpeningStock(UUID userId, UUID shopId) {
        List<Map<String, Object>> existingCategories = jdbc.queryForList(
                "SELECT id, name FROM product_categories WHERE shop_id = ? AND status = 'ACTIVE'", shopId);

        record SkuSeed(
                String productName, String brand, String categoryHint, String description,
                String skuCode, String displayName, String baseUnit, String defaultUnit, String factor,
                String purchasePrice, String sellingPrice, String minSellingPrice, String gstRate,
                String barcode, String openingQty, String batchNo
        ) {}

        List<SkuSeed> seeds = List.of(
                new SkuSeed("Poha Thick", "Chitale", "Staples", "Thick flattened rice flakes.",
                        "POHA-THK-500G", "Poha Thick 500 g", "GRAM", "PACK", "500",
                        "24.00", "32.00", "29.00", "5", "KD26-B-71001", "48", "B26-POH-811"),
                new SkuSeed("Ragi Flour", "Annapurna", "Flour", "Finger millet flour.",
                        "RAGI-1KG", "Ragi Flour 1 kg", "GRAM", "KG", "1000",
                        "58.00", "75.00", "69.00", "5", "KD26-B-71002", "35", "B26-RAG-812"),
                new SkuSeed("Moong Whole", "Organic Tattva", "Pulses", "Whole green gram.",
                        "MOONG-W-1KG", "Whole Moong 1 kg", "GRAM", "KG", "1000",
                        "92.00", "112.00", "104.00", "5", "KD26-B-71003", "42", "B26-MOO-813"),
                new SkuSeed("Groundnut Oil", "Gulab", "Oil", "Filtered groundnut edible oil.",
                        "GNO-1LTR", "Groundnut Oil 1 litre", "ML", "LTR", "1000",
                        "142.00", "168.00", "158.00", "5", "KD26-B-71004", "28", "B26-GNO-814"),
                new SkuSeed("Jaggery Powder", "Dhampur", "Sugar", "Fine jaggery powder.",
                        "JAG-500G", "Jaggery Powder 500 g", "GRAM", "PACK", "500",
                        "34.00", "45.00", "41.00", "5", "KD26-B-71005", "55", "B26-JAG-815"),
                new SkuSeed("Red Chilli Powder", "Aachi", "Spices", "Ground red chilli powder.",
                        "CHILLI-200G", "Red Chilli Powder 200 g", "GRAM", "PACK", "200",
                        "39.00", "52.00", "48.00", "5", "KD26-B-71006", "64", "B26-CHI-816"),
                new SkuSeed("Roasted Chana", "Haldiram’s", "Snacks", "Salted roasted gram snack.",
                        "CHANA-250G", "Roasted Chana 250 g", "GRAM", "PACK", "250",
                        "27.00", "38.00", "35.00", "5", "KD26-B-71007", "72", "B26-CHA-817"),
                new SkuSeed("Instant Coffee", "Continental", "Beverages", "Instant coffee powder.",
                        "COFFEE-100G", "Instant Coffee 100 g", "GRAM", "PACK", "100",
                        "118.00", "145.00", "135.00", "18", "KD26-B-71008", "24", "B26-COF-818"),
                new SkuSeed("Herbal Bathing Soap", "Medimix", "Personal", "Herbal bathing soap bar.",
                        "SOAP-125G", "Herbal Soap 125 g", "GRAM", "PCS", "125",
                        "31.00", "42.00", "39.00", "18", "KD26-B-71009", "90", "B26-SOA-819"),
                new SkuSeed("Dishwash Liquid", "Vim", "Cleaning", "Concentrated dishwashing liquid.",
                        "DISH-500ML", "Dishwash Liquid 500 ml", "ML", "BOTTLE", "500",
                        "48.00", "65.00", "60.00", "18", "KD26-B-71010", "38", "B26-DIS-820")
        );

        Map<String, CatalogResponses.SkuView> result = new LinkedHashMap<>();
        for (SkuSeed s : seeds) {
            List<UUID> existingSku = jdbc.queryForList(
                    "SELECT id FROM skus WHERE shop_id = ? AND sku_code = ?", UUID.class, shopId, s.skuCode());
            if (!existingSku.isEmpty()) {
                result.put(s.skuCode(), catalogService.getSku(existingSku.getFirst()));
                continue;
            }

            UUID categoryId = findClosestCategoryId(existingCategories, s.categoryHint());
            CatalogResponses.ProductView product = catalogService.createProduct(userId, new CatalogRequests.ProductRequest(
                    categoryId, s.productName(), s.brand(), s.description(), null
            ));
            CatalogResponses.SkuView sku = catalogService.createSku(userId, product.id(), new CatalogRequests.CreateSkuRequest(
                    s.skuCode(), s.displayName(), s.baseUnit(), s.defaultUnit(), new BigDecimal(s.factor()),
                    new BigDecimal(s.purchasePrice()), new BigDecimal(s.sellingPrice()), new BigDecimal(s.minSellingPrice()),
                    null, new BigDecimal(s.gstRate()), true, s.barcode(), BarcodeType.INTERNAL
            ));

            BigDecimal factor = new BigDecimal(s.factor());
            BigDecimal baseQty = new BigDecimal(s.openingQty()).multiply(factor).setScale(6, RoundingMode.HALF_UP);
            BigDecimal baseUnitCost = new BigDecimal(s.purchasePrice()).divide(factor, 4, RoundingMode.HALF_UP);
            inventoryService.opening(userId, new InventoryRequests.OpeningStockRequest(
                    sku.id(), baseQty, baseUnitCost, null, LocalDate.of(2026, 12, 20),
                    s.batchNo(), "DEMO OPENING BALANCE — KD-DEMO-2026-12-B"
            ));
            result.put(s.skuCode(), sku);
        }
        return result;
    }

    private UUID findClosestCategoryId(List<Map<String, Object>> categories, String hint) {
        if (categories.isEmpty()) return null;
        String needle = hint.toLowerCase(Locale.ROOT);
        for (Map<String, Object> cat : categories) {
            String name = String.valueOf(cat.get("name")).toLowerCase(Locale.ROOT);
            if (name.contains(needle) || needle.contains(name)) {
                return (UUID) cat.get("id");
            }
        }
        return (UUID) categories.getFirst().get("id");
    }

    private Map<String, UUID> seedCustomers(UUID userId, UUID shopId) {
        String[][] rows = {
                {"Meera Kulkarni", "9000017201", "2500.00"},
                {"Nikhil Chavan", "9000017202", "4000.00"},
                {"Farah Khan", "9000017203", "3000.00"},
                {"Rohan Iyer", "9000017204", "5000.00"},
                {"Kavya Menon", "9000017205", "3500.00"},
                {"Imran Shaikh", "9000017206", "2000.00"},
                {"Divya Nair", "9000017207", "4500.00"},
                {"Manish Borkar", "9000017208", "3000.00"},
                {"Ayesha Mirza", "9000017209", "5500.00"},
                {"Tejas Desai", "9000017210", "2500.00"}
        };
        Map<String, UUID> byName = new LinkedHashMap<>();
        for (String[] row : rows) {
            List<UUID> existing = jdbc.queryForList(
                    "SELECT id FROM customers WHERE shop_id = ? AND phone = ? AND status = 'ACTIVE'", UUID.class, shopId, row[1]);
            if (!existing.isEmpty()) {
                byName.put(row[0], existing.getFirst());
                continue;
            }
            CustomerResponses.CustomerView c = customerService.create(userId, new CustomerRequests.CustomerRequest(
                    row[0], row[1], null, "Hyderabad", "KD-DEMO-2026-12-B", new BigDecimal(row[2])
            ));
            byName.put(row[0], c.id());
        }
        return byName;
    }

    private Map<String, UUID> seedSuppliers(UUID userId, UUID shopId) {
        String[][] rows = {
                {"Deccan Staples Depot", "9010028301", "Hyderabad"},
                {"Green Basket Wholesale", "9010028302", "Secunderabad"},
                {"Maruti Provision Supply", "9010028303", "Hyderabad"},
                {"Sai Krupa Foods", "9010028304", "LB Nagar"},
                {"Narmada Edible Distributors", "9010028305", "Hyderabad"},
                {"Kaveri Consumer Products", "9010028306", "Kukatpally"},
                {"Fresh Route Agencies", "9010028307", "Hyderabad"},
                {"Cityline FMCG Traders", "9010028308", "Begumpet"},
                {"Shree Ganesh Supply House", "9010028309", "Secunderabad"},
                {"Southern Retail Link", "9010028310", "Hyderabad"}
        };
        Map<String, UUID> byName = new LinkedHashMap<>();
        for (String[] row : rows) {
            List<UUID> existing = jdbc.queryForList(
                    "SELECT id FROM suppliers WHERE shop_id = ? AND phone = ? AND status = 'ACTIVE'", UUID.class, shopId, row[1]);
            if (!existing.isEmpty()) {
                byName.put(row[0], existing.getFirst());
                continue;
            }
            ProcurementResponses.SupplierView s = procurementService.createSupplier(userId, new ProcurementRequests.SupplierRequest(
                    row[0], null, row[1], null, row[2], null, "KD-DEMO-2026-12-B"
            ));
            byName.put(row[0], s.id());
        }
        return byName;
    }

    private void seedPurchaseInvoices(
            UUID userId,
            UUID shopId,
            Map<String, UUID> suppliersByName,
            Map<String, CatalogResponses.SkuView> skusByCode
    ) {
        record PiSeed(String supplier, String extRef, LocalDate date, String skuCode, String qty, String unitPrice, String paid) {}
        List<PiSeed> rows = List.of(
                new PiSeed("Deccan Staples Depot", "KD-PB-8101", LocalDate.of(2026, 12, 20), "POHA-THK-500G", "200", "24.00", "4800"),
                new PiSeed("Green Basket Wholesale", "KD-PB-8102", LocalDate.of(2026, 12, 20), "RAGI-1KG", "54.310345", "58.00", "2000"),
                new PiSeed("Maruti Provision Supply", "KD-PB-8103", LocalDate.of(2026, 12, 21), "MOONG-W-1KG", "60.869565", "92.00", "5600"),
                new PiSeed("Sai Krupa Foods", "KD-PB-8104", LocalDate.of(2026, 12, 21), "CHILLI-200G", "57.692308", "39.00", "0"),
                new PiSeed("Narmada Edible Distributors", "KD-PB-8105", LocalDate.of(2026, 12, 22), "GNO-1LTR", "28", "142.00", "3976"),
                new PiSeed("Kaveri Consumer Products", "KD-PB-8106", LocalDate.of(2026, 12, 23), "COFFEE-100G", "24.067797", "118.00", "1500"),
                new PiSeed("Fresh Route Agencies", "KD-PB-8107", LocalDate.of(2026, 12, 24), "DISH-500ML", "40", "48.00", "1920"),
                new PiSeed("Cityline FMCG Traders", "KD-PB-8108", LocalDate.of(2026, 12, 24), "SOAP-125G", "132.258065", "31.00", "0"),
                new PiSeed("Shree Ganesh Supply House", "KD-PB-8109", LocalDate.of(2026, 12, 25), "JAG-500G", "49.411765", "34.00", "1680"),
                new PiSeed("Southern Retail Link", "KD-PB-8110", LocalDate.of(2026, 12, 26), "CHANA-250G", "129.629630", "27.00", "2500")
        );

        for (PiSeed r : rows) {
            if (count("SELECT COUNT(*) FROM purchase_invoices WHERE shop_id = ? AND supplier_invoice_number = ?", shopId, r.extRef()) > 0) {
                continue;
            }
            UUID supId = suppliersByName.get(r.supplier());
            CatalogResponses.SkuView sku = skusByCode.get(r.skuCode());
            if (supId == null || sku == null) continue;

            ProcurementResponses.PurchaseInvoiceView pi = procurementService.createPurchaseInvoice(userId,
                    new ProcurementRequests.CreatePurchaseInvoiceRequest(
                            supId, null, r.extRef(), r.date(), r.date().plusDays(15), BigDecimal.ZERO,
                            "KD-DEMO-2026-12-B " + r.extRef(),
                            List.of(new ProcurementRequests.PurchaseInvoiceItemRequest(
                                    sku.id(), sku.defaultUnitCode(), new BigDecimal(r.qty()), new BigDecimal(r.unitPrice()),
                                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false
                            ))
                    ));
            BigDecimal paid = new BigDecimal(r.paid());
            if (paid.signum() > 0) {
                procurementService.recordSupplierPayment(userId, supId, new ProcurementRequests.SupplierPaymentRequest(
                        r.date(), "BANK", paid, "PAY-" + r.extRef(), "Payment for " + r.extRef(),
                        List.of(new ProcurementRequests.SupplierPaymentAllocationRequest(pi.id(), paid))
                ));
            }
        }
    }

    private void seedSalesInvoices(
            UUID userId,
            UUID shopId,
            Map<String, UUID> customersByName,
            Map<String, CatalogResponses.SkuView> skusByCode
    ) {
        record SaleSeed(String extRef, LocalDate date, String customer, String skuCode, String qty, String unit, String total, String method) {}
        List<SaleSeed> rows = List.of(
                new SaleSeed("KD-SB-9201", LocalDate.of(2026, 12, 22), "Meera Kulkarni", "POHA-THK-500G", "2", "PACK", "64.00", "UPI"),
                new SaleSeed("KD-SB-9202", LocalDate.of(2026, 12, 22), "Nikhil Chavan", "RAGI-1KG", "1", "KG", "75.00", "CASH"),
                new SaleSeed("KD-SB-9203", LocalDate.of(2026, 12, 23), "Farah Khan", "MOONG-W-1KG", "2", "KG", "224.00", "UPI"),
                new SaleSeed("KD-SB-9204", LocalDate.of(2026, 12, 23), "Rohan Iyer", "GNO-1LTR", "1", "LTR", "168.00", "CARD"),
                new SaleSeed("KD-SB-9205", LocalDate.of(2026, 12, 24), "Kavya Menon", "JAG-500G", "3", "PACK", "135.00", "CASH"),
                new SaleSeed("KD-SB-9206", LocalDate.of(2026, 12, 24), "Imran Shaikh", "CHILLI-200G", "2", "PACK", "104.00", "UPI"),
                new SaleSeed("KD-SB-9207", LocalDate.of(2026, 12, 25), "Divya Nair", "CHANA-250G", "2", "PACK", "76.00", "CASH"),
                new SaleSeed("KD-SB-9208", LocalDate.of(2026, 12, 25), "Manish Borkar", "COFFEE-100G", "1", "PACK", "145.00", "BANK"),
                new SaleSeed("KD-SB-9209", LocalDate.of(2026, 12, 26), "Ayesha Mirza", "SOAP-125G", "4", "PCS", "168.00", "UPI"),
                new SaleSeed("KD-SB-9210", LocalDate.of(2026, 12, 27), "Tejas Desai", "DISH-500ML", "2", "BOTTLE", "130.00", "CASH")
        );

        for (SaleSeed r : rows) {
            String key = "kd-demo-2026-12-b-" + r.extRef().toLowerCase(Locale.ROOT);
            if (count("SELECT COUNT(*) FROM sales_invoices WHERE shop_id = ? AND idempotency_key = ?", shopId, key) > 0) {
                continue;
            }
            UUID customerId = customersByName.get(r.customer());
            CatalogResponses.SkuView sku = skusByCode.get(r.skuCode());
            if (sku == null) continue;

            salesService.create(userId, new SalesRequests.CreateSaleRequest(
                    r.date(), customerId, key, r.extRef(),
                    new BigDecimal(r.total()), r.method(), "REF-" + r.extRef(),
                    List.of(new SalesRequests.SaleItemRequest(sku.id(), r.unit(), new BigDecimal(r.qty()), BigDecimal.ZERO))
            ));
        }
    }

    private void seedProfitableDemoOrders(
            UUID userId,
            UUID shopId,
            Map<String, UUID> customersByName,
            Map<String, CatalogResponses.SkuView> skusByCode
    ) {
        LocalDate today = LocalDate.now(IST);
        LocalDate monthStart = today.withDayOfMonth(1);
        BigDecimal currentNetResult = decimal(reportService.profitAndLoss(monthStart, today).get("netOperatingResult"));
        if (currentNetResult.compareTo(TARGET_MIN_NET_PROFIT) >= 0) {
            return;
        }

        // Ensure demo SKUs have enough stock to fulfill profitable demo orders.
        ensureDemoOrderStock(userId, shopId, skusByCode, monthStart);

        // Prefer higher-margin SKUs so ~20-30 orders reliably achieve positive Net Result.
        List<String> preferredCodes = List.of(
                "GNO-1LTR", "MOONG-W-1KG", "RAGI-1KG", "CHILLI-200G",
                "CHANA-250G", "JAG-500G", "POHA-THK-500G", "DISH-500ML"
        );
        List<CatalogResponses.SkuView> orderSkus = preferredCodes.stream()
                .map(skusByCode::get)
                .filter(java.util.Objects::nonNull)
                .toList();
        if (orderSkus.size() < 2) {
            orderSkus = new ArrayList<>(skusByCode.values());
        }
        List<UUID> customerIds = new ArrayList<>(customersByName.values());
        if (orderSkus.size() < 2 || customerIds.isEmpty()) return;

        String[] methods = {"CASH", "UPI", "CARD", "BANK"};
        for (int i = 1; i <= 50; i++) {
            currentNetResult = decimal(reportService.profitAndLoss(monthStart, today).get("netOperatingResult"));
            if (currentNetResult.compareTo(TARGET_MIN_NET_PROFIT) >= 0) {
                break;
            }

            String idempotencyKey = String.format("kd-demo-profit-order-v2-%02d", i);
            if (count("SELECT COUNT(*) FROM sales_invoices WHERE shop_id = ? AND idempotency_key = ?", shopId, idempotencyKey) > 0) {
                continue;
            }

            CatalogResponses.SkuView skuA = orderSkus.get((i - 1) % orderSkus.size());
            CatalogResponses.SkuView skuB = orderSkus.get((i + 1) % orderSkus.size());
            if (skuA.id().equals(skuB.id())) {
                skuB = orderSkus.get(i % orderSkus.size());
            }

            BigDecimal qtyA = new BigDecimal(12 + (i % 9));
            BigDecimal qtyB = new BigDecimal(10 + (i % 7));
            BigDecimal discountA = new BigDecimal((i % 3) + ".00");
            BigDecimal discountB = BigDecimal.ZERO;

            BigDecimal lineTotalA = skuA.sellingPrice().multiply(qtyA).subtract(discountA);
            BigDecimal lineTotalB = skuB.sellingPrice().multiply(qtyB).subtract(discountB);
            BigDecimal expectedTotal = lineTotalA.add(lineTotalB).setScale(2, RoundingMode.HALF_UP);

            boolean partial = (i % 6 == 0);
            BigDecimal paidAmount = partial
                    ? expectedTotal.multiply(new BigDecimal("0.60")).setScale(2, RoundingMode.HALF_UP)
                    : expectedTotal;

            long spanDays = Math.max(1, today.getDayOfMonth() - 1L);
            LocalDate orderDate = monthStart.plusDays((i - 1L) % (spanDays + 1L));
            if (orderDate.isAfter(today)) orderDate = today;

            UUID customerId = customerIds.get((i - 1) % customerIds.size());
            String method = methods[i % methods.length];

            salesService.create(userId, new SalesRequests.CreateSaleRequest(
                    orderDate,
                    customerId,
                    idempotencyKey,
                    "KD-DEMO-ORD-" + String.format("%02d", i),
                    paidAmount,
                    method,
                    "CASH".equals(method) ? null : "TXN-DEMO-" + (1000 + i),
                    List.of(
                            new SalesRequests.SaleItemRequest(skuA.id(), skuA.defaultUnitCode(), qtyA, discountA),
                            new SalesRequests.SaleItemRequest(skuB.id(), skuB.defaultUnitCode(), qtyB, discountB)
                    )
            ));
        }
    }

    private void ensureDemoOrderStock(
            UUID userId,
            UUID shopId,
            Map<String, CatalogResponses.SkuView> skusByCode,
            LocalDate receivedDate
    ) {
        for (CatalogResponses.SkuView sku : skusByCode.values()) {
            String batchCode = "B26-RESTOCK-V2-" + sku.skuCode();
            if (count("SELECT COUNT(*) FROM inventory_batches WHERE shop_id = ? AND sku_id = ? AND batch_number = ?",
                    shopId, sku.id(), batchCode) > 0) {
                continue;
            }
            BigDecimal factor = sku.conversions().stream()
                    .filter(c -> c.unitCode().equalsIgnoreCase(sku.defaultUnitCode()))
                    .map(CatalogResponses.UnitConversionView::toBaseFactor)
                    .findFirst()
                    .orElse(BigDecimal.ONE);
            BigDecimal onHand = decimal(jdbc.queryForObject(
                    "SELECT COALESCE((SELECT quantity_on_hand FROM inventory_balances WHERE shop_id = ? AND sku_id = ?), 0)",
                    BigDecimal.class, shopId, sku.id()));
            BigDecimal desiredBase = new BigDecimal("600").multiply(factor);
            if (onHand.compareTo(desiredBase) < 0) {
                BigDecimal baseCost = (sku.purchasePrice() != null ? sku.purchasePrice() : BigDecimal.TEN)
                        .divide(factor, 4, RoundingMode.HALF_UP);
                inventoryService.opening(userId, new InventoryRequests.OpeningStockRequest(
                        sku.id(), desiredBase, baseCost, null, receivedDate, batchCode,
                        "Demo replenishment stock — KD-DEMO-2026-12-B"
                ));
            }
        }
    }

    private void seedExpenses(UUID userId, UUID shopId) {
        record ExpSeed(String description, String category, LocalDate date, String amount, String method) {}
        List<ExpSeed> rows = List.of(
                new ExpSeed("Store shutter servicing", "Repairs", LocalDate.of(2026, 12, 20), "950.00", "CASH"),
                new ExpSeed("Billing paper rolls", "Office supplies", LocalDate.of(2026, 12, 20), "420.00", "UPI"),
                new ExpSeed("Local goods transport", "Delivery", LocalDate.of(2026, 12, 21), "680.00", "CASH"),
                new ExpSeed("Pest control service", "Maintenance", LocalDate.of(2026, 12, 21), "1250.00", "BANK"),
                new ExpSeed("Shop LED replacement", "Repairs", LocalDate.of(2026, 12, 22), "560.00", "UPI"),
                new ExpSeed("Drinking water cans", "Utilities", LocalDate.of(2026, 12, 23), "300.00", "CASH"),
                new ExpSeed("Weighing scale calibration", "Maintenance", LocalDate.of(2026, 12, 24), "750.00", "UPI"),
                new ExpSeed("Carry bags purchase", "Packaging", LocalDate.of(2026, 12, 25), "890.00", "CASH"),
                new ExpSeed("POS printer paper", "Office supplies", LocalDate.of(2026, 12, 26), "380.00", "UPI"),
                new ExpSeed("Drain cleaning", "Maintenance", LocalDate.of(2026, 12, 27), "600.00", "CASH")
        );

        Map<String, UUID> catIds = new LinkedHashMap<>();
        for (Map<String, Object> c : jdbc.queryForList("SELECT id, name FROM expense_categories WHERE shop_id = ?", shopId)) {
            catIds.put(String.valueOf(c.get("name")).toLowerCase(Locale.ROOT), (UUID) c.get("id"));
        }

        for (ExpSeed r : rows) {
            if (count("SELECT COUNT(*) FROM expenses WHERE shop_id = ? AND description = ? AND expense_date = ?",
                    shopId, r.description(), java.sql.Date.valueOf(r.date())) > 0) {
                continue;
            }
            UUID catId = catIds.computeIfAbsent(r.category().toLowerCase(Locale.ROOT), k -> {
                ExpenseResponses.Category created = expenseService.createCategory(userId,
                        new ExpenseRequests.CategoryRequest(r.category(), r.category() + " expenses"));
                return created.id();
            });
            ExpenseResponses.Expense exp = expenseService.create(userId, new ExpenseRequests.ExpenseRequest(
                    catId, r.date(), r.description(), null, new BigDecimal(r.amount()), r.date(), "KD-DEMO-2026-12-B"
            ));
            expenseService.pay(userId, exp.id(), new ExpenseRequests.PaymentRequest(
                    r.date(), r.method(), new BigDecimal(r.amount()), "EXP-" + r.date(), "Paid (" + r.method() + ")"
            ));
        }
    }

    private void seedCashbookAccountsIfMissing(UUID userId, UUID shopId) {
        String[][] accounts = {
                {"CASH", "Front Counter Float", "CASH", "6500.00"},
                {"UPI", "Main QR Collections", "UPI", "3200.00"},
                {"BANK", "Current Account Demo", "BANK", "18500.00"},
                {"CARD", "Card Settlement Holding", "CARD", "1250.00"}
        };
        for (String[] acc : accounts) {
            jdbc.update("""
                    INSERT INTO cashbook_accounts (shop_id, account_code, name, account_type, opening_balance, created_by_user_id)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (shop_id, account_code) DO NOTHING
                    """, shopId, acc[0], acc[1], acc[2], new BigDecimal(acc[3]), userId);
        }
    }

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    private static BigDecimal decimal(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(v.toString());
    }

    private record ShopActor(UUID shopId, UUID userId, int tokenVersion) {}
}
