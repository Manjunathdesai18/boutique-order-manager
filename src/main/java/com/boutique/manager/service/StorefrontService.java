package com.boutique.manager.service;

import com.boutique.manager.dto.*;
import com.boutique.manager.exception.PaymentGatewayException;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.*;
import com.boutique.manager.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class StorefrontService {

    public static final String BRAND_NAME = "Airaa";

    private final StoreCategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final HeroBannerRepository heroBannerRepository;
    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ShopOrderRepository shopOrderRepository;
    private final ShopOrderNumberGenerator shopOrderNumberGenerator;
    private final BoutiqueSettingsService settingsService;
    private final UpiQrService upiQrService;
    private final RazorpayService razorpayService;
    private final NotificationService notificationService;

    public StorefrontService(StoreCategoryRepository categoryRepository,
                             ProductRepository productRepository,
                             HeroBannerRepository heroBannerRepository,
                             OrderRepository orderRepository,
                             CustomerRepository customerRepository,
                             ShopOrderRepository shopOrderRepository,
                             ShopOrderNumberGenerator shopOrderNumberGenerator,
                             BoutiqueSettingsService settingsService,
                             UpiQrService upiQrService,
                             RazorpayService razorpayService,
                             NotificationService notificationService) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.heroBannerRepository = heroBannerRepository;
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.shopOrderRepository = shopOrderRepository;
        this.shopOrderNumberGenerator = shopOrderNumberGenerator;
        this.settingsService = settingsService;
        this.upiQrService = upiQrService;
        this.razorpayService = razorpayService;
        this.notificationService = notificationService;
    }

    // --------------------------------------------------------------
    // Home
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public Map<String, Object> getHome() {
        BoutiqueSettingsDto settings = settingsService.getSettings();
        Map<String, Object> branding = new LinkedHashMap<>();
        branding.put("name", BRAND_NAME);
        branding.put("shopName", settings.shopName());
        branding.put("shopTagline", settings.shopTagline());
        branding.put("subtitle", settings.shopTagline() != null && !settings.shopTagline().isBlank()
                ? settings.shopTagline() : "By " + BRAND_NAME + " Designs");
        branding.put("shopPhone", settings.shopPhone());
        branding.put("shopAddress", settings.shopAddress());
        branding.put("whatsappCountryCode", settings.whatsappCountryCode());
        branding.put("gstPercent", settings.gstPercent());
        branding.put("gstin", settings.gstin());
        branding.put("upiId", settings.upiId());
        branding.put("upiPayeeName", settings.upiPayeeName());
        branding.put("gstEnabled", settings.gstPercent() != null && settings.gstPercent() > 0);

        List<ProductDto> featured = productRepository.findByActiveTrueAndFeaturedTrueOrderByCreatedAtDesc().stream()
                .limit(8).map(this::toDtoWithImages).collect(Collectors.toList());
        List<ProductDto> latest = productRepository.findByActiveTrueOrderByCreatedAtDesc(PageRequest.of(0, 8)).stream()
                .map(this::toDtoWithImages).collect(Collectors.toList());

        Map<String, Object> home = new LinkedHashMap<>();
        home.put("branding", branding);
        home.put("categories", listActiveCategories());
        home.put("heroBanners", listActiveBanners());
        home.put("featuredProducts", featured);
        home.put("latestArrivals", latest);
        return home;
    }

    // --------------------------------------------------------------
    // Categories / banners (public reads)
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<StoreCategoryDto> listActiveCategories() {
        return categoryRepository.findAllByActiveTrueOrderByDisplayOrderAsc().stream()
                .map(this::toCategoryDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<HeroBannerDto> listActiveBanners() {
        return heroBannerRepository.findByActiveTrueOrderByDisplayOrderAsc().stream()
                .map(this::toBannerDto).collect(Collectors.toList());
    }

    // --------------------------------------------------------------
    // Products
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public PagedResponse<ProductDto> listProducts(String categorySlug, String search,
                                                  Double minPrice, Double maxPrice,
                                                  String sort, int page, int size) {
        String sortKey = sort == null ? "newest" : sort.toLowerCase(Locale.ROOT);
        Sort sorting = switch (sortKey) {
            case "price_asc" -> Sort.by("sellingPrice").ascending();
            case "price_desc" -> Sort.by("sellingPrice").descending();
            default -> Sort.by("createdAt").descending();
        };
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100), sorting);
        Page<Product> result = productRepository.searchActive(
                categorySlug, search, minPrice, maxPrice, pageable);
        List<ProductDto> content = result.getContent().stream().map(this::toDtoWithImages).collect(Collectors.toList());
        return new PagedResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    @Transactional(readOnly = true)
    public ProductDto getProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));
        if (!product.isActive()) {
            throw new ResourceNotFoundException("Product not found with ID: " + id);
        }
        return toDtoWithImages(product);
    }

    // --------------------------------------------------------------
    // Checkout (atomic stock deduction)
    // --------------------------------------------------------------

    @Transactional
    public ShopOrderDto checkout(ShopCheckoutRequest request, Long customerId) {
        if (request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("Your bag is empty.");
        }

        // Aggregate quantities per product first so a cart can't double-count
        // the same product against stock checks, and lock rows in id order to
        // avoid deadlocks under concurrent checkouts.
        Map<Long, Integer> wanted = new TreeMap<>();
        for (ShopOrderItemRequest item : request.items()) {
            int qty = item.quantity() == null ? 1 : item.quantity();
            if (qty < 1) throw new IllegalArgumentException("Quantity must be at least 1.");
            wanted.merge(item.productId(), qty, Integer::sum);
        }

        Map<Long, String> sizes = new HashMap<>();
        for (ShopOrderItemRequest item : request.items()) {
            sizes.putIfAbsent(item.productId(), item.selectedSize());
        }

        ShopDeliveryType deliveryType = parseDeliveryType(request.deliveryType());
        if (deliveryType == ShopDeliveryType.DELIVERY
                && (request.shippingAddress() == null || request.shippingAddress().isBlank())) {
            throw new IllegalArgumentException("Shipping address is required for home delivery.");
        }
        ShopPaymentMode paymentMode = parsePaymentMode(request.paymentMode());
        BoutiqueSettingsDto settings = settingsService.getSettings();
        if (paymentMode == ShopPaymentMode.UPI
                && (settings.upiId() == null || settings.upiId().isBlank())) {
            throw new IllegalArgumentException("UPI collection is not set up yet. Please choose pay at store.");
        }
        if (paymentMode == ShopPaymentMode.CARD && !settingsService.isRazorpayConfigured()) {
            throw new IllegalArgumentException("Online card payment is not enabled yet. Please choose UPI or pay at store.");
        }

        double subtotal = 0.0;
        List<ShopOrderItemDto> lineDtos = new ArrayList<>();
        List<PendingLine> pending = new ArrayList<>();

        for (Map.Entry<Long, Integer> entry : wanted.entrySet()) {
            Long productId = entry.getKey();
            int qty = entry.getValue();

            // PESSIMISTIC_WRITE lock on the product row inside this transaction.
            Product product = productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + productId));
            if (!product.isActive()) {
                throw new IllegalArgumentException("Product is no longer available: " + product.getName());
            }
            int available = product.getStockQuantity() == null ? 0 : product.getStockQuantity();
            if (qty > available) {
                throw new IllegalArgumentException("Only " + available + " left in stock for '" + product.getName() + "'.");
            }

            String size = sizes.get(productId);
            List<String> allowed = splitSizes(product.getAvailableSizes());
            if (!allowed.isEmpty() && size != null && !size.isBlank() && !allowed.contains(size)) {
                throw new IllegalArgumentException("Size '" + size + "' is not available for '" + product.getName() + "'.");
            }

            double unitPrice = product.getSellingPrice() == null ? 0.0 : product.getSellingPrice();
            double lineTotal = round2(unitPrice * qty);
            subtotal = round2(subtotal + lineTotal);

            // Decrement stock atomically (row is locked for this transaction).
            product.setStockQuantity(available - qty);
            productRepository.save(product);

            pending.add(new PendingLine(product, product.getName(), size, unitPrice, qty, lineTotal));
        }

        double gstPercent = settings.gstPercent() == null ? 0.0 : Math.max(0.0, settings.gstPercent());
        double gstAmount = round2(subtotal * gstPercent / 100.0);
        double total = round2(subtotal + gstAmount);

        Customer customer = null;
        if (customerId != null) {
            customer = customerRepository.findById(customerId).orElse(null);
        }

        ShopOrder order = new ShopOrder();
        order.setOrderNumber(shopOrderNumberGenerator.next());
        order.setCustomer(customer);
        order.setCustomerName(request.customerName().trim());
        order.setCustomerPhone(normalizePhone(request.customerPhone()));
        order.setCustomerEmail(request.customerEmail() != null ? request.customerEmail().trim().toLowerCase(Locale.ROOT) : "");
        order.setShippingAddress(request.shippingAddress() != null ? request.shippingAddress().trim() : "");
        order.setDeliveryType(deliveryType);
        order.setPaymentMode(paymentMode);
        order.setPaymentStatus(ShopPaymentStatus.PENDING);
        order.setPaymentGateway(paymentMode == ShopPaymentMode.UPI ? "UPI"
                : paymentMode == ShopPaymentMode.CARD ? "RAZORPAY" : null);
        order.setOrderStatus(ShopOrderStatus.PLACED);
        order.setSubtotalAmount(subtotal);
        order.setGstPercent(gstPercent);
        order.setGstAmount(gstAmount);
        order.setTotalAmount(total);
        order.setNotes(request.notes() != null ? request.notes().trim() : "");
        order.setCreatedAt(LocalDateTime.now());

        for (PendingLine line : pending) {
            ShopOrderItem item = new ShopOrderItem();
            item.setShopOrder(order);
            item.setProduct(line.product);
            item.setProductName(line.name);
            item.setSelectedSize(line.size);
            item.setUnitPrice(line.unitPrice);
            item.setQuantity(line.qty);
            item.setLineTotal(line.lineTotal);
            order.getItems().add(item);
        }

        ShopOrder saved = shopOrderRepository.save(order);
        notificationService.onOrderPlaced(saved);

        // Build response DTO (items already populated).
        List<ShopOrderItemDto> items = saved.getItems().stream()
                .map(i -> new ShopOrderItemDto(i.getId(), i.getProduct() != null ? i.getProduct().getId() : null,
                        i.getProductName(), i.getSelectedSize(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal()))
                .collect(Collectors.toList());

        String upiQr = null;
        if (paymentMode == ShopPaymentMode.UPI) {
            upiQr = upiQrService.generateUpiQrDataUri(settings.upiId(), settings.upiPayeeName(),
                    total, saved.getOrderNumber());
        }

        return new ShopOrderDto(saved.getId(), saved.getOrderNumber(),
                customer != null ? customer.getId() : null, saved.getCustomerName(), saved.getCustomerPhone(),
                saved.getCustomerEmail(), saved.getShippingAddress(), saved.getDeliveryType().name(),
                saved.getPaymentMode().name(), saved.getPaymentStatus().name(), saved.getOrderStatus().name(),
                saved.getSubtotalAmount(), saved.getGstPercent(), saved.getGstAmount(), saved.getTotalAmount(),
                saved.getNotes(), saved.getPaymentReference(), saved.getPaymentGateway(),
                saved.getPaymentSubmittedAt(), saved.getPaidAt(), saved.getCreatedAt(), items, upiQr);
    }

    // --------------------------------------------------------------
    // Shop order queries
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ShopOrderDto> listShopOrdersForCustomer(Long customerId) {
        return shopOrderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(this::toShopOrderDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PagedResponse<ShopOrderDto> listShopOrders(Pageable pageable) {
        Page<ShopOrder> page = shopOrderRepository.findAllByOrderByCreatedAtDesc(pageable);
        return new PagedResponse<>(
                page.getContent().stream().map(this::toShopOrderDto).collect(Collectors.toList()),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isLast());
    }

    @Transactional(readOnly = true)
    public ShopOrderDto getShopOrder(Long id) {
        return toShopOrderDto(shopOrderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shop order not found with ID: " + id)));
    }

    @Transactional
    public ShopOrderDto updateShopOrderStatus(Long id, ShopOrderStatus status) {
        ShopOrder order = shopOrderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shop order not found with ID: " + id));
        ShopOrderStatus previous = order.getOrderStatus();
        // Cancelled order restocks inventory (once).
        boolean restocking = status == ShopOrderStatus.CANCELLED && previous != ShopOrderStatus.CANCELLED;
        order.setOrderStatus(status);
        if (restocking) {
            restock(order);
        }
        ShopOrder saved = shopOrderRepository.save(order);
        notificationService.onOrderStatusChanged(saved, previous);
        return toShopOrderDto(saved);
    }

    @Transactional
    public ShopOrderDto updateShopOrderPaymentStatus(Long id, ShopPaymentStatus status) {
        ShopOrder order = shopOrderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shop order not found with ID: " + id));
        ShopPaymentStatus previous = order.getPaymentStatus();
        order.setPaymentStatus(status);
        if (status == ShopPaymentStatus.PAID) {
            if (order.getPaidAt() == null) order.setPaidAt(LocalDateTime.now());
        } else {
            order.setPaidAt(null);
        }
        ShopOrder saved = shopOrderRepository.save(order);
        notificationService.onPaymentStatusChanged(saved, previous);
        return toShopOrderDto(saved);
    }

    // --------------------------------------------------------------
    // Storefront payment options & verification
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public PaymentOptionsDto paymentOptions() {
        BoutiqueSettingsDto settings = settingsService.getSettings();
        boolean upiAvailable = settings.upiId() != null && !settings.upiId().isBlank();
        boolean cardAvailable = settingsService.isRazorpayConfigured();
        return new PaymentOptionsDto(
                new PaymentOptionsDto.UpiOption(upiAvailable,
                        upiAvailable ? settings.upiId() : "",
                        settings.upiPayeeName()),
                new PaymentOptionsDto.CardOption(cardAvailable, "RAZORPAY",
                        cardAvailable ? settings.razorpayKeyId() : null),
                true);
    }

    /** Customer submits the UTR/reference after paying the UPI QR. */
    @Transactional
    public ShopOrderDto submitUpiReference(String orderNumber, String phone, String reference) {
        ShopOrder order = requireOrderForPhone(orderNumber, phone);
        if (order.getPaymentMode() != ShopPaymentMode.UPI) {
            throw new IllegalArgumentException("This order is not a UPI order.");
        }
        if (order.getOrderStatus() == ShopOrderStatus.CANCELLED) {
            throw new IllegalArgumentException("This order was cancelled.");
        }
        if (order.getPaymentStatus() == ShopPaymentStatus.PAID) {
            return toShopOrderDto(order);
        }
        String ref = reference == null ? "" : reference.trim().replaceAll("\\s+", "");
        if (!ref.matches("[A-Za-z0-9-]{6,40}")) {
            throw new IllegalArgumentException("Enter the UPI reference / UTR number shown in your payment app.");
        }
        order.setPaymentReference(ref);
        order.setPaymentSubmittedAt(LocalDateTime.now());
        order.setPaymentGateway("UPI");
        order.setPaymentStatus(ShopPaymentStatus.AWAITING_VERIFICATION);
        ShopOrder saved = shopOrderRepository.save(order);
        notificationService.onUpiReferenceSubmitted(saved);
        return toShopOrderDto(saved);
    }

    /** Creates a Razorpay order so the browser can open the secure card checkout. */
    @Transactional
    public RazorpayOrderResponse createRazorpayOrder(String orderNumber, String phone) {
        ShopOrder order = requireOrderForPhone(orderNumber, phone);
        if (order.getPaymentMode() != ShopPaymentMode.CARD) {
            throw new IllegalArgumentException("This order is not a card order.");
        }
        if (order.getPaymentStatus() == ShopPaymentStatus.PAID) {
            throw new IllegalStateException("This order is already paid.");
        }
        if (order.getOrderStatus() == ShopOrderStatus.CANCELLED) {
            throw new IllegalArgumentException("This order was cancelled.");
        }
        BoutiqueSettingsService.RazorpayConfig config = settingsService.getRazorpayConfig()
                .orElseThrow(() -> new IllegalArgumentException("Online card payment is not enabled yet."));
        RazorpayService.RazorpayOrder gatewayOrder = razorpayService.createOrder(order, config);

        order.setPaymentGateway("RAZORPAY");
        order.setGatewayOrderId(gatewayOrder.id());
        shopOrderRepository.save(order);

        return new RazorpayOrderResponse(
                config.keyId(),
                gatewayOrder.id(),
                gatewayOrder.amountPaise(),
                gatewayOrder.currency(),
                order.getOrderNumber(),
                order.getCustomerName(),
                order.getCustomerPhone(),
                "Airaa order " + order.getOrderNumber());
    }

    /** Verifies Razorpay's HMAC signature and marks the order paid. */
    @Transactional
    public ShopOrderDto verifyRazorpayPayment(String orderNumber, String phone,
                                              String razorpayOrderId, String razorpayPaymentId,
                                              String razorpaySignature) {
        ShopOrder order = requireOrderForPhone(orderNumber, phone);
        if (order.getPaymentMode() != ShopPaymentMode.CARD) {
            throw new IllegalArgumentException("This order is not a card order.");
        }
        if (order.getPaymentStatus() == ShopPaymentStatus.PAID) {
            return toShopOrderDto(order);
        }
        if (order.getGatewayOrderId() != null && !order.getGatewayOrderId().isBlank()
                && !order.getGatewayOrderId().equals(razorpayOrderId)) {
            throw new PaymentGatewayException("The payment does not match this order. Please contact the studio.");
        }
        if (!razorpayService.verifyPaymentSignature(razorpayOrderId, razorpayPaymentId, razorpaySignature)) {
            throw new PaymentGatewayException("We could not verify that payment. If money was debited, contact the studio with your payment id.");
        }

        LocalDateTime now = LocalDateTime.now();
        order.setPaymentStatus(ShopPaymentStatus.PAID);
        order.setPaymentGateway("RAZORPAY");
        order.setGatewayOrderId(razorpayOrderId);
        order.setGatewayPaymentId(razorpayPaymentId);
        order.setPaymentReference(razorpayPaymentId);
        order.setPaymentSubmittedAt(now);
        order.setPaidAt(now);
        ShopOrder saved = shopOrderRepository.save(order);
        notificationService.onPaymentReceived(saved);
        return toShopOrderDto(saved);
    }

    private ShopOrder requireOrderForPhone(String orderNumber, String phone) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new IllegalArgumentException("Order number is required.");
        }
        ShopOrder order = shopOrderRepository.findByOrderNumber(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        String provided = normalizePhone(phone);
        if (provided.isBlank() || !provided.equals(order.getCustomerPhone())) {
            // Same message as "not found" so order numbers cannot be probed.
            throw new ResourceNotFoundException("Order not found.");
        }
        return order;
    }

    private void restock(ShopOrder order) {
        for (ShopOrderItem item : order.getItems()) {
            if (item.getProduct() == null) continue;
            productRepository.findByIdForUpdate(item.getProduct().getId()).ifPresent(p -> {
                int current = p.getStockQuantity() == null ? 0 : p.getStockQuantity();
                p.setStockQuantity(current + (item.getQuantity() == null ? 0 : item.getQuantity()));
                productRepository.save(p);
            });
        }
    }

    // --------------------------------------------------------------
    // Public tailoring order tracking
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public TailoringTrackDto trackTailoring(String orderNumber, String phone) {
        if (orderNumber == null || orderNumber.isBlank() || phone == null || phone.isBlank()) {
            throw new IllegalArgumentException("Order number and phone are required.");
        }
        Order order = orderRepository.findByOrderNumber(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("No order found for that number."));
        String phoneDigits = phone.replaceAll("\\D", "");
        String orderPhone = order.getCustomer() != null && order.getCustomer().getPhone() != null
                ? order.getCustomer().getPhone().replaceAll("\\D", "") : "";
        if (!orderPhone.equals(phoneDigits)) {
            // Same 404 as "no such order" so phone guessing reveals nothing.
            throw new ResourceNotFoundException("No order found for that number.");
        }
        boolean overdue = order.getStatus() != OrderStatus.DELIVERED
                && order.getDeliveryDate() != null && order.getDeliveryDate().isBefore(LocalDate.now());
        List<TailoringTrackDto.TrackItem> items = order.getItems().stream()
                .map(i -> new TailoringTrackDto.TrackItem(i.getId(), i.getGarmentType(), i.getQuantity(), i.getStatus().name()))
                .collect(Collectors.toList());
        // Mask customer name to first name + initial only; no address/notes/payments.
        String fullName = order.getCustomer() != null ? order.getCustomer().getName() : "";
        String maskedName = maskName(fullName);
        return new TailoringTrackDto(order.getOrderNumber(), maskedName, order.getStatus().name(),
                order.getOrderDate(), order.getTrialDate(), order.getDeliveryDate(), overdue, items);
    }

    // --------------------------------------------------------------
    // UPI QR for shop (pay any amount / balance)
    // --------------------------------------------------------------

    @Transactional(readOnly = true)
    public String upiQrForAmount(Double amount, String note) {
        BoutiqueSettingsDto settings = settingsService.getSettings();
        double amt = amount == null ? 0.0 : Math.max(0.0, amount);
        return upiQrService.generateUpiQrDataUri(settings.upiId(), settings.upiPayeeName(), amt,
                note == null || note.isBlank() ? BRAND_NAME : note);
    }

    @Transactional(readOnly = true)
    public PublicSettingsDto settings() {
        BoutiqueSettingsDto s = settingsService.getSettings();
        return new PublicSettingsDto(
                s.shopName(), s.shopTagline(), s.shopPhone(), s.shopAddress(),
                s.whatsappCountryCode(), s.gstPercent(), s.gstin(),
                s.upiId(), s.upiPayeeName(),
                Boolean.TRUE.equals(s.emailConfigured()),
                Boolean.TRUE.equals(s.otpEnabled()));
    }

    // --------------------------------------------------------------
    // Mappers
    // --------------------------------------------------------------

    public StoreCategoryDto toCategoryDto(StoreCategory c) {
        return new StoreCategoryDto(c.getId(), c.getName(), c.getSlug(), c.getImageUrl(), c.getDisplayOrder(), c.isActive());
    }

    public HeroBannerDto toBannerDto(HeroBanner b) {
        return new HeroBannerDto(b.getId(), b.getTitleCaption(),
                b.getMediaType() == null ? HeroMediaType.IMAGE.name() : b.getMediaType().name(),
                b.getMediaUrl(), b.getLinkCategorySlug(), b.isActive(), b.getDisplayOrder());
    }

    public ProductDto toDtoWithImages(Product p) {
        List<ProductImageDto> images = p.getImages().stream()
                .map(i -> new ProductImageDto(i.getId(), i.getImageUrl(), i.isPrimary(), i.getSortOrder()))
                .collect(Collectors.toList());
        String primary = images.stream().filter(ProductImageDto::primary).findFirst()
                .map(ProductImageDto::imageUrl).orElseGet(() -> images.isEmpty() ? null : images.get(0).imageUrl());
        int stock = p.getStockQuantity() == null ? 0 : p.getStockQuantity();
        return new ProductDto(
                p.getId(), p.getSku(), p.getName(), p.getSlug(),
                p.getCategory() != null ? p.getCategory().getId() : null,
                p.getCategory() != null ? p.getCategory().getName() : null,
                p.getCategory() != null ? p.getCategory().getSlug() : null,
                p.getDescription(), p.getFabricDetails(), p.getTags(),
                p.getMrp(), p.getSellingPrice(), stock, stock <= 0, stock > 0 && stock <= 3,
                splitSizes(p.getAvailableSizes()), p.isFeatured(), p.isActive(), primary, images,
                p.getCreatedAt(), p.getUpdatedAt());
    }

    public ShopOrderDto toShopOrderDto(ShopOrder o) {
        List<ShopOrderItemDto> items = o.getItems().stream()
                .map(i -> new ShopOrderItemDto(i.getId(), i.getProduct() != null ? i.getProduct().getId() : null,
                        i.getProductName(), i.getSelectedSize(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal()))
                .collect(Collectors.toList());
        return new ShopOrderDto(o.getId(), o.getOrderNumber(),
                o.getCustomer() != null ? o.getCustomer().getId() : null, o.getCustomerName(), o.getCustomerPhone(),
                o.getCustomerEmail(), o.getShippingAddress(), o.getDeliveryType().name(), o.getPaymentMode().name(),
                o.getPaymentStatus().name(), o.getOrderStatus().name(), o.getSubtotalAmount(),
                o.getGstPercent(), o.getGstAmount(), o.getTotalAmount(), o.getNotes(),
                o.getPaymentReference(), o.getPaymentGateway(), o.getPaymentSubmittedAt(),
                o.getPaidAt(), o.getCreatedAt(), items, null);
    }

    // --------------------------------------------------------------
    // helpers
    // --------------------------------------------------------------

    public static List<String> splitSizes(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }

    public static String slugify(String value) {
        if (value == null) return "";
        String slug = value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("(^-+)|(-+$)", "");
        return slug;
    }

    private static String normalizePhone(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("\\D", "");
        // keep last 10 digits if a country code was included
        if (digits.length() > 10) digits = digits.substring(digits.length() - 10);
        return digits;
    }

    private static String maskName(String name) {
        if (name == null || name.isBlank()) return "";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0];
        return parts[0] + " " + Character.toUpperCase(parts[1].charAt(0)) + ".";
    }

    private static ShopDeliveryType parseDeliveryType(String value) {
        if (value == null || value.isBlank()) return ShopDeliveryType.PICKUP;
        try {
            return ShopDeliveryType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Delivery type must be PICKUP or DELIVERY.");
        }
    }

    private static ShopPaymentMode parsePaymentMode(String value) {
        if (value == null || value.isBlank()) return ShopPaymentMode.COD;
        try {
            return ShopPaymentMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Payment mode must be UPI, CARD or COD.");
        }
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private record PendingLine(Product product, String name, String size, double unitPrice, int qty, double lineTotal) {}
}
