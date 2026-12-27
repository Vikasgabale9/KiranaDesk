package com.kirana;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.kirana.common.security.JwtTokenService;
import com.kirana.identity.domain.UserAccount;
import com.kirana.identity.infrastructure.UserAccountRepository;
import com.kirana.shop.domain.Shop;
import com.kirana.shop.domain.ShopMembership;
import com.kirana.shop.domain.ShopRole;
import com.kirana.shop.infrastructure.ShopMembershipRepository;
import com.kirana.shop.infrastructure.ShopRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class KiranaBackendApplicationTests {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("kirana_test").withUsername("kirana_test").withPassword("kirana_test_password");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.security.jwt.secret", () -> "integration-test-secret-that-is-at-least-32-bytes-long");
        registry.add("app.security.jwt.issuer", () -> "kirana-test");
        registry.add("app.seed.enabled", () -> "false");
    }

    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired Flyway flyway;
    @Autowired MockMvc mockMvc;
    @Autowired JwtTokenService tokenService;
    @Autowired UserAccountRepository users;
    @Autowired ShopRepository shops;
    @Autowired ShopMembershipRepository memberships;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JsonMapper objectMapper;

    @Test
    void contextLoadsAndAllMigrationsCreateExpectedTables() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("13");
        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public' " +
                        "AND table_name IN ('users','shops','shop_users','audit_events','shop_invitations','refresh_tokens'," +
                        "'product_categories','products','skus','sku_barcodes','sku_unit_conversions','sku_price_history','suppliers','purchase_orders','purchase_order_items','goods_receipts','goods_receipt_items','purchase_invoices','purchase_invoice_items','supplier_payments','supplier_payment_allocations','purchase_returns','purchase_return_items','inventory_batches','inventory_cost_layers','inventory_balances','stock_movements','inventory_receipt_postings','inventory_purchase_return_postings','inventory_posting_events','customers','customer_charges','customer_payments','customer_payment_allocations','customer_ledger_entries','sales_invoice_sequences','sales_invoices','sales_invoice_items','sale_line_batch_allocations','sale_line_cost_allocations','sales_payments','sales_returns','sales_return_items','sales_return_restock_postings','sales_return_batch_allocations','customer_charge_credits','expense_categories','expenses','expense_payments','cashbook_accounts','cashbook_entries','inventory_reorder_settings')", Integer.class);
        assertThat(tableCount).isEqualTo(52);
    }

    @Test
    void migrationHistoryAndIndexesAreValid() {
        flyway.validate();
        Integer migrationCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success=TRUE AND version IN ('1','2','3','4','5','6','7','8','9','10','11','12','13')", Integer.class);
        Integer indexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname='public' AND indexname IN (" +
                        "'uq_users_email_normalized','uq_users_phone','idx_shop_users_user_status'," +
                        "'idx_shop_users_shop_status_role','idx_shops_status_created'," +
                        "'idx_audit_events_shop_created','idx_audit_events_actor_created','idx_shop_invitations_shop_status_created','idx_shop_invitations_expiry','uq_shop_invitation_pending_email','uq_shop_invitation_pending_phone'," +
                        "'idx_sales_returns_shop_date','idx_sales_items_shop_invoice','idx_expenses_shop_category_date'," +
                        "'idx_cashbook_shop_date_account','idx_inventory_balances_shop_value','idx_inventory_batches_expiry_alert','idx_sales_invoices_shop_date','idx_sales_invoice_items_shop_sku','idx_sales_invoices_shop_customer_date_status','idx_sales_returns_shop_date_invoice','idx_customer_ledger_shop_customer','idx_purchase_invoices_shop_date_supplier','idx_purchase_returns_shop_date_supplier','idx_supplier_payments_shop_date_supplier','idx_purchase_orders_shop_created_supplier','idx_goods_receipts_shop_order_received','idx_sales_items_shop_invoice_sku','idx_goods_receipts_posting_state','idx_purchase_returns_posting_state','idx_inventory_posting_events_source')", Integer.class);
        assertThat(migrationCount).isEqualTo(13);
        assertThat(indexCount).isEqualTo(31);
        Integer reorderCheck = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name='inventory_reorder_settings' " +
                        "AND column_name IN ('shop_id','sku_id','reorder_level','updated_by_user_id','updated_at')", Integer.class);
        assertThat(reorderCheck).isEqualTo(5);
    }

    @Test
    void procurementPostingWorkflowHasDurableStatesAndFailureHistory() {
        Integer stateColumns = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema='public' AND column_name IN
                  ('posting_status','posting_attempts','posting_failure_reason','posted_at')
                  AND table_name IN ('goods_receipts','purchase_returns')
                """, Integer.class);
        Integer eventTable = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema='public' AND table_name='inventory_posting_events'
                """, Integer.class);
        Integer stateConstraints = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM pg_constraint
                WHERE conname IN ('chk_goods_receipts_posting_status','chk_purchase_returns_posting_status')
                """, Integer.class);
        assertThat(stateColumns).isEqualTo(8);
        assertThat(eventTable).isEqualTo(1);
        assertThat(stateConstraints).isEqualTo(2);
    }

    @Test
    void businessInsightEndpointsReturnShopScopedResultsForOwner() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "business-insights");
        String auth = "Bearer " + owner.token();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/business-insights/customers")
                        .param("from", "2026-01-01").param("to", "2026-12-25")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data").isArray())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data").isEmpty());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/business-insights/suppliers")
                        .param("from", "2026-01-01").param("to", "2026-12-25")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data").isArray())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data").isEmpty());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/business-insights/purchase-plan")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data").isArray())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data").isEmpty());
    }

    @Test
    void ownerRegistrationCreatesUserShopMembershipAndAuditEvent() throws Exception {
        String body = """
                {"fullName":"Integration Owner","email":"owner-%s@example.com","phone":"+919876543210",\
                "password":"SecurePassword123!","shopName":"Integration Kirana","shopPhone":"+919876543210",\
                "shopAddress":"Hyderabad, Telangana"}
                """.formatted(UUID.randomUUID());
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.success").value(true))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.activeShop.status").value("ACTIVE"))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String email = objectMapper.readTree(body).get("email").asText();
        UserAccount user = users.findByLoginIdentifier(email).orElseThrow();
        assertThat(memberships.findAllByUser_IdAndStatusOrderByJoinedAtAsc(user.getId(), com.kirana.shop.domain.MembershipStatus.ACTIVE)).hasSize(1);
        Integer auditCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_events WHERE actor_user_id=?", Integer.class, user.getId());
        assertThat(auditCount).isEqualTo(1);
        assertThat(json.at("/data/user/id").asText()).isEqualTo(user.getId().toString());
    }

    @Test
    void loginAndProfileEndpointsWorkWithEmailAndPassword() throws Exception {
        TestIdentity identity = createIdentity(ShopRole.OWNER, "login");
        String body = String.format("{\"identifier\":\"%s\",\"password\":\"ExistingPassword123!\"}", identity.email());
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.email").value(identity.email()));
    }

    @Test
    void employeeInvitationCreatesAccountAndPasswordChangeRevokesTokens() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "owner-employee");
        String staffEmail = "invited-staff-" + UUID.randomUUID() + "@example.com";
        String inviteBody = "{\"email\":\"" + staffEmail + "\",\"phone\":\"+919876543211\",\"role\":\"STAFF\"}";
        MvcResult invited = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops/%s/invitations".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(inviteBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.invitationToken").isNotEmpty())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("PENDING"))
                .andExpect(MockMvcResultMatchers.header().string("Cache-Control","no-store"))
                .andReturn();
        JsonNode inviteJson = objectMapper.readTree(invited.getResponse().getContentAsString());
        String invitationToken = inviteJson.at("/data/invitationToken").asText();
        UUID invitationId = UUID.fromString(inviteJson.at("/data/invitationId").asText());
        String storedTokenHash = jdbcTemplate.queryForObject("SELECT token_hash FROM shop_invitations WHERE id=?",String.class,invitationId);
        assertThat(storedTokenHash).hasSize(64).isNotEqualTo(invitationToken);
        String acceptBody = "{\"token\":\"" + invitationToken + "\",\"fullName\":\"New Staff\",\"password\":\"InitialEmployeePassword123!\"}";
        MvcResult accepted = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/accept-invitation")
                        .contentType(MediaType.APPLICATION_JSON).content(acceptBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.user.email").value(staffEmail))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.activeShop.role").value("STAFF"))
                .andReturn();
        String staffToken = objectMapper.readTree(accepted.getResponse().getContentAsString()).at("/data/accessToken").asText();
        UserAccount staff = users.findByLoginIdentifier(staffEmail).orElseThrow();
        assertThat(staff.isMustChangePassword()).isFalse();
        UUID membershipId = memberships.findByShop_IdAndUser_Id(owner.shopId(),staff.getId()).orElseThrow().getId();
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/accept-invitation")
                        .contentType(MediaType.APPLICATION_JSON).content(acceptBody))
                .andExpect(MockMvcResultMatchers.status().isConflict());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/%s/invitations".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].status").value("ACCEPTED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].invitationToken").doesNotExist());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/me/change-password").header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"InitialEmployeePassword123!\",\"newPassword\":\"NewEmployeePassword123!\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
        String newLogin = String.format("{\"identifier\":\"%s\",\"password\":\"NewEmployeePassword123!\"}", staffEmail);
        MvcResult newLoginResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(newLogin))
                .andExpect(MockMvcResultMatchers.status().isOk()).andReturn();
        staffToken = objectMapper.readTree(newLoginResult.getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/shops/%s/members/%s/status".formatted(owner.shopId(), membershipId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISABLED\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    void multiShopUserMustSwitchToShopBeforeAccessingItsDetails() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "multi-shop");
        Shop second = shops.save(new Shop("Second Kirana", null, null, null, "INR", "Asia/Kolkata", 4));
        UserAccount ownerUser = users.findById(owner.userId()).orElseThrow();
        memberships.save(new ShopMembership(second, ownerUser, ShopRole.OWNER, ownerUser));
        String login = String.format("{\"identifier\":\"%s\",\"password\":\"ExistingPassword123!\"}", owner.email());
        MvcResult loggedIn = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.activeShop").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();
        String neutralToken = objectMapper.readTree(loggedIn.getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/%s".formatted(second.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + neutralToken))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        MvcResult switched = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/switch-shop")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + neutralToken)
                        .contentType(MediaType.APPLICATION_JSON).content(String.format("{\"shopId\":\"%s\"}", second.getId())))
                .andExpect(MockMvcResultMatchers.status().isOk()).andReturn();
        String selectedToken = objectMapper.readTree(switched.getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/%s".formatted(second.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + selectedToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }

    @Test
    void anonymousRequestsAreRejectedAndHealthRemainsPublic() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops"))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/health"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("UP"))
                .andExpect(MockMvcResultMatchers.header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(MockMvcResultMatchers.header().string("X-Frame-Options", "DENY"))
                .andExpect(MockMvcResultMatchers.header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(MockMvcResultMatchers.header().string("Permissions-Policy", "camera=(), microphone=(), geolocation=()"));
    }

    @Test
    void corsAndOpenApiRemainAvailable() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.options("/api/v1/shops")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.paths['/api/v1/auth/register']").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.paths['/api/v1/shops/{shopId}/members']").exists())
                .andExpect(MockMvcResultMatchers.jsonPath("$.paths['/api/v1/catalog/products']").exists());
    }


    @Test
    void managerCanAddStaffButCannotGrantManagerRole() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "manager-policy");
        UserAccount manager = users.save(new UserAccount("Shop Manager", "manager-" + UUID.randomUUID() + "@example.com", null,
                passwordEncoder.encode("ManagerPassword123!"), false));
        Shop shop = shops.findById(owner.shopId()).orElseThrow();
        memberships.save(new ShopMembership(shop, manager, ShopRole.MANAGER, users.findById(owner.userId()).orElseThrow()));
        String managerToken = tokenService.issueAccessToken(manager.getId(), shop.getId(), Set.of("MANAGER"), manager.getTokenVersion());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unauthorized Outlet\",\"currency\":\"INR\",\"timezone\":\"Asia/Kolkata\",\"financialYearStartMonth\":4}"))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        String managerRequest = "{\"email\":\"another-manager-" + UUID.randomUUID() + "@example.com\",\"role\":\"MANAGER\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops/%s/members".formatted(shop.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(managerRequest))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        String managerInvite = "{\"email\":\"invite-manager-" + UUID.randomUUID() + "@example.com\",\"role\":\"MANAGER\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops/%s/invitations".formatted(shop.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(managerInvite))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        String staffInvite = "{\"email\":\"invite-staff-" + UUID.randomUUID() + "@example.com\",\"role\":\"STAFF\"}";
        MvcResult invitation = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops/%s/invitations".formatted(shop.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(staffInvite))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        JsonNode invitationJson = objectMapper.readTree(invitation.getResponse().getContentAsString());
        UUID invitationId = UUID.fromString(invitationJson.at("/data/invitationId").asText());
        String revokedToken = invitationJson.at("/data/invitationToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/shops/%s/invitations/%s".formatted(shop.getId(),invitationId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/accept-invitation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + revokedToken + "\",\"fullName\":\"Revoked Staff\",\"password\":\"RevokedPassword123!\"}"))
                .andExpect(MockMvcResultMatchers.status().isConflict());
        String staffEmail = "another-staff-" + UUID.randomUUID() + "@example.com";
        users.save(new UserAccount("Another Staff",staffEmail,null,passwordEncoder.encode("ExistingStaffPassword123!"),false));
        String staffRequest = "{\"email\":\"" + staffEmail + "\",\"role\":\"STAFF\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops/%s/members".formatted(shop.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(staffRequest))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.role").value("STAFF"));
    }

    @Test
    void ownerCanCreateAndUpdateAnotherShopButStaffCannotCreateShop() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "shop-create");
        String createBody = "{\"name\":\"Second Outlet\",\"currency\":\"INR\",\"timezone\":\"Asia/Kolkata\",\"financialYearStartMonth\":4}";
        MvcResult created = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.role").value("OWNER"))
                .andReturn();
        UUID newShopId = UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString()).at("/data/id").asText());
        String updateBody = "{\"name\":\"Second Outlet Updated\",\"currency\":\"INR\",\"timezone\":\"Asia/Kolkata\",\"financialYearStartMonth\":4}";
        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/shops/%s".formatted(newShopId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(updateBody))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        String switched = objectMapper.readTree(mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/switch-shop")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shopId\":\"" + newShopId + "\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk()).andReturn().getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/shops/%s".formatted(newShopId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + switched)
                        .contentType(MediaType.APPLICATION_JSON).content(updateBody))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.name").value("Second Outlet Updated"));
    }


    @Test
    void invalidLoginReturnsGenericUnauthorizedResponse() throws Exception {
        TestIdentity identity = createIdentity(ShopRole.OWNER, "bad-login");
        String body = String.format("{\"identifier\":\"%s\",\"password\":\"WrongPassword123!\"}", identity.email());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.message").value("The supplied login details are incorrect."));
    }

    @Test
    void profileCanBeUpdatedWithoutExposingPasswordHash() throws Exception {
        TestIdentity identity = createIdentity(ShopRole.OWNER, "profile-update");
        String body = "{\"fullName\":\"Updated Owner\"}";
        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + identity.token())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.fullName").value("Updated Owner"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.email").value(identity.email()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.passwordHash").doesNotExist());
        assertThat(users.findById(identity.userId()).orElseThrow().getEmail()).isEqualTo(identity.email());
    }


    @Test
    void ownerCanRecoverAnInactiveShopUsingNeutralLoginContext() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "shop-recovery");
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/shops/%s".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops").header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
        String login = String.format("{\"identifier\":\"%s\",\"password\":\"ExistingPassword123!\"}", owner.email());
        MvcResult loggedIn = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.activeShop").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();
        String neutralToken = objectMapper.readTree(loggedIn.getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/inactive").header(HttpHeaders.AUTHORIZATION, "Bearer " + neutralToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.content[0].id").value(owner.shopId().toString()));
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/shops/%s/reactivate".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + neutralToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
        MvcResult switched = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/switch-shop")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + neutralToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shopId\":\"" + owner.shopId() + "\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk()).andReturn();
        String token = objectMapper.readTree(switched.getResponse().getContentAsString()).at("/data/accessToken").asText();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/%s".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(MockMvcResultMatchers.status().isOk());
    }


    @Test
    void membershipRoleChangesAreEffectiveImmediatelyAndOwnerCannotDemoteThemselves() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "role-refresh");
        UUID ownerMembershipId = memberships.findByShop_IdAndUser_Id(owner.shopId(),owner.userId()).orElseThrow().getId();
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/shops/%s/members/%s/status".formatted(owner.shopId(),ownerMembershipId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISABLED\"}"))
                .andExpect(MockMvcResultMatchers.status().isConflict());
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/shops/%s/members/%s/role".formatted(owner.shopId(),ownerMembershipId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"STAFF\"}"))
                .andExpect(MockMvcResultMatchers.status().isConflict());

        String staffEmail = "role-refresh-staff-" + UUID.randomUUID() + "@example.com";
        UserAccount staff = users.save(new UserAccount("Role Refresh Staff",staffEmail,null,passwordEncoder.encode("ExistingStaffPassword123!"),false));
        Shop shop = shops.findById(owner.shopId()).orElseThrow();
        ShopMembership membership = memberships.save(new ShopMembership(shop,staff,ShopRole.STAFF,users.findById(owner.userId()).orElseThrow()));
        String staffToken = tokenService.issueAccessToken(staff.getId(),shop.getId(),Set.of("STAFF"),staff.getTokenVersion());
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/shops/%s/members/%s/role".formatted(owner.shopId(),membership.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MANAGER\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/%s/invitations".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/shops/%s/members/%s/role".formatted(owner.shopId(),membership.getId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"STAFF\"}"))
                .andExpect(MockMvcResultMatchers.status().isOk());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/shops/%s/invitations".formatted(owner.shopId()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }


    @Test
    void duplicateRegistrationDoesNotCreatePartialShopRecords() throws Exception {
        TestIdentity existing = createIdentity(ShopRole.OWNER, "duplicate-register");
        Integer before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shops",Integer.class);
        String body = "{\"fullName\":\"Duplicate Owner\",\"email\":\"" + existing.email() + "\",\"password\":\"AnotherPassword123!\",\"shopName\":\"Should Not Exist\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(MockMvcResultMatchers.status().isConflict())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
        Integer after = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM shops",Integer.class);
        assertThat(after).isEqualTo(before);
    }

    @Test
    void loginAcceptsPhoneNumber() throws Exception {
        String phone = "+919812345678";
        UserAccount user = users.save(new UserAccount("Phone Login User",null,phone,passwordEncoder.encode("PhoneLoginPassword123!"),false));
        Shop shop = shops.save(new Shop("Phone Login Shop",null,null,null,"INR","Asia/Kolkata",4));
        memberships.save(new ShopMembership(shop,user,ShopRole.OWNER,user));
        String body = "{\"identifier\":\"" + phone + "\",\"password\":\"PhoneLoginPassword123!\"}";
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.user.phone").value(phone))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.accessToken").isNotEmpty());
    }


    @Test
    void ownerCanCreateCategoryProductSkuAndResolveBarcode() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-flow");

        MvcResult categoryResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grocery\",\"description\":\"Daily essentials\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.name").value("Grocery"))
                .andReturn();
        String categoryId = objectMapper.readTree(categoryResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":\"" + categoryId + "\",\"name\":\"Cooking Oil\",\"brand\":\"Sample Brand\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.name").value("Cooking Oil"))
                .andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        String skuBody = """
                {
                  "skuCode":"OIL-1L",
                  "displayName":"Cooking Oil 1 litre bottle",
                  "baseUnitCode":"ML",
                  "defaultUnitCode":"BOTTLE",
                  "defaultUnitToBaseFactor":1000,
                  "purchasePrice":100,
                  "sellingPrice":120,
                  "minimumSellingPrice":110,
                  "hsnCode":"151219",
                  "gstRate":5,
                  "taxInclusive":true,
                  "barcode":"8901234567890",
                  "barcodeType":"EAN_13"
                }
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                                "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.skuCode").value("OIL-1L"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.conversions.length()").value(2))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.barcodes[0].primary").value(true))
                .andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        mockMvc.perform(MockMvcRequestBuilders.get(
                        "/api/v1/catalog/barcodes/lookup?value=8901234567890")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.id").value(skuId));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/products?q=Cooking")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.content[0].id").value(productId));
    }

    @Test
    void catalogRejectsDuplicateSkuCodeAndBarcodeAndPreservesPriceHistory() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-constraints");
        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Rice\",\"brand\":\"Test\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        String skuBody = """
                {
                  "skuCode":"RICE-1KG",
                  "displayName":"Rice 1 kg pack",
                  "baseUnitCode":"G",
                  "defaultUnitCode":"PACK",
                  "defaultUnitToBaseFactor":1000,
                  "purchasePrice":50,
                  "sellingPrice":65,
                  "minimumSellingPrice":60,
                  "gstRate":0,
                  "taxInclusive":true,
                  "barcode":"RICE000001",
                  "barcodeType":"INTERNAL"
                }
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                                "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isConflict());

        String secondSkuWithDuplicateBarcode = skuBody
                .replace("RICE-1KG", "RICE-2KG")
                .replace("Rice 1 kg pack", "Rice 2 kg pack");
        mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(secondSkuWithDuplicateBarcode))
                .andExpect(MockMvcResultMatchers.status().isConflict());

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/catalog/skus/" + skuId + "/prices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purchasePrice\":52,\"sellingPrice\":68,\"minimumSellingPrice\":62}"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.sellingPrice").value(68));

        mockMvc.perform(MockMvcRequestBuilders.get(
                        "/api/v1/catalog/skus/" + skuId + "/price-history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.length()").value(6));
    }

    @Test
    void catalogRecordsAreIsolatedByActiveShop() throws Exception {
        TestIdentity firstOwner = createIdentity(ShopRole.OWNER, "catalog-isolation-one");
        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Private Product\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        TestIdentity secondOwner = createIdentity(ShopRole.OWNER, "catalog-isolation-two");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/products/" + productId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + secondOwner.token()))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }


    @Test
    void staffCanReadCatalogButCannotModifyIt() throws Exception {
        TestIdentity staff = createIdentity(ShopRole.STAFF, "catalog-staff");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staff.token()))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staff.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unauthorized Category\"}"))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void archivedSkuCannotBeResolvedByItsBarcode() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-archive-barcode");
        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Archived Barcode Product\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        String skuBody = """
                {
                  "skuCode":"ARCHIVE-1",
                  "displayName":"Archived item",
                  "baseUnitCode":"PCS",
                  "defaultUnitCode":"PCS",
                  "defaultUnitToBaseFactor":1,
                  "sellingPrice":10,
                  "gstRate":0,
                  "taxInclusive":true,
                  "barcode":"ARCHIVE001",
                  "barcodeType":"INTERNAL"
                }
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/catalog/skus/" + skuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.get(
                        "/api/v1/catalog/barcodes/lookup?value=ARCHIVE001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }


    @Test
    void catalogCollectionEndpointsEnforcePageSizeLimit() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-pagination");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/products?page=0&size=101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.code").value("INVALID_PAGE_REQUEST"));
    }


    @Test
    void catalogMigrationCreatesShopScopedIndexesAndConstraints() {
        Integer indexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname='public' AND indexname IN (" +
                        "'uq_product_categories_active_name','idx_product_categories_shop_status_name'," +
                        "'idx_products_shop_status_name','idx_products_shop_category'," +
                        "'idx_skus_shop_product_status','idx_skus_shop_status_code'," +
                        "'uq_sku_barcodes_shop_barcode_active','uq_sku_barcodes_one_primary_active'," +
                        "'idx_sku_barcodes_shop_sku_active','uq_sku_unit_conversion_active_code'," +
                        "'uq_sku_unit_conversion_default','idx_sku_unit_conversions_shop_sku_active'," +
                        "'idx_sku_price_history_shop_sku_effective')",
                Integer.class
        );
        assertThat(indexCount).isEqualTo(13);

        Integer compositeForeignKeyCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint WHERE conname IN (" +
                        "'fk_products_shop_category','fk_skus_shop_product'," +
                        "'fk_sku_barcodes_shop_sku','fk_sku_unit_conversions_shop_sku'," +
                        "'fk_sku_price_history_shop_sku')",
                Integer.class
        );
        assertThat(compositeForeignKeyCount).isEqualTo(5);
    }

    @Test
    void productCannotReferenceCategoryFromAnotherShop() throws Exception {
        TestIdentity firstOwner = createIdentity(ShopRole.OWNER, "catalog-category-owner");
        MvcResult categoryResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Private Category\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String foreignCategoryId = objectMapper.readTree(categoryResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        TestIdentity secondOwner = createIdentity(ShopRole.OWNER, "catalog-product-owner");
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + secondOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":\"" + foreignCategoryId + "\",\"name\":\"Should Not Be Created\"}"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }


    @Test
    void unitConversionsAreAdditiveAndDefaultConversionCannotBeRemoved() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-units");
        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Milk\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        String skuBody = """
                {
                  "skuCode":"MILK-1L",
                  "displayName":"Milk 1 litre pouch",
                  "baseUnitCode":"ML",
                  "defaultUnitCode":"POUCH",
                  "defaultUnitToBaseFactor":1000,
                  "sellingPrice":60,
                  "gstRate":5,
                  "taxInclusive":true
                }
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        var skuJson = objectMapper.readTree(skuResult.getResponse().getContentAsString());
        String defaultConversionId = null;
        for (JsonNode conversion : skuJson.at("/data/conversions")) {
            if (conversion.path("defaultUnit").asBoolean()) {
                defaultConversionId = conversion.path("id").asText();
                break;
            }
        }
        assertThat(defaultConversionId).isNotBlank();

        mockMvc.perform(MockMvcRequestBuilders.delete(
                        "/api/v1/catalog/skus/" + skuId + "/unit-conversions/" + defaultConversionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isConflict());

        MvcResult added = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/skus/" + skuId + "/unit-conversions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitCode\":\"CARTON\",\"toBaseFactor\":12000}"))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.toBaseFactor").value(12000))
                .andReturn();
        String conversionId = objectMapper.readTree(added.getResponse().getContentAsString())
                .at("/data/id").asText();

        mockMvc.perform(MockMvcRequestBuilders.delete(
                        "/api/v1/catalog/skus/" + skuId + "/unit-conversions/" + conversionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/skus/" + skuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.conversions.length()").value(2));
    }


    @Test
    void staffCatalogResponseDoesNotExposePurchaseOrMinimumSellingPrices() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-cost-visibility");
        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sensitive Cost Product\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        String skuBody = """
                {
                  "skuCode":"COST-1",
                  "displayName":"Sensitive cost item",
                  "baseUnitCode":"PCS",
                  "defaultUnitCode":"PCS",
                  "defaultUnitToBaseFactor":1,
                  "purchasePrice":40,
                  "sellingPrice":60,
                  "minimumSellingPrice":55,
                  "gstRate":0,
                  "taxInclusive":true
                }
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        UserAccount staff = users.save(new UserAccount(
                "Catalog Staff", "catalog-staff-" + UUID.randomUUID() + "@example.com",
                null, passwordEncoder.encode("CatalogStaffPassword123!"), false));
        Shop shop = shops.findById(owner.shopId()).orElseThrow();
        memberships.save(new ShopMembership(
                shop, staff, ShopRole.STAFF, users.findById(owner.userId()).orElseThrow()));
        String staffToken = tokenService.issueAccessToken(
                staff.getId(), shop.getId(), Set.of("STAFF"), staff.getTokenVersion());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/skus/" + skuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.purchasePrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.minimumSellingPrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.sellingPrice").value(60));
    }


    @Test
    void primaryBarcodeCanBeChangedAndIsReassignedWhenDeactivated() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "catalog-primary-barcode");
        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Barcode Product\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        String skuBody = """
                {
                  "skuCode":"BARCODE-SKU",
                  "displayName":"Barcode SKU",
                  "baseUnitCode":"PCS",
                  "defaultUnitCode":"PCS",
                  "defaultUnitToBaseFactor":1,
                  "sellingPrice":25,
                  "gstRate":0,
                  "taxInclusive":true,
                  "barcode":"BARCODE001",
                  "barcodeType":"INTERNAL"
                }
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        MvcResult barcodeResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/skus/" + skuId + "/barcodes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"barcode\":\"BARCODE002\",\"barcodeType\":\"INTERNAL\",\"primary\":true}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String newPrimaryId = objectMapper.readTree(barcodeResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/skus/" + skuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.barcodes[0].barcode").value("BARCODE002"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.barcodes[0].primary").value(true));

        mockMvc.perform(MockMvcRequestBuilders.delete(
                        "/api/v1/catalog/skus/" + skuId + "/barcodes/" + newPrimaryId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/catalog/skus/" + skuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.barcodes[0].barcode").value("BARCODE001"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.barcodes[0].primary").value(true));
    }


    @Test
    void supplierProcurementReceivingInvoicePaymentReturnAndPriceComparisonWorkEndToEnd() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "procurement-flow");

        MvcResult productResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/catalog/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Procurement Rice\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String productId = objectMapper.readTree(productResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        String skuBody = """
                {"skuCode":"PROC-RICE-1KG","displayName":"Rice 1 kg",
                 "baseUnitCode":"G","defaultUnitCode":"PACKET","defaultUnitToBaseFactor":1000,
                 "purchasePrice":8,"sellingPrice":12,"gstRate":0,"taxInclusive":true}
                """;
        MvcResult skuResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/catalog/products/" + productId + "/skus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(skuBody))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String skuId = objectMapper.readTree(skuResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        MvcResult supplierResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hyderabad Rice Traders\",\"phone\":\"+919876540001\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String supplierId = objectMapper.readTree(supplierResult.getResponse().getContentAsString())
                .at("/data/id").asText();

        String orderBody = """
                {"supplierId":"%s","expectedDate":"2027-01-05",
                 "items":[{"skuId":"%s","unitCode":"PACKET","quantity":10,"quotedUnitPrice":8}]}
                """.formatted(supplierId, skuId);
        MvcResult orderResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/purchase-orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String orderId = objectMapper.readTree(orderResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        String orderItemId = objectMapper.readTree(orderResult.getResponse().getContentAsString())
                .at("/data/items/0/id").asText();

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/purchase-orders/" + orderId + "/place")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("ORDERED"));

        String receiptBody = """
                {"items":[{"purchaseOrderItemId":"%s","acceptedQuantity":6,
                           "rejectedQuantity":1,"rejectionReason":"Damaged outer packaging"}]}
                """.formatted(orderItemId);
        MvcResult receiptResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/procurement/purchase-orders/" + orderId + "/receipts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(receiptBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.postingStatus").value("PENDING"))
                .andReturn();
        String receiptId = objectMapper.readTree(receiptResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        String receiptPostingBody = """
                {"goodsReceiptId":"%s","batches":[{"purchaseOrderItemId":"%s",
                 "receivedDate":"2026-12-27","expiryDate":"2027-12-27","batchNumber":"LOT-PROC-001"}]}
                """.formatted(receiptId, orderItemId);

        // First attempt deliberately fails because supplier invoice landed cost has not yet been recorded.
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/receipts/post")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(receiptPostingBody))
                .andExpect(MockMvcResultMatchers.status().isConflict());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/inventory/receipts/" + receiptId + "/posting-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("FAILED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.attempts").value(1))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.failure_reason").isNotEmpty());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/purchase-orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("PARTIALLY_RECEIVED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.items[0].acceptedQuantity").value(6))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.items[0].remainingQuantity").value(4));

        String invoiceBody = """
                {"supplierId":"%s","purchaseOrderId":"%s","supplierInvoiceNumber":"INV-PROC-001",
                 "invoiceDate":"2026-12-25","dueDate":"2027-01-25","additionalCharges":6,
                 "items":[{"skuId":"%s","unitCode":"PACKET","quantity":6,"unitPrice":9,
                          "discountAmount":0,"taxRate":0,"taxAmount":0,"taxRecoverable":false}]}
                """.formatted(supplierId, orderId, skuId);
        MvcResult invoiceResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/purchase-invoices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(invoiceBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.totalAmount").value(60))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.items[0].purchaseOrderItemId").value(orderItemId))
                .andReturn();
        String invoiceId = objectMapper.readTree(invoiceResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        String invoiceItemId = objectMapper.readTree(invoiceResult.getResponse().getContentAsString())
                .at("/data/items/0/id").asText();

        // Force a failure after batch and cost-layer inserts to prove the stock transaction rolls back atomically.
        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION test_fail_goods_receipt_movement() RETURNS trigger AS $$
                BEGIN
                  IF NEW.reference_type='GOODS_RECEIPT' THEN RAISE EXCEPTION 'forced posting failure for rollback test'; END IF;
                  RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);
        jdbcTemplate.execute("CREATE TRIGGER trg_test_fail_goods_receipt_movement BEFORE INSERT ON stock_movements FOR EACH ROW EXECUTE FUNCTION test_fail_goods_receipt_movement()");
        try {
            mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/receipts/post")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                            .contentType(MediaType.APPLICATION_JSON).content(receiptPostingBody))
                    .andExpect(MockMvcResultMatchers.status().isInternalServerError());
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_test_fail_goods_receipt_movement ON stock_movements");
            jdbcTemplate.execute("DROP FUNCTION IF EXISTS test_fail_goods_receipt_movement()");
        }
        Integer rolledBackBatches = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM inventory_batches WHERE shop_id=? AND source_type='PURCHASE_RECEIPT' AND source_id=?
                """, Integer.class, owner.shopId(), UUID.fromString(receiptId));
        Integer rolledBackCostLayers = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM inventory_cost_layers WHERE shop_id=? AND source_type='PURCHASE_RECEIPT' AND source_id=?
                """, Integer.class, owner.shopId(), UUID.fromString(receiptId));
        assertThat(rolledBackBatches).isZero();
        assertThat(rolledBackCostLayers).isZero();
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/inventory/receipts/" + receiptId + "/posting-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("FAILED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.attempts").value(2));

        // Retry after both failures. Concurrent requests must serialize on the receipt row.
        ExecutorService postingPool = Executors.newFixedThreadPool(4);
        CountDownLatch startPosting = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> concurrentAttempts = new ArrayList<>();
            for (int attempt = 0; attempt < 4; attempt++) {
                concurrentAttempts.add(postingPool.submit(() -> {
                    startPosting.await();
                    return mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/receipts/post")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                            .contentType(MediaType.APPLICATION_JSON).content(receiptPostingBody)).andReturn();
                }));
            }
            startPosting.countDown();
            for (Future<MvcResult> attempt : concurrentAttempts) {
                MvcResult result = attempt.get();
                assertThat(result.getResponse().getStatus()).isEqualTo(200);
                assertThat(objectMapper.readTree(result.getResponse().getContentAsString()).at("/data/status").asText())
                        .isEqualTo("POSTED");
            }
        } finally {
            postingPool.shutdownNow();
        }
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/receipts/post")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(receiptPostingBody))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.alreadyPosted").value(true));
        Integer receiptMovementCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM stock_movements
                WHERE shop_id=? AND reference_type='GOODS_RECEIPT' AND reference_id=?
                """, Integer.class, owner.shopId(), UUID.fromString(receiptId));
        assertThat(receiptMovementCount).isEqualTo(1);
        BigDecimal receiptBalance = jdbcTemplate.queryForObject(
                "SELECT quantity_on_hand FROM inventory_balances WHERE shop_id=? AND sku_id=?",
                BigDecimal.class, owner.shopId(), UUID.fromString(skuId));
        assertThat(receiptBalance).isEqualByComparingTo("6000.000000");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/inventory/receipts/" + receiptId + "/posting-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("POSTED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.attempts").value(3));

        String paymentBody = """
                {"paymentDate":"2026-12-25","paymentMethod":"UPI","amount":30,
                 "allocations":[{"purchaseInvoiceId":"%s","amount":25}]}
                """.formatted(invoiceId);
        mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/procurement/suppliers/" + supplierId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(paymentBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.unallocatedAdvance").value(5));

        String returnBody = """
                {"returnDate":"2026-12-25","reasonCode":"DAMAGED",
                 "reason":"Damaged in transit",
                 "items":[{"purchaseInvoiceItemId":"%s","quantity":1}]}
                """.formatted(invoiceItemId);
        MvcResult returnResult = mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/procurement/purchase-invoices/" + invoiceId + "/returns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(returnBody))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.creditAmount").value(9))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.postingStatus").value("PENDING"))
                .andReturn();
        String returnId = objectMapper.readTree(returnResult.getResponse().getContentAsString())
                .at("/data/id").asText();
        String returnItemId = objectMapper.readTree(returnResult.getResponse().getContentAsString())
                .at("/data/items/0/id").asText();

        // Pending return credit is not applied to supplier balances until physical dispatch succeeds.
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/purchase-invoices/" + invoiceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.outstandingAmount").value(35));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/suppliers/" + supplierId + "/balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.outstandingPayable").value(35))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.unallocatedAdvances").value(5))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.supplierCreditBalance").value(0));

        MvcResult batchesResult = mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/inventory/skus/" + skuId + "/batches")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk()).andReturn();
        String batchId = objectMapper.readTree(batchesResult.getResponse().getContentAsString()).at("/data/0/id").asText();
        String returnPostingBody = """
                {"purchaseReturnId":"%s","items":[{"purchaseReturnItemId":"%s","batchId":"%s","quantity":1000}]}
                """.formatted(returnId, returnItemId, batchId);
        String invalidReturnPostingBody = """
                {"purchaseReturnId":"%s","items":[{"purchaseReturnItemId":"%s","batchId":"%s","quantity":1000}]}
                """.formatted(returnId, returnItemId, UUID.randomUUID());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/purchase-returns/post")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(invalidReturnPostingBody))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/inventory/purchase-returns/" + returnId + "/posting-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("FAILED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.attempts").value(1))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.failure_reason").isNotEmpty());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/purchase-returns/post")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(returnPostingBody))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("POSTED"));
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/inventory/purchase-returns/post")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(returnPostingBody))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.alreadyPosted").value(true));
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/inventory/purchase-returns/" + returnId + "/posting-status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("POSTED"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.attempts").value(2));
        BigDecimal balanceAfterReturn = jdbcTemplate.queryForObject(
                "SELECT quantity_on_hand FROM inventory_balances WHERE shop_id=? AND sku_id=?",
                BigDecimal.class, owner.shopId(), UUID.fromString(skuId));
        assertThat(balanceAfterReturn).isEqualByComparingTo("5000.000000");

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/purchase-invoices/" + invoiceId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.outstandingAmount").value(26));
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/suppliers/" + supplierId + "/balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.outstandingPayable").value(26));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/price-comparison?skuId=" + skuId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].landedCostPerBaseUnit").value(0.01))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data[0].baseUnitCode").value("G"));

        String excessiveReturn = """
                {"returnDate":"2026-12-25","reasonCode":"OTHER",
                 "items":[{"purchaseInvoiceItemId":"%s","quantity":6}]}
                """.formatted(invoiceItemId);
        mockMvc.perform(MockMvcRequestBuilders.post(
                        "/api/v1/procurement/purchase-invoices/" + invoiceId + "/returns")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content(excessiveReturn))
                .andExpect(MockMvcResultMatchers.status().isConflict());
    }


    @Test
    void procurementMigrationCreatesExpectedTablesIndexesAndShopScopedForeignKeys() {
        Integer indexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname='public' AND indexname IN (" +
                        "'idx_suppliers_shop_status_name','uq_suppliers_active_phone'," +
                        "'idx_purchase_orders_shop_supplier_date','idx_po_items_order','idx_po_items_sku'," +
                        "'idx_goods_receipts_order_date','idx_receipt_items_order_item'," +
                        "'uq_purchase_invoice_supplier_number','idx_purchase_invoices_shop_supplier_date'," +
                        "'idx_purchase_invoice_items_sku','idx_supplier_payments_supplier_date'," +
                        "'idx_supplier_payment_allocations_invoice','idx_purchase_returns_invoice'," +
                        "'idx_purchase_return_items_invoice_line')",
                Integer.class);
        assertThat(indexCount).isEqualTo(14);

        Integer compositeForeignKeyCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint WHERE conname IN (" +
                        "'fk_purchase_orders_supplier','fk_po_items_order','fk_po_items_sku'," +
                        "'fk_goods_receipts_order','fk_receipt_items_receipt','fk_receipt_items_order_item'," +
                        "'fk_purchase_invoices_supplier','fk_purchase_invoices_order'," +
                        "'fk_purchase_invoice_items_invoice','fk_purchase_invoice_items_sku'," +
                        "'fk_supplier_payments_supplier','fk_supplier_payment_allocations_payment'," +
                        "'fk_supplier_payment_allocations_invoice','fk_purchase_returns_supplier'," +
                        "'fk_purchase_returns_invoice','fk_purchase_invoice_items_order_item','fk_purchase_return_items_return'," +
                        "'fk_purchase_return_items_invoice_line')",
                Integer.class);
        assertThat(compositeForeignKeyCount).isEqualTo(18);
    }

    @Test
    void staffCannotReadSensitivePurchaseFinancialDetails() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "procurement-role-owner");
        TestIdentity staff = createIdentity(ShopRole.STAFF, "procurement-role-staff");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/purchase-invoices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staff.token()))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staff.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Staff Must Not Create Supplier\"}"))
                .andExpect(MockMvcResultMatchers.status().isForbidden());
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest());
    }

    @Test
    void procurementRecordsAreIsolatedByShop() throws Exception {
        TestIdentity firstOwner = createIdentity(ShopRole.OWNER, "supplier-isolation-one");
        MvcResult created = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/procurement/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + firstOwner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Private Supplier\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String supplierId = objectMapper.readTree(created.getResponse().getContentAsString())
                .at("/data/id").asText();

        TestIdentity secondOwner = createIdentity(ShopRole.OWNER, "supplier-isolation-two");
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/procurement/suppliers/" + supplierId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + secondOwner.token()))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    void expensePaymentUpdatesExpenseStatusAndCreatesCashbookOutflow() throws Exception {
        TestIdentity owner = createIdentity(ShopRole.OWNER, "phase10-expense");
        MvcResult categoryResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/expenses/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Electricity\"}"))
                .andExpect(MockMvcResultMatchers.status().isCreated()).andReturn();
        String categoryId = objectMapper.readTree(categoryResult.getResponse().getContentAsString()).at("/data/id").asText();
        MvcResult expenseResult = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":\"" + categoryId + "\",\"expenseDate\":\"2026-12-25\",\"description\":\"Electricity\",\"amount\":1200.00}"))
                .andExpect(MockMvcResultMatchers.status().isCreated())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("UNPAID")).andReturn();
        String expenseId = objectMapper.readTree(expenseResult.getResponse().getContentAsString()).at("/data/id").asText();
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/expenses/" + expenseId + "/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentDate\":\"2026-12-25\",\"paymentMethod\":\"CASH\",\"amount\":500.00}"))
                .andExpect(MockMvcResultMatchers.status().isCreated());
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.status").value("PARTIALLY_PAID"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.data.dueAmount").value(700.00));
        Integer outflows = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cashbook_entries WHERE shop_id=? AND source_type='EXPENSE_PAYMENT' AND direction='OUT' AND amount=500.00", Integer.class, owner.shopId());
        assertThat(outflows).isEqualTo(1);
    }

    private TestIdentity createIdentity(ShopRole role, String suffix) {
        String email = suffix + "-" + UUID.randomUUID() + "@example.com";
        UserAccount user = users.save(new UserAccount("Test " + suffix, email, null,
                passwordEncoder.encode("ExistingPassword123!"), false));
        Shop shop = shops.save(new Shop("Shop " + suffix, null, null, null, "INR", "Asia/Kolkata", 4));
        memberships.save(new ShopMembership(shop, user, role, user));
        String token = tokenService.issueAccessToken(user.getId(), shop.getId(), Set.of(role.name()));
        return new TestIdentity(user.getId(), shop.getId(), email, token);
    }

    private record TestIdentity(UUID userId, UUID shopId, String email, String token) {}
}
