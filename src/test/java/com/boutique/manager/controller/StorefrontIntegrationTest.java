package com.boutique.manager.controller;

import com.boutique.manager.model.*;
import com.boutique.manager.repository.*;
import com.boutique.manager.service.BoutiqueSettingsService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StorefrontIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private StoreCategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private BoutiqueSettingsService settingsService;
    @Autowired private BoutiqueSettingsRepository settingsRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    // ------------------------------------------------------------
    // 1. Public storefront access (no login)
    // ------------------------------------------------------------

    @Test
    void publicStorefront_home_isAccessibleWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/store/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.branding.name").value("Airaa"))
                .andExpect(jsonPath("$.categories").isArray())
                .andExpect(jsonPath("$.heroBanners").isArray());
    }

    @Test
    void publicStorefront_products_isAccessibleWithoutAuth_andPaginated() throws Exception {
        mockMvc.perform(get("/api/store/products").param("page", "0").param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    void seededAiraaCategories_andSampleProducts_exist() throws Exception {
        mockMvc.perform(get("/api/store/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name=='Sarees')]").exists())
                .andExpect(jsonPath("$[?(@.name=='Lehengas')]").exists())
                .andExpect(jsonPath("$[?(@.name=='Blouses')]").exists())
                .andExpect(jsonPath("$[?(@.name=='Bangles')]").exists())
                .andExpect(jsonPath("$[?(@.name=='Kids Wear')]").exists());

        mockMvc.perform(get("/api/store/products").param("size", "100"))
                .andExpect(jsonPath("$.totalElements").value(org.hamcrest.Matchers.greaterThanOrEqualTo(6)));
    }

    // ------------------------------------------------------------
    // 2. Atomic stock deduction on checkout
    // ------------------------------------------------------------

    @Test
    void checkout_deductsStockAtomically_andRejectsOverselling() throws Exception {
        Product product = seedProduct("CHECKOUT-" + System.nanoTime(), 3);

        String body = """
                {"customerName":"Test Buyer","customerPhone":"9876500001",
                 "deliveryType":"PICKUP","paymentMode":"COD",
                 "items":[{"productId":%d,"quantity":2}]}
                """.formatted(product.getId());

        mockMvc.perform(post("/api/store/checkout")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(org.hamcrest.Matchers.startsWith("SHOP-")))
                .andExpect(jsonPath("$.orderStatus").value("PLACED"));

        Product after = productRepository.findById(product.getId()).orElseThrow();
        assertThat(after.getStockQuantity()).isEqualTo(1);

        // Trying to buy 2 when only 1 is left must fail and NOT change stock.
        mockMvc.perform(post("/api/store/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerName":"Test Buyer","customerPhone":"9876500001",
                                 "deliveryType":"PICKUP","paymentMode":"COD",
                                 "items":[{"productId":%d,"quantity":2}]}
                                """.formatted(product.getId())))
                .andExpect(status().isBadRequest());

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockQuantity()).isEqualTo(1);
    }

    @Test
    void checkout_withDuplicateProductLines_aggregatesAgainstStock() throws Exception {
        Product product = seedProduct("DUP-" + System.nanoTime(), 3);
        String body = """
                {"customerName":"Dup Buyer","customerPhone":"9876500002",
                 "deliveryType":"PICKUP","paymentMode":"UPI",
                 "items":[{"productId":%d,"quantity":2},{"productId":%d,"quantity":2}]}
                """.formatted(product.getId(), product.getId());
        mockMvc.perform(post("/api/store/checkout").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()); // 4 wanted > 3 stock
        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockQuantity()).isEqualTo(3);
    }

    @Test
    @WithMockUser(roles = "OWNER")
    void upiCheckout_submitsReference_andOwnerMarksPaid() throws Exception {
        BoutiqueSettings settings = settingsService.getOrCreateEntity();
        String originalUpi = settings.getUpiId();
        String originalPayee = settings.getUpiPayeeName();
        settings.setUpiId("airaa.test@upi");
        settings.setUpiPayeeName("Airaa Test");
        settingsRepository.save(settings);

        try {
            Product product = seedProduct("UPI-" + System.nanoTime(), 2);
            String body = """
                    {"customerName":"UPI Buyer","customerPhone":"9876500003",
                     "deliveryType":"PICKUP","paymentMode":"UPI",
                     "items":[{"productId":%d,"quantity":1}]}
                    """.formatted(product.getId());

            String json = mockMvc.perform(post("/api/store/checkout")
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.paymentMode").value("UPI"))
                    .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                    .andExpect(jsonPath("$.upiQrDataUri").isNotEmpty())
                    .andReturn().getResponse().getContentAsString();

            String orderNumber = JsonPath.read(json, "$.orderNumber");
            Number orderId = JsonPath.read(json, "$.id");

            mockMvc.perform(post("/api/store/orders/" + orderNumber + "/payment-reference")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"customerPhone\":\"9876500003\",\"reference\":\"123456789012\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paymentStatus").value("AWAITING_VERIFICATION"))
                    .andExpect(jsonPath("$.paymentReference").value("123456789012"));

            // Wrong phone must not reveal or update the order.
            mockMvc.perform(post("/api/store/orders/" + orderNumber + "/payment-reference")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"customerPhone\":\"9000000000\",\"reference\":\"123456789012\"}"))
                    .andExpect(status().isNotFound());

            mockMvc.perform(patch("/api/admin/store/orders/" + orderId.longValue() + "/payment-status")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"paymentStatus\":\"PAID\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                    .andExpect(jsonPath("$.paidAt").isNotEmpty());
        } finally {
            BoutiqueSettings current = settingsRepository.findById(1L).orElseThrow();
            current.setUpiId(originalUpi);
            current.setUpiPayeeName(originalPayee);
            settingsRepository.save(current);
        }
    }

    @Test
    void publicSettings_neverExposeGatewayOrMailSecrets() throws Exception {
        BoutiqueSettings settings = settingsService.getOrCreateEntity();
        String originalKey = settings.getRazorpayKeyId();
        String originalSecret = settings.getRazorpayKeySecret();
        settings.setRazorpayKeyId("rzp_test_public");
        settings.setRazorpayKeySecret("rzp_test_super_secret");
        settingsRepository.save(settings);

        try {
            mockMvc.perform(get("/api/store/settings"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.shopName").exists())
                    .andExpect(jsonPath("$.otpRequired").isBoolean())
                    .andExpect(jsonPath("$.razorpayKeyId").doesNotExist())
                    .andExpect(jsonPath("$.razorpayKeySecret").doesNotExist())
                    .andExpect(jsonPath("$.smtpPassword").doesNotExist())
                    .andExpect(jsonPath("$.smsApiSecret").doesNotExist())
                    .andExpect(jsonPath("$.ownerEmail").doesNotExist());
        } finally {
            BoutiqueSettings current = settingsRepository.findById(1L).orElseThrow();
            current.setRazorpayKeyId(originalKey);
            current.setRazorpayKeySecret(originalSecret);
            settingsRepository.save(current);
        }
    }

    // ------------------------------------------------------------
    // 3. Product multi-image upload (owner CMS)
    // ------------------------------------------------------------

    @Test
    @WithMockUser(roles = "OWNER")
    void adminProductMultiImageUpload_setsPrimaryAndLists() throws Exception {
        Product product = seedProduct("UPLOAD-" + System.nanoTime(), 5);

        MockMultipartFile f1 = new MockMultipartFile("files", "a.png", "image/png", tinyPng());
        MockMultipartFile f2 = new MockMultipartFile("files", "b.jpg", "image/jpeg", tinyPng());

        mockMvc.perform(multipart("/api/admin/store/products/" + product.getId() + "/images").file(f1).file(f2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images.length()").value(2))
                .andExpect(jsonPath("$.primaryImageUrl").isNotEmpty());

        // public product now exposes images
        mockMvc.perform(get("/api/store/products/" + product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images.length()").value(2));
    }

    @Test
    @WithMockUser(roles = "OWNER")
    void adminProductMultiImageUpload_rejectsUnsupportedType() throws Exception {
        Product product = seedProduct("BADTYPE-" + System.nanoTime(), 5);
        MockMultipartFile evil = new MockMultipartFile("files", "x.svg", "image/svg+xml", "<svg/>".getBytes());
        mockMvc.perform(multipart("/api/admin/store/products/" + product.getId() + "/images").file(evil))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------
    // 4. Role isolation
    // ------------------------------------------------------------

    @Test
    @WithMockUser(roles = "TAILOR")
    void roleIsolation_tailorCannotAccessAdminStorefrontCMS() throws Exception {
        mockMvc.perform(get("/api/admin/store/products")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/store/orders")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/store/categories")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "TAILOR")
    void roleIsolation_tailorCannotAccessRevenueOrBilling() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders/export")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/customers")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void roleIsolation_customerCannotAccessAdminOrTailorPortal() throws Exception {
        mockMvc.perform(get("/api/admin/store/products")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dashboard/summary")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tailor/assignments")).andExpect(status().isForbidden());
    }

    @Test
    void roleIsolation_guestCannotAccessPortalsOrAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/store/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/customer/tailoring-orders")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tailor/assignments")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void roleIsolation_staffCanAccessAdminStorefrontCMS() throws Exception {
        mockMvc.perform(get("/api/admin/store/products")).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/store/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/store/orders")).andExpect(status().isOk());
    }

    // ------------------------------------------------------------
    // 5. CUSTOMER only sees own orders
    // ------------------------------------------------------------

    @Test
    void customerOnlySeesOwnOrders() throws Exception {
        Customer c1 = seedCustomer("Own A", "9000000001");
        Customer c2 = seedCustomer("Own B", "9000000002");
        seedOrder(c1, "ORD-TEST-" + System.nanoTime());
        seedOrder(c2, "ORD-TEST-" + System.nanoTime());

        String username = "cust-" + System.nanoTime();
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setFullName("Own A");
        user.setRole(UserRole.CUSTOMER);
        user.setActive(true);
        user.setCustomer(c1);
        appUserRepository.save(user);

        // log in via real session to populate SecurityContext with our username
        var session = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"secret123\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);

        mockMvc.perform(get("/api/customer/tailoring-orders").session(
                        (org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // another customer's order id is not reachable
        Long otherOrderId = orderRepository.findByCustomerIdOrderByOrderDateDesc(c2.getId()).get(0).getId();
        mockMvc.perform(get("/api/customer/tailoring-orders/" + otherOrderId)
                        .session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------

    private Product seedProduct(String sku, int stock) {
        StoreCategory category = new StoreCategory();
        category.setName("Cat " + sku);
        category.setSlug("cat-" + sku.toLowerCase());
        category.setDisplayOrder(0);
        category.setActive(true);
        StoreCategory savedCat = categoryRepository.save(category);

        Product p = new Product();
        p.setSku(sku);
        p.setName("Product " + sku);
        p.setSlug("prod-" + sku.toLowerCase());
        p.setCategory(savedCat);
        p.setMrp(1000.0);
        p.setSellingPrice(800.0);
        p.setStockQuantity(stock);
        p.setActive(true);
        p.setCreatedAt(LocalDateTime.now());
        return productRepository.save(p);
    }

    private Customer seedCustomer(String name, String phone) {
        Customer c = new Customer();
        c.setName(name);
        c.setPhone(phone);
        c.setAddress("");
        return customerRepository.save(c);
    }

    private void seedOrder(Customer customer, String orderNumber) {
        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setCustomer(customer);
        order.setGarmentType("Blouse");
        order.setSubtotalAmount(100.0);
        order.setTotalPrice(100.0);
        order.setAdvancePaid(0.0);
        order.setBalanceAmount(100.0);
        order.setOrderDate(java.time.LocalDate.now());
        order.setDeliveryDate(java.time.LocalDate.now().plusDays(7));
        order.setStatus(OrderStatus.RECEIVED);
        orderRepository.save(order);
    }

    private byte[] tinyPng() {
        // 1x1 transparent PNG
        return new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D,
                0x49, 0x48, 0x44, 0x52, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x06,
                0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89, 0x0D, 0x00, 0x00, 0x00, 0x0A,
                0x49, 0x44, 0x41, 0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00,
                0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
                (byte) 0xAE, 0x42, 0x60, (byte) 0x82
        };
    }
}
