package com.boutique.manager.controller;

import com.boutique.manager.dto.*;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.Order;
import com.boutique.manager.model.Product;
import com.boutique.manager.model.WishlistItem;
import com.boutique.manager.repository.*;
import com.boutique.manager.security.CurrentUserService;
import com.boutique.manager.service.CustomerService;
import com.boutique.manager.service.OrderService;
import com.boutique.manager.service.StorefrontService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * ROLE_CUSTOMER portal. Strictly scoped to the logged-in customer's own
 * profile, tailoring orders, shop orders and wishlist.
 */
@RestController
@RequestMapping("/api/customer")
@Transactional(readOnly = true)
public class CustomerPortalController {

    private final CurrentUserService currentUserService;
    private final CustomerService customerService;
    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final StorefrontService storefrontService;
    private final ProductRepository productRepository;
    private final WishlistItemRepository wishlistItemRepository;

    public CustomerPortalController(CurrentUserService currentUserService,
                                    CustomerService customerService,
                                    CustomerRepository customerRepository,
                                    OrderRepository orderRepository,
                                    OrderService orderService,
                                    StorefrontService storefrontService,
                                    ProductRepository productRepository,
                                    WishlistItemRepository wishlistItemRepository) {
        this.currentUserService = currentUserService;
        this.customerService = customerService;
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.storefrontService = storefrontService;
        this.productRepository = productRepository;
        this.wishlistItemRepository = wishlistItemRepository;
    }

    // ---------------- Tailoring orders ----------------

    @GetMapping("/tailoring-orders")
    public PagedResponse<OrderResponse> tailoringOrders(Authentication authentication,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "10") int size) {
        Long customerId = currentUserService.requireCustomerId(authentication);
        Page<Order> result = orderRepository.findByCustomerId(customerId,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100),
                        Sort.by("orderDate").descending().and(Sort.by("id").descending())));
        List<OrderResponse> content = result.getContent().stream()
                .map(o -> orderService.getOrderById(o.getId()))
                .collect(Collectors.toList());
        return new PagedResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    /** Visual stepper stages for a customer's own tailoring order. */
    @GetMapping("/tailoring-orders/{id}")
    public OrderResponse tailoringOrder(Authentication authentication, @PathVariable Long id) {
        Long customerId = currentUserService.requireCustomerId(authentication);
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
        if (order.getCustomer() == null || !order.getCustomer().getId().equals(customerId)) {
            // 404, not 403: don't reveal other customers' order ids.
            throw new ResourceNotFoundException("Order not found with ID: " + id);
        }
        return orderService.getOrderById(id);
    }

    // ---------------- Shop orders ----------------

    @GetMapping("/shop-orders")
    public List<ShopOrderDto> shopOrders(Authentication authentication) {
        Long customerId = currentUserService.requireCustomerId(authentication);
        return storefrontService.listShopOrdersForCustomer(customerId);
    }

    // ---------------- Measurements ----------------

    @GetMapping("/measurements")
    public MeasurementDto measurements(Authentication authentication) {
        Long customerId = currentUserService.requireCustomerId(authentication);
        // Read-only saved measurement card.
        return customerService.getCustomerById(customerId).measurement();
    }

    // ---------------- Wishlist ----------------

    @GetMapping("/wishlist")
    public List<ProductDto> wishlist(Authentication authentication) {
        Long userId = currentUserService.requireUserId(authentication);
        return wishlistItemRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(w -> storefrontService.toDtoWithImages(w.getProduct()))
                .collect(Collectors.toList());
    }

    @Transactional
    @PostMapping("/wishlist/{productId}")
    public Map<String, Object> addWishlist(Authentication authentication, @PathVariable Long productId) {
        Long userId = currentUserService.requireUserId(authentication);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + productId));
        if (!wishlistItemRepository.existsByUserIdAndProductId(userId, productId)) {
            WishlistItem item = new WishlistItem();
            item.setUser(currentUserService.currentUser(authentication));
            item.setProduct(product);
            wishlistItemRepository.save(item);
        }
        return Map.of("wishlisted", true, "count", wishlistItemRepository.countByUserId(userId));
    }

    @Transactional
    @DeleteMapping("/wishlist/{productId}")
    public Map<String, Object> removeWishlist(Authentication authentication, @PathVariable Long productId) {
        Long userId = currentUserService.requireUserId(authentication);
        wishlistItemRepository.findByUserIdAndProductId(userId, productId)
                .ifPresent(wishlistItemRepository::delete);
        return Map.of("wishlisted", false, "count", wishlistItemRepository.countByUserId(userId));
    }
}
