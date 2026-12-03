package com.boutique.manager.service;

import com.boutique.manager.dto.AssignTailorRequest;
import com.boutique.manager.dto.DashboardSummary;
import com.boutique.manager.dto.MeasurementDto;
import com.boutique.manager.dto.MonthlySummaryDto;
import com.boutique.manager.dto.OrderItemResponse;
import com.boutique.manager.dto.OrderPhotoDto;
import com.boutique.manager.dto.OrderRequest;
import com.boutique.manager.dto.OrderResponse;
import com.boutique.manager.dto.OrderUpdateRequest;
import com.boutique.manager.dto.PagedResponse;
import com.boutique.manager.dto.PaymentRequest;
import com.boutique.manager.dto.PaymentTransactionDto;
import com.boutique.manager.exception.InvalidPaymentException;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.Order;
import com.boutique.manager.model.OrderItem;
import com.boutique.manager.model.OrderMeasurementSnapshot;
import com.boutique.manager.model.OrderPhoto;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.model.PaymentMode;
import com.boutique.manager.model.PaymentTransaction;
import com.boutique.manager.model.Tailor;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.OrderRepository;
import com.boutique.manager.repository.TailorRepository;
import jakarta.persistence.criteria.JoinType;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final int MAX_PAGE_SIZE = 100;

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final TailorRepository tailorRepository;
    private final OrderNumberGenerator orderNumberGenerator;
    private final BoutiqueSettingsService settingsService;
    private final UpiQrService upiQrService;
    private final PhotoStorageService photoStorageService;

    public OrderService(OrderRepository orderRepository,
                        CustomerRepository customerRepository,
                        TailorRepository tailorRepository,
                        OrderNumberGenerator orderNumberGenerator,
                        BoutiqueSettingsService settingsService,
                        UpiQrService upiQrService,
                        PhotoStorageService photoStorageService) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.tailorRepository = tailorRepository;
        this.orderNumberGenerator = orderNumberGenerator;
        this.settingsService = settingsService;
        this.upiQrService = upiQrService;
        this.photoStorageService = photoStorageService;
    }

    // ------------------------------------------------------------------
    // Dashboard analytics
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public DashboardSummary getDashboardSummary() {
        List<Order> allOrders = orderRepository.findAll();
        LocalDate today = LocalDate.now();
        LocalDate threeDaysOut = today.plusDays(3);

        long activeOrders = 0;
        long dueToday = 0;
        long dueNext3Days = 0;
        long overdueOrders = 0;
        long readyForPickup = 0;
        long trialDueNext3Days = 0;
        double totalPendingBalance = 0.0;

        for (Order order : allOrders) {
            boolean isActive = order.getStatus() != OrderStatus.DELIVERED;
            LocalDate delivery = order.getDeliveryDate();

            if (isActive && delivery != null) {
                activeOrders++;
                if (delivery.isBefore(today)) {
                    overdueOrders++;
                } else if (delivery.isEqual(today)) {
                    dueToday++;
                    dueNext3Days++;
                } else if (!delivery.isAfter(threeDaysOut)) {
                    dueNext3Days++;
                }
            } else if (isActive) {
                activeOrders++;
            }

            if (order.getStatus() == OrderStatus.READY) {
                readyForPickup++;
            }
            if (isActive && order.getTrialDate() != null
                    && !order.getTrialDate().isBefore(today)
                    && !order.getTrialDate().isAfter(threeDaysOut)) {
                trialDueNext3Days++;
            }
            if (order.getBalanceAmount() != null && order.getBalanceAmount() > 0) {
                totalPendingBalance += order.getBalanceAmount();
            }
        }

        return new DashboardSummary(
                activeOrders,
                dueToday,
                dueNext3Days,
                overdueOrders,
                readyForPickup,
                trialDueNext3Days,
                money(totalPendingBalance)
        );
    }

    @Transactional(readOnly = true)
    public List<MonthlySummaryDto> getMonthlySummary(int months) {
        int safeMonths = Math.max(1, Math.min(months, 24));
        YearMonth current = YearMonth.now();
        YearMonth start = current.minusMonths(safeMonths - 1L);

        Map<YearMonth, double[]> buckets = new java.util.LinkedHashMap<>();
        for (int i = 0; i < safeMonths; i++) {
            // [0]=orderCount, [1]=totalBilled, [2]=totalCollected, [3]=pendingBalance
            buckets.put(start.plusMonths(i), new double[]{0, 0, 0, 0});
        }

        for (Order order : orderRepository.findAll()) {
            if (order.getOrderDate() == null) {
                continue;
            }
            YearMonth month = YearMonth.from(order.getOrderDate());
            double[] stats = buckets.get(month);
            if (stats == null) {
                continue;
            }
            stats[0] += 1;
            stats[1] += valueOrZero(order.getTotalPrice());
            stats[2] += valueOrZero(order.getAdvancePaid());
            stats[3] += valueOrZero(order.getBalanceAmount());
        }

        return buckets.entrySet().stream()
                .map(entry -> {
                    double[] stats = entry.getValue();
                    return new MonthlySummaryDto(
                            entry.getKey().format(MONTH_FORMAT),
                            (long) stats[0],
                            money(stats[1]),
                            money(stats[2]),
                            money(stats[3])
                    );
                })
                .toList();
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PagedResponse<OrderResponse> getOrders(String status, String search, String filter,
                                                  int page, int size, String sortKey) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size), resolveSort(sortKey));
        Page<Order> result = orderRepository.findAll(buildSpecification(status, search, filter), pageable);
        LocalDate today = LocalDate.now();

        return new PagedResponse<>(
                result.getContent().stream().map(order -> toResponse(order, today, false)).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast()
        );
    }

    @Transactional(readOnly = true)
    public String exportOrdersToCsv(String status, String search, String filter) {
        List<Order> orders = orderRepository.findAll(
                buildSpecification(status, search, filter),
                Sort.by(Sort.Direction.ASC, "deliveryDate"));

        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append("Order Number,Customer Name,Phone,Garment Type,Items,Fabric Details,Design Notes,")
           .append("Order Date,Trial Date,Delivery Date,Status,Subtotal,GST,Total Price,Advance Paid,Balance Due,Overdue\n");

        LocalDate today = LocalDate.now();
        for (Order order : orders) {
            boolean overdue = order.getStatus() != OrderStatus.DELIVERED
                    && order.getDeliveryDate() != null
                    && order.getDeliveryDate().isBefore(today);
            String itemsSummary = order.getItems().isEmpty()
                    ? order.getGarmentType()
                    : order.getItems().stream()
                        .map(item -> item.getQuantity() + "x " + item.getGarmentType() + " [" + item.getStatus() + "]")
                        .collect(Collectors.joining(" | "));

            csv.append(csvEscape(order.getOrderNumber())).append(',')
               .append(csvEscape(order.getCustomer().getName())).append(',')
               .append(csvEscape(order.getCustomer().getPhone())).append(',')
               .append(csvEscape(order.getGarmentType())).append(',')
               .append(csvEscape(itemsSummary)).append(',')
               .append(csvEscape(order.getFabricDetails())).append(',')
               .append(csvEscape(order.getDesignNotes())).append(',')
               .append(csvEscape(order.getOrderDate())).append(',')
               .append(csvEscape(order.getTrialDate())).append(',')
               .append(csvEscape(order.getDeliveryDate())).append(',')
               .append(csvEscape(order.getStatus())).append(',')
               .append(number(order.getSubtotalAmount())).append(',')
               .append(number(order.getGstAmount())).append(',')
               .append(number(order.getTotalPrice())).append(',')
               .append(number(order.getAdvancePaid())).append(',')
               .append(number(order.getBalanceAmount())).append(',')
               .append(overdue ? "YES" : "NO")
               .append('\n');
        }
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long id) {
        return toResponse(findOrder(id), LocalDate.now(), true);
    }

    // ------------------------------------------------------------------
    // Order lifecycle
    // ------------------------------------------------------------------

    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + request.customerId()));

        LocalDate today = LocalDate.now();
        if (request.deliveryDate() == null) {
            throw new IllegalArgumentException("Delivery date is required.");
        }
        if (request.deliveryDate().isBefore(today)) {
            throw new IllegalArgumentException("Delivery date cannot be in the past.");
        }
        validateTrialDate(request.trialDate(), request.deliveryDate());

        boolean hasItems = request.items() != null && !request.items().isEmpty();
        if (!hasItems && (request.garmentType() == null || request.garmentType().isBlank())) {
            throw new IllegalArgumentException("Add at least one garment item or provide a garment type.");
        }

        BoutiqueSettings settings = settingsService.getOrCreateEntity();
        double subtotal;
        double gstPercent;
        double gstAmount;
        double total;

        if (hasItems) {
            subtotal = money(request.items().stream()
                    .mapToDouble(item -> {
                        int qty = item.quantity() == null ? 1 : Math.max(1, item.quantity());
                        double price = item.unitPrice() == null ? 0.0 : item.unitPrice();
                        return qty * price;
                    })
                    .sum());
            gstPercent = valueOrZero(settings.getGstPercent());
            gstAmount = money(subtotal * gstPercent / 100.0);
            total = money(subtotal + gstAmount);
        } else {
            if (request.totalPrice() == null || request.totalPrice() <= 0) {
                throw new IllegalArgumentException("Total price must be greater than zero.");
            }
            // Legacy / quick booking: the amount entered is the final payable.
            total = money(request.totalPrice());
            gstPercent = valueOrZero(settings.getGstPercent());
            subtotal = gstPercent > 0 ? money(total / (1.0 + gstPercent / 100.0)) : total;
            gstAmount = money(total - subtotal);
        }

        double advance = request.advancePaid() == null ? 0.0 : money(request.advancePaid());
        if (advance < 0) {
            throw new InvalidPaymentException("Advance payment cannot be negative.");
        }
        if (advance > total) {
            throw new InvalidPaymentException("Advance payment cannot exceed the order total.");
        }

        Order order = new Order();
        order.setOrderNumber(orderNumberGenerator.next());
        order.setCustomer(customer);
        order.setGarmentType(hasItems ? summarizeGarments(request) : request.garmentType().trim());
        order.setFabricDetails(trimToEmpty(request.fabricDetails()));
        order.setDesignNotes(trimToEmpty(request.designNotes()));
        order.setOrderDate(today);
        order.setTrialDate(request.trialDate());
        order.setDeliveryDate(request.deliveryDate());
        order.setStatus(OrderStatus.RECEIVED);
        order.setSubtotalAmount(subtotal);
        order.setGstPercent(gstPercent);
        order.setGstAmount(gstAmount);
        order.setTotalPrice(total);
        order.setAdvancePaid(advance);

        if (hasItems) {
            for (var itemRequest : request.items()) {
                OrderItem item = new OrderItem();
                item.setGarmentType(itemRequest.garmentType().trim());
                int quantity = itemRequest.quantity() == null ? 1 : Math.max(1, itemRequest.quantity());
                double unitPrice = money(itemRequest.unitPrice() == null ? 0.0 : itemRequest.unitPrice());
                item.setQuantity(quantity);
                item.setUnitPrice(unitPrice);
                item.setLineTotal(money(quantity * unitPrice));
                item.setFabricDetails(trimToEmpty(itemRequest.fabricDetails()));
                item.setDesignNotes(trimToEmpty(itemRequest.designNotes()));
                item.setStatus(OrderStatus.RECEIVED);

                if (itemRequest.tailorId() != null) {
                    Tailor tailor = findTailor(itemRequest.tailorId());
                    item.setTailor(tailor);
                    item.setTailorWage(itemRequest.tailorWage() != null
                            ? Math.max(0.0, money(itemRequest.tailorWage()))
                            : valueOrZero(tailor.getDefaultPieceRate()));
                } else if (itemRequest.tailorWage() != null) {
                    item.setTailorWage(Math.max(0.0, money(itemRequest.tailorWage())));
                }
                order.addItem(item);
            }
        }

        if (advance > 0) {
            PaymentTransaction advanceTransaction = new PaymentTransaction();
            advanceTransaction.setAmount(advance);
            advanceTransaction.setPaymentMode(request.advancePaymentMode() == null
                    ? PaymentMode.CASH
                    : request.advancePaymentMode());
            advanceTransaction.setReferenceNumber(trimToNull(request.advanceReference()));
            advanceTransaction.setNote(request.advanceNote() == null || request.advanceNote().isBlank()
                    ? "Advance at booking"
                    : request.advanceNote().trim());
            order.addPayment(advanceTransaction);
        }

        // A frozen copy of today's fitting means later measurement edits never
        // rewrite history for an order that is already on the cutting table.
        OrderMeasurementSnapshot snapshot = new OrderMeasurementSnapshot();
        snapshot.copyMeasurementsFrom(customer.getMeasurement());
        order.setMeasurementSnapshot(snapshot);

        Order saved = orderRepository.save(order);
        return toResponse(saved, today, true);
    }

    @Transactional
    public OrderResponse updateOrderDetails(Long id, OrderUpdateRequest request) {
        Order order = findOrder(id);
        LocalDate deliveryDate = request.deliveryDate() != null ? request.deliveryDate() : order.getDeliveryDate();
        LocalDate trialDate = request.trialDate();

        if (deliveryDate != null && deliveryDate.isBefore(order.getOrderDate())) {
            throw new IllegalArgumentException("Delivery date cannot be before the booking date.");
        }
        validateTrialDate(trialDate, deliveryDate);

        if (request.trialDate() != null) {
            order.setTrialDate(trialDate);
        }
        if (request.deliveryDate() != null) {
            order.setDeliveryDate(deliveryDate);
        }
        if (request.fabricDetails() != null) {
            order.setFabricDetails(request.fabricDetails().trim());
        }
        if (request.designNotes() != null) {
            order.setDesignNotes(request.designNotes().trim());
        }

        return toResponse(orderRepository.save(order), LocalDate.now(), true);
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long id, String statusValue) {
        Order order = findOrder(id);
        OrderStatus status = parseStatus(statusValue);
        order.setStatus(status);
        // Order-level change is a bulk workflow action: every garment follows.
        order.getItems().forEach(item -> applyItemStatus(item, status));
        return toResponse(orderRepository.save(order), LocalDate.now(), true);
    }

    @Transactional
    public OrderResponse updateItemStatus(Long orderId, Long itemId, String statusValue) {
        Order order = findOrder(orderId);
        OrderItem item = findItem(order, itemId);
        applyItemStatus(item, parseStatus(statusValue));
        deriveOrderStatus(order);
        return toResponse(orderRepository.save(order), LocalDate.now(), true);
    }

    @Transactional
    public OrderResponse assignTailor(Long orderId, Long itemId, AssignTailorRequest request) {
        Order order = findOrder(orderId);
        OrderItem item = findItem(order, itemId);

        if (request.tailorId() == null) {
            item.setTailor(null);
            item.setTailorWage(0.0);
        } else {
            Tailor tailor = findTailor(request.tailorId());
            item.setTailor(tailor);
            item.setTailorWage(request.tailorWage() != null
                    ? Math.max(0.0, money(request.tailorWage()))
                    : valueOrZero(tailor.getDefaultPieceRate()));
        }
        return toResponse(orderRepository.save(order), LocalDate.now(), true);
    }

    @Transactional
    public OrderResponse recordPayment(Long id, PaymentRequest request) {
        Order order = findOrder(id);

        double amount = money(request.amount() == null ? 0.0 : request.amount());
        if (amount <= 0) {
            throw new InvalidPaymentException("Payment amount must be greater than zero.");
        }
        if (amount > valueOrZero(order.getBalanceAmount()) + 0.001) {
            throw new InvalidPaymentException(String.format(
                    "Payment (%.2f) exceeds the remaining balance (%.2f).", amount, valueOrZero(order.getBalanceAmount())));
        }

        PaymentTransaction transaction = new PaymentTransaction();
        transaction.setAmount(amount);
        transaction.setPaymentMode(request.paymentMode() == null ? PaymentMode.CASH : request.paymentMode());
        transaction.setReferenceNumber(trimToNull(request.referenceNumber()));
        transaction.setNote(trimToEmpty(request.note()));
        order.addPayment(transaction);
        order.setAdvancePaid(money(valueOrZero(order.getAdvancePaid()) + amount));

        return toResponse(orderRepository.save(order), LocalDate.now(), true);
    }

    @Transactional
    public void deleteOrder(Long id) {
        Order order = findOrder(id);
        order.getPhotos().forEach(photo -> photoStorageService.delete(photo.getFilePath()));
        orderRepository.delete(order);
    }

    // ------------------------------------------------------------------
    // Design reference photos
    // ------------------------------------------------------------------

    @Transactional
    public OrderResponse addPhoto(Long orderId, MultipartFile file, String caption) {
        Order order = findOrder(orderId);
        PhotoStorageService.StoredPhoto stored = photoStorageService.store(orderId, file);

        OrderPhoto photo = new OrderPhoto();
        photo.setFileName(stored.originalFileName());
        photo.setContentType(stored.contentType());
        photo.setFilePath(stored.relativePath());
        photo.setCaption(trimToEmpty(caption));
        order.addPhoto(photo);

        return toResponse(orderRepository.save(order), LocalDate.now(), true);
    }

    @Transactional
    public OrderResponse deletePhoto(Long orderId, Long photoId) {
        Order order = findOrder(orderId);
        OrderPhoto photo = order.getPhotos().stream()
                .filter(candidate -> candidate.getId().equals(photoId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Photo not found with ID: " + photoId));

        order.getPhotos().remove(photo);
        orderRepository.save(order);
        photoStorageService.delete(photo.getFilePath());
        return toResponse(order, LocalDate.now(), true);
    }

    @Transactional(readOnly = true)
    public Resource loadPhoto(Long orderId, Long photoId) {
        Order order = findOrder(orderId);
        OrderPhoto photo = order.getPhotos().stream()
                .filter(candidate -> candidate.getId().equals(photoId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Photo not found with ID: " + photoId));
        return photoStorageService.load(photo.getFilePath());
    }

    @Transactional(readOnly = true)
    public String getPhotoContentType(Long orderId, Long photoId) {
        return findOrder(orderId).getPhotos().stream()
                .filter(candidate -> candidate.getId().equals(photoId))
                .map(OrderPhoto::getContentType)
                .findFirst()
                .orElse("application/octet-stream");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Order findOrder(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + id));
    }

    private OrderItem findItem(Order order, Long itemId) {
        return order.getItems().stream()
                .filter(item -> item.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Order item not found with ID: " + itemId));
    }

    private Tailor findTailor(Long tailorId) {
        return tailorRepository.findById(tailorId)
                .orElseThrow(() -> new ResourceNotFoundException("Tailor not found with ID: " + tailorId));
    }

    /** Set item status + maintain completedAt for piece-rate wage periods. */
    private void applyItemStatus(OrderItem item, OrderStatus status) {
        item.setStatus(status);
        boolean finished = status == OrderStatus.READY || status == OrderStatus.DELIVERED;
        if (finished) {
            if (item.getCompletedAt() == null) item.setCompletedAt(LocalDateTime.now());
        } else {
            item.setCompletedAt(null);
        }
    }

    private void deriveOrderStatus(Order order) {
        if (order.getItems().isEmpty()) {
            return;
        }
        // The order shows the earliest unfinished stage, i.e. what the workshop
        // still has to do before the whole slip can move forward.
        if (order.getItems().stream().allMatch(item -> item.getStatus() == OrderStatus.DELIVERED)) {
            order.setStatus(OrderStatus.DELIVERED);
        } else if (order.getItems().stream().allMatch(item ->
                item.getStatus() == OrderStatus.READY || item.getStatus() == OrderStatus.DELIVERED)) {
            order.setStatus(OrderStatus.READY);
        } else if (order.getItems().stream().anyMatch(item -> item.getStatus() == OrderStatus.RECEIVED)) {
            order.setStatus(OrderStatus.RECEIVED);
        } else if (order.getItems().stream().anyMatch(item -> item.getStatus() == OrderStatus.CUTTING)) {
            order.setStatus(OrderStatus.CUTTING);
        } else {
            order.setStatus(OrderStatus.STITCHING);
        }
    }

    private String summarizeGarments(OrderRequest request) {
        String summary = request.items().stream()
                .map(item -> {
                    int qty = item.quantity() == null ? 1 : Math.max(1, item.quantity());
                    return qty + " × " + item.garmentType().trim();
                })
                .collect(Collectors.joining(", "));
        return summary.length() > 240 ? summary.substring(0, 237) + "..." : summary;
    }

    private void validateTrialDate(LocalDate trialDate, LocalDate deliveryDate) {
        if (trialDate == null) {
            return;
        }
        if (deliveryDate != null && trialDate.isAfter(deliveryDate)) {
            throw new IllegalArgumentException("Trial / fitting date must be on or before the delivery date.");
        }
    }

    private Specification<Order> buildSpecification(String status, String search, String filter) {
        LocalDate today = LocalDate.now();
        LocalDate threeDaysOut = today.plusDays(3);

        return (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (query != null && Long.class != query.getResultType() && long.class != query.getResultType()) {
                query.distinct(true);
            }

            if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
                predicates.add(cb.equal(root.get("status"), parseStatus(status)));
            }

            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                var customer = root.join("customer", JoinType.INNER);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("orderNumber")), like),
                        cb.like(cb.lower(root.get("garmentType")), like),
                        cb.like(cb.lower(customer.get("name")), like),
                        cb.like(customer.get("phone"), like)
                ));
            }

            if (filter != null && !filter.isBlank()) {
                var notDelivered = cb.notEqual(root.get("status"), OrderStatus.DELIVERED);
                switch (filter.toLowerCase(Locale.ROOT)) {
                    case "overdue" -> predicates.add(cb.and(notDelivered,
                            cb.lessThan(root.get("deliveryDate"), today)));
                    case "due_today" -> predicates.add(cb.and(notDelivered,
                            cb.equal(root.get("deliveryDate"), today)));
                    case "upcoming" -> predicates.add(cb.and(notDelivered,
                            cb.between(root.get("deliveryDate"), today, threeDaysOut)));
                    case "urgent" -> predicates.add(cb.and(notDelivered,
                            cb.lessThanOrEqualTo(root.get("deliveryDate"), threeDaysOut)));
                    case "trial_due" -> predicates.add(cb.and(notDelivered,
                            cb.isNotNull(root.get("trialDate")),
                            cb.lessThanOrEqualTo(root.get("trialDate"), threeDaysOut)));
                    default -> { /* unknown filter = no restriction */ }
                }
            }

            return predicates.isEmpty()
                    ? cb.conjunction()
                    : cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    }

    private Sort resolveSort(String sortKey) {
        if (sortKey == null) {
            return Sort.by(Sort.Direction.ASC, "deliveryDate").and(Sort.by("id"));
        }
        return switch (sortKey.toLowerCase(Locale.ROOT)) {
            case "delivery_desc" -> Sort.by(Sort.Direction.DESC, "deliveryDate");
            case "booked_desc" -> Sort.by(Sort.Direction.DESC, "orderDate").and(Sort.by(Sort.Direction.DESC, "id"));
            case "balance_desc" -> Sort.by(Sort.Direction.DESC, "balanceAmount");
            case "trial_asc" -> Sort.by(Sort.Direction.ASC, "trialDate");
            default -> Sort.by(Sort.Direction.ASC, "deliveryDate").and(Sort.by("id"));
        };
    }

    private int clampSize(int size) {
        if (size <= 0) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private OrderStatus parseStatus(String statusValue) {
        if (statusValue == null || statusValue.isBlank()) {
            throw new IllegalArgumentException("Order status is required.");
        }
        try {
            return OrderStatus.valueOf(statusValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid status '" + statusValue
                    + "'. Allowed values: RECEIVED, CUTTING, STITCHING, READY, DELIVERED.");
        }
    }

    private OrderResponse toResponse(Order order, LocalDate today, boolean includeUpiQr) {
        boolean overdue = order.getStatus() != OrderStatus.DELIVERED
                && order.getDeliveryDate() != null
                && order.getDeliveryDate().isBefore(today);

        List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getId(),
                        item.getGarmentType(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getLineTotal() != null
                                ? item.getLineTotal()
                                : money((item.getQuantity() == null ? 1 : item.getQuantity())
                                        * valueOrZero(item.getUnitPrice())),
                        item.getFabricDetails(),
                        item.getDesignNotes(),
                        item.getStatus(),
                        item.getTailor() == null ? null : item.getTailor().getId(),
                        item.getTailor() == null ? null : item.getTailor().getName(),
                        item.getTailorWage()
                ))
                .toList();

        List<PaymentTransactionDto> payments = order.getPayments().stream()
                .map(payment -> new PaymentTransactionDto(
                        payment.getId(),
                        payment.getAmount(),
                        payment.getPaymentMode(),
                        payment.getReferenceNumber(),
                        payment.getNote(),
                        payment.getPaidAt()))
                .toList();

        List<OrderPhotoDto> photos = order.getPhotos().stream()
                .map(photo -> new OrderPhotoDto(
                        photo.getId(),
                        photo.getFileName(),
                        photo.getContentType(),
                        photo.getCaption(),
                        "/api/orders/" + order.getId() + "/photos/" + photo.getId(),
                        photo.getUploadedAt()))
                .toList();

        MeasurementDto snapshot = null;
        if (order.getMeasurementSnapshot() != null) {
            snapshot = measurementDto(order.getMeasurementSnapshot(), order.getMeasurementSnapshot().getCapturedAt());
        }

        String upiQr = null;
        if (includeUpiQr && valueOrZero(order.getBalanceAmount()) > 0) {
            BoutiqueSettings settings = settingsService.getOrCreateEntity();
            upiQr = upiQrService.generateUpiQrDataUri(
                    settings.getUpiId(),
                    settings.getUpiPayeeName(),
                    valueOrZero(order.getBalanceAmount()),
                    order.getOrderNumber());
        }

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomer().getId(),
                order.getCustomer().getName(),
                order.getCustomer().getPhone(),
                order.getGarmentType(),
                order.getFabricDetails(),
                order.getDesignNotes(),
                order.getSubtotalAmount(),
                order.getGstPercent(),
                order.getGstAmount(),
                order.getTotalPrice(),
                order.getAdvancePaid(),
                order.getBalanceAmount(),
                order.getOrderDate(),
                order.getTrialDate(),
                order.getDeliveryDate(),
                order.getStatus(),
                overdue,
                items,
                payments,
                photos,
                snapshot,
                upiQr
        );
    }

    private MeasurementDto measurementDto(com.boutique.manager.model.MeasurementFields fields,
                                          java.time.LocalDateTime at) {
        if (fields == null) {
            return null;
        }
        return new MeasurementDto(
                fields.getBust(),
                fields.getWaist(),
                fields.getHip(),
                fields.getShoulder(),
                fields.getSleeveLength(),
                fields.getArmhole(),
                fields.getBlouseLength(),
                fields.getKurtiLength(),
                fields.getFrontNeckDepth(),
                fields.getBackNeckDepth(),
                fields.getApexPoint(),
                fields.getBlouseWaist(),
                fields.getWaistToKnee(),
                fields.getSalwarLength(),
                fields.getPalazzoLength(),
                fields.getBottomRound(),
                fields.getLehengaLength(),
                fields.getNotes(),
                at
        );
    }

    private String csvEscape(Object value) {
        if (value == null) {
            return "";
        }
        String stringValue = value.toString();
        if (stringValue.contains(",") || stringValue.contains("\"")
                || stringValue.contains("\n") || stringValue.contains("\r")) {
            return "\"" + stringValue.replace("\"", "\"\"") + "\"";
        }
        return stringValue;
    }

    private String number(Double value) {
        return String.format(Locale.ENGLISH, "%.2f", valueOrZero(value));
    }

    private double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }

    private double money(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
