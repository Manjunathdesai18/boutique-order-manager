package com.boutique.manager.controller;

import com.boutique.manager.dto.*;
import com.boutique.manager.model.ShopOrderStatus;
import com.boutique.manager.model.ShopPaymentStatus;
import com.boutique.manager.service.AdminStoreService;
import com.boutique.manager.service.StorefrontService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Owner Storefront CMS. Role-restricted to OWNER / STAFF in SecurityConfig.
 */
@RestController
@RequestMapping("/api/admin/store")
public class AdminStoreController {

    private final AdminStoreService adminStoreService;
    private final StorefrontService storefrontService;

    public AdminStoreController(AdminStoreService adminStoreService, StorefrontService storefrontService) {
        this.adminStoreService = adminStoreService;
        this.storefrontService = storefrontService;
    }

    // ---------------- Products ----------------

    @GetMapping("/products")
    public List<ProductDto> products() {
        return adminStoreService.listProducts();
    }

    @GetMapping("/products/{id}")
    public ProductDto product(@PathVariable Long id) {
        return adminStoreService.getProduct(id);
    }

    @PostMapping("/products")
    public ResponseEntity<ProductDto> createProduct(@Valid @RequestBody ProductRequest request) {
        return ResponseEntity.ok(adminStoreService.createProduct(request));
    }

    @PutMapping("/products/{id}")
    public ProductDto updateProduct(@PathVariable Long id, @RequestBody ProductRequest request) {
        return adminStoreService.updateProduct(id, request);
    }

    @DeleteMapping("/products/{id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable Long id) {
        adminStoreService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }

    /** Multi-image upload (multipart). Field name: files (or file). */
    @PostMapping("/products/{id}/images")
    public ProductDto uploadProductImages(@PathVariable Long id,
                                          @RequestParam(value = "files", required = false) List<MultipartFile> files,
                                          @RequestParam(value = "file", required = false) MultipartFile file) {
        List<MultipartFile> all = new java.util.ArrayList<>();
        if (files != null) all.addAll(files);
        if (file != null) all.add(file);
        return adminStoreService.uploadProductImages(id, all);
    }

    @PostMapping("/products/{id}/images/{imageId}/primary")
    public ProductDto setPrimaryImage(@PathVariable Long id, @PathVariable Long imageId) {
        return adminStoreService.setPrimaryImage(id, imageId);
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    public ProductDto deleteProductImage(@PathVariable Long id, @PathVariable Long imageId) {
        return adminStoreService.deleteProductImage(id, imageId);
    }

    // ---------------- Categories ----------------

    @GetMapping("/categories")
    public List<StoreCategoryDto> categories() {
        return adminStoreService.listCategories();
    }

    @PostMapping("/categories")
    public ResponseEntity<StoreCategoryDto> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ResponseEntity.ok(adminStoreService.createCategory(request));
    }

    @PutMapping("/categories/{id}")
    public StoreCategoryDto updateCategory(@PathVariable Long id, @RequestBody CategoryRequest request) {
        return adminStoreService.updateCategory(id, request);
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable Long id) {
        adminStoreService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/categories/{id}/image")
    public StoreCategoryDto uploadCategoryImage(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return adminStoreService.uploadCategoryImage(id, file);
    }

    // ---------------- Hero banners ----------------

    @GetMapping("/banners")
    public List<HeroBannerDto> banners() {
        return adminStoreService.listBanners();
    }

    @PostMapping("/banners")
    public ResponseEntity<HeroBannerDto> createBanner(@RequestBody BannerRequest request) {
        return ResponseEntity.ok(adminStoreService.createBanner(request));
    }

    @PutMapping("/banners/{id}")
    public HeroBannerDto updateBanner(@PathVariable Long id, @RequestBody BannerRequest request) {
        return adminStoreService.updateBanner(id, request);
    }

    @PatchMapping("/banners/{id}/toggle")
    public HeroBannerDto toggleBanner(@PathVariable Long id) {
        return adminStoreService.toggleBanner(id);
    }

    @PostMapping("/banners/{id}/media")
    public HeroBannerDto uploadBannerMedia(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return adminStoreService.uploadBannerMedia(id, file);
    }

    @DeleteMapping("/banners/{id}")
    public ResponseEntity<Void> deleteBanner(@PathVariable Long id) {
        adminStoreService.deleteBanner(id);
        return ResponseEntity.noContent().build();
    }

    // ---------------- Online shop orders ----------------

    @GetMapping("/orders")
    public PagedResponse<ShopOrderDto> orders(@RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return storefrontService.listShopOrders(PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100)));
    }

    @PatchMapping("/orders/{id}/status")
    public ShopOrderDto updateOrderStatus(@PathVariable Long id, @RequestBody Map<String, String> payload) {
        String value = payload.getOrDefault("status", payload.getOrDefault("orderStatus", ""));
        return storefrontService.updateShopOrderStatus(id, parseOrderStatus(value));
    }

    @PatchMapping("/orders/{id}/payment-status")
    public ShopOrderDto updatePaymentStatus(@PathVariable Long id, @RequestBody Map<String, String> payload) {
        String value = payload.getOrDefault("paymentStatus", payload.getOrDefault("status", ""));
        return storefrontService.updateShopOrderPaymentStatus(id, parsePaymentStatus(value));
    }

    private ShopOrderStatus parseOrderStatus(String value) {
        try {
            return ShopOrderStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Order status must be one of PLACED/CONFIRMED/PACKED/SHIPPED/DELIVERED/CANCELLED.");
        }
    }

    private ShopPaymentStatus parsePaymentStatus(String value) {
        try {
            return ShopPaymentStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Payment status must be PENDING, AWAITING_VERIFICATION or PAID.");
        }
    }
}
