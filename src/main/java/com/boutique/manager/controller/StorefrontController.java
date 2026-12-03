package com.boutique.manager.controller;

import com.boutique.manager.dto.*;
import com.boutique.manager.service.StorefrontService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.boutique.manager.security.CurrentUserService;

import java.util.Map;

/**
 * Public storefront API (permitAll). Browse Airaa's catalog, add to bag,
 * checkout ready-made orders, and track custom tailoring orders.
 */
@RestController
@RequestMapping("/api/store")
public class StorefrontController {

    private final StorefrontService storefrontService;
    private final CurrentUserService currentUserService;

    public StorefrontController(StorefrontService storefrontService, CurrentUserService currentUserService) {
        this.storefrontService = storefrontService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/home")
    public Map<String, Object> home() {
        return storefrontService.getHome();
    }

    @GetMapping("/categories")
    public java.util.List<StoreCategoryDto> categories() {
        return storefrontService.listActiveCategories();
    }

    @GetMapping("/products")
    public PagedResponse<ProductDto> products(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Double minPrice,
            @RequestParam(required = false) Double maxPrice,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return storefrontService.listProducts(category, search, minPrice, maxPrice, sort, page, size);
    }

    @GetMapping("/products/{id}")
    public ProductDto product(@PathVariable Long id) {
        return storefrontService.getProduct(id);
    }

    @PostMapping("/checkout")
    public ResponseEntity<ShopOrderDto> checkout(@Valid @RequestBody ShopCheckoutRequest request,
                                                 Authentication authentication) {
        Long customerId = currentUserService.currentCustomerIdOrNull(authentication);
        ShopOrderDto order = storefrontService.checkout(request, customerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(order);
    }

    @GetMapping("/track-tailoring")
    public TailoringTrackDto trackTailoring(@RequestParam String orderNumber, @RequestParam String phone) {
        return storefrontService.trackTailoring(orderNumber, phone);
    }

    /** Scannable UPI QR for the shop (optionally for a specific amount). */
    @GetMapping("/upi-qr")
    public Map<String, Object> upiQr(@RequestParam(required = false) Double amount,
                                     @RequestParam(required = false) String note) {
        String dataUri = storefrontService.upiQrForAmount(amount, note);
        return dataUri == null ? Map.of("available", false) : Map.of("available", true, "upiQrDataUri", dataUri);
    }

    /** Which payment methods are currently enabled (UPI, Razorpay card, COD). */
    @GetMapping("/payment-options")
    public PaymentOptionsDto paymentOptions() {
        return storefrontService.paymentOptions();
    }

    /** Customer submits the UTR/reference after paying a UPI QR. */
    @PostMapping("/orders/{orderNumber}/payment-reference")
    public ShopOrderDto submitUpiReference(@PathVariable String orderNumber,
                                           @Valid @RequestBody UpiPaymentReferenceRequest request) {
        return storefrontService.submitUpiReference(orderNumber, request.customerPhone(), request.reference());
    }

    /** Creates a Razorpay order for the secure card checkout. */
    @PostMapping("/payments/razorpay/create")
    public RazorpayOrderResponse createRazorpayOrder(@Valid @RequestBody RazorpayOrderRequest request) {
        return storefrontService.createRazorpayOrder(request.orderNumber(), request.customerPhone());
    }

    /** Verifies Razorpay's signature and marks the local order paid. */
    @PostMapping("/payments/razorpay/verify")
    public ShopOrderDto verifyRazorpayPayment(@Valid @RequestBody RazorpayVerifyRequest request) {
        return storefrontService.verifyRazorpayPayment(request.orderNumber(), request.customerPhone(),
                request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature());
    }

    @GetMapping("/settings")
    public PublicSettingsDto settings() {
        return storefrontService.settings();
    }
}
