package com.boutique.manager.controller;

import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.NotificationMessage;
import com.boutique.manager.model.NotificationStatus;
import com.boutique.manager.model.Product;
import com.boutique.manager.model.StoreCategory;
import com.boutique.manager.repository.BoutiqueSettingsRepository;
import com.boutique.manager.repository.NotificationMessageRepository;
import com.boutique.manager.repository.ProductRepository;
import com.boutique.manager.repository.StoreCategoryRepository;
import com.boutique.manager.service.BoutiqueSettingsService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private StoreCategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private NotificationMessageRepository notificationRepository;
    @Autowired private BoutiqueSettingsService settingsService;
    @Autowired private BoutiqueSettingsRepository settingsRepository;

    @AfterEach
    void restoreSettings() {
        BoutiqueSettings settings = settingsRepository.findById(1L).orElseThrow();
        settings.setEmailNotificationsEnabled(false);
        settings.setOwnerEmail("");
        settingsRepository.save(settings);
    }

    @Test
    @WithMockUser(roles = "OWNER")
    void checkoutAndStatusChange_queueCustomerAndOwnerEmails() throws Exception {
        BoutiqueSettings settings = settingsService.getOrCreateEntity();
        settings.setEmailNotificationsEnabled(true);
        settings.setOwnerEmail("owner-notify@example.com");
        settingsRepository.save(settings);

        Product product = seedProduct("NOTIFY-" + System.nanoTime(), 3);
        String body = """
                {"customerName":"Notify Buyer","customerPhone":"9876500099",
                 "customerEmail":"buyer-notify@example.com",
                 "deliveryType":"PICKUP","paymentMode":"COD",
                 "items":[{"productId":%d,"quantity":1}]}
                """.formatted(product.getId());

        String json = mockMvc.perform(post("/api/store/checkout")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerEmail").value("buyer-notify@example.com"))
                .andReturn().getResponse().getContentAsString();

        String orderNumber = JsonPath.read(json, "$.orderNumber");
        Number orderId = JsonPath.read(json, "$.id");

        List<NotificationMessage> queued = notificationsFor(orderNumber);
        assertThat(queued).hasSize(2);
        assertThat(queued).extracting(NotificationMessage::getRecipient)
                .containsExactlyInAnyOrder("buyer-notify@example.com", "owner-notify@example.com");
        assertThat(queued).allMatch(m -> m.getStatus() == NotificationStatus.PENDING);
        assertThat(queued).allMatch(m -> m.getSubject() != null && m.getSubject().contains(orderNumber));

        mockMvc.perform(patch("/api/admin/store/orders/" + orderId.longValue() + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("CONFIRMED"));

        List<NotificationMessage> afterStatusChange = notificationsFor(orderNumber);
        assertThat(afterStatusChange).hasSize(3);
        assertThat(afterStatusChange)
                .anyMatch(m -> "buyer-notify@example.com".equals(m.getRecipient())
                        && m.getSubject() != null
                        && m.getSubject().toLowerCase().contains("confirmed"));

        // The delivery worker is disabled in tests, so the rows remain queued
        // and are visible to the owner in the delivery log.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/admin/store/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    void checkoutWithoutEmail_onlyQueuesNothingForCustomerButOwnerStillGetsAlert() throws Exception {
        BoutiqueSettings settings = settingsService.getOrCreateEntity();
        settings.setEmailNotificationsEnabled(true);
        settings.setOwnerEmail("owner-notify@example.com");
        settingsRepository.save(settings);

        Product product = seedProduct("NOTIFY-NOEMAIL-" + System.nanoTime(), 2);
        String body = """
                {"customerName":"No Email Buyer","customerPhone":"9876500098",
                 "deliveryType":"PICKUP","paymentMode":"COD",
                 "items":[{"productId":%d,"quantity":1}]}
                """.formatted(product.getId());

        String json = mockMvc.perform(post("/api/store/checkout")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String orderNumber = JsonPath.read(json, "$.orderNumber");
        List<NotificationMessage> queued = notificationsFor(orderNumber);
        assertThat(queued).hasSize(1);
        assertThat(queued.get(0).getRecipient()).isEqualTo("owner-notify@example.com");
    }

    private List<NotificationMessage> notificationsFor(String orderNumber) {
        return notificationRepository.findAll().stream()
                .filter(m -> orderNumber.equals(m.getRelatedOrder()))
                .toList();
    }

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
}
