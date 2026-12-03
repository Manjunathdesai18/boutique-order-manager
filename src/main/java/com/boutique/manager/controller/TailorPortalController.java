package com.boutique.manager.controller;

import com.boutique.manager.dto.*;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.*;
import com.boutique.manager.repository.OrderItemRepository;
import com.boutique.manager.repository.OrderPhotoRepository;
import com.boutique.manager.repository.TailorRepository;
import com.boutique.manager.security.CurrentUserService;
import com.boutique.manager.service.OrderService;
import com.boutique.manager.service.PhotoStorageService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * ROLE_TAILOR portal. Tailors see only their own assigned garments, measurement
 * snapshots and reference photos, can progress CUTTING → STITCHING → READY,
 * and see personal daily capacity + piece-rate earnings. No shop revenue, no
 * other tailors' queues, no customer billing.
 */
@RestController
@RequestMapping("/api/tailor")
public class TailorPortalController {

    private final CurrentUserService currentUserService;
    private final TailorRepository tailorRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderPhotoRepository orderPhotoRepository;
    private final OrderService orderService;
    private final PhotoStorageService photoStorageService;

    public TailorPortalController(CurrentUserService currentUserService,
                                  TailorRepository tailorRepository,
                                  OrderItemRepository orderItemRepository,
                                  OrderPhotoRepository orderPhotoRepository,
                                  OrderService orderService,
                                  PhotoStorageService photoStorageService) {
        this.currentUserService = currentUserService;
        this.tailorRepository = tailorRepository;
        this.orderItemRepository = orderItemRepository;
        this.orderPhotoRepository = orderPhotoRepository;
        this.orderService = orderService;
        this.photoStorageService = photoStorageService;
    }

    // ---------------- Assignments ----------------

    @Transactional(readOnly = true)
    @GetMapping("/assignments")
    public List<TailorAssignmentDto> assignments(Authentication authentication,
                                                 @RequestParam(defaultValue = "active") String filter) {
        Long tailorId = currentUserService.requireTailorId(authentication);
        LocalDate today = LocalDate.now();
        String f = filter == null ? "active" : filter.toLowerCase(Locale.ROOT);

        List<OrderItem> items = orderItemRepository.findByTailorId(tailorId).stream()
                .filter(i -> switch (f) {
                    case "ready" -> isFinished(i);
                    case "all" -> true;
                    default -> !isFinished(i); // active
                })
                .collect(Collectors.toList());

        // sort by earliest trial / delivery date
        items.sort(Comparator
                .comparing((OrderItem i) -> urgencyDate(i), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(i -> i.getId() == null ? Long.MAX_VALUE : i.getId()));

        return items.stream().map(i -> toAssignment(i, today)).collect(Collectors.toList());
    }

    /** One-click progression CUTTING → STITCHING → READY (only if assigned to me). */
    @Transactional
    @PatchMapping("/items/{itemId}/status")
    public TailorAssignmentDto updateItemStatus(Authentication authentication,
                                          @PathVariable Long itemId,
                                          @RequestBody Map<String, String> payload) {
        Long tailorId = currentUserService.requireTailorId(authentication);
        OrderItem item = orderItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found with ID: " + itemId));
        if (item.getTailor() == null || !item.getTailor().getId().equals(tailorId)) {
            throw new ResourceNotFoundException("Item not found with ID: " + itemId);
        }
        String status = payload.get("status");
        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException("Status is required.");
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals(OrderStatus.CUTTING.name())
                && !normalized.equals(OrderStatus.STITCHING.name())
                && !normalized.equals(OrderStatus.READY.name())) {
            throw new IllegalArgumentException("Tailors can set status to CUTTING, STITCHING or READY only.");
        }
        orderService.updateItemStatus(item.getOrder().getId(), itemId, normalized);
        // Reload and return a sanitized assignment (no billing data).
        OrderItem refreshed = orderItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found with ID: " + itemId));
        return toAssignment(refreshed, LocalDate.now());
    }

    // ---------------- Reference photo (scoped to my assigned order) ----------------

    @Transactional(readOnly = true)
    @GetMapping("/orders/{orderId}/photos/{photoId}")
    public ResponseEntity<Resource> photo(Authentication authentication,
                                          @PathVariable Long orderId,
                                          @PathVariable Long photoId) {
        Long tailorId = currentUserService.requireTailorId(authentication);
        // verify this order has at least one item assigned to me
        boolean assigned = orderItemRepository.findByTailorId(tailorId).stream()
                .anyMatch(i -> i.getOrder() != null && i.getOrder().getId().equals(orderId));
        if (!assigned) {
            throw new ResourceNotFoundException("Photo not found.");
        }
        Resource resource = orderService.loadPhoto(orderId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(orderService.getPhotoContentType(orderId, photoId)))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=600")
                .body(resource);
    }

    // ---------------- Earnings ----------------

    @Transactional(readOnly = true)
    @GetMapping("/earnings")
    public TailorEarningsDto earnings(Authentication authentication) {
        Long tailorId = currentUserService.requireTailorId(authentication);
        Tailor tailor = tailorRepository.findById(tailorId)
                .orElseThrow(() -> new ResourceNotFoundException("Tailor not found with ID: " + tailorId));
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDateTime monthStart = today.withDayOfMonth(1).atStartOfDay();

        List<OrderItem> items = orderItemRepository.findByTailorId(tailorId);

        long activeCount = 0;
        long dueToday = 0;
        long completedCount = 0;
        long capacityUsedToday = 0;
        double earnedToday = 0.0;
        double earnedThisWeek = 0.0;
        double earnedThisMonth = 0.0;
        double totalEarned = 0.0;
        double pendingWages = 0.0;

        for (OrderItem item : items) {
            int qty = item.getQuantity() != null ? item.getQuantity() : 1;
            double wage = (item.getTailorWage() != null ? item.getTailorWage() : 0.0) * qty;
            boolean finished = isFinished(item);

            if (finished) {
                completedCount += qty;
                totalEarned += wage;
                LocalDateTime completedAt = item.getCompletedAt();
                if (completedAt != null) {
                    LocalDate day = completedAt.toLocalDate();
                    if (day.equals(today)) earnedToday += wage;
                    if (!day.isBefore(weekStart) && !day.isAfter(today)) earnedThisWeek += wage;
                    if (!completedAt.isBefore(monthStart)) earnedThisMonth += wage;
                }
            } else {
                activeCount += qty;
                pendingWages += wage;
                // capacity used today: active garments due today + started today
                Order order = item.getOrder();
                boolean dueTodayOrder = order != null && order.getDeliveryDate() != null && order.getDeliveryDate().equals(today);
                if (dueTodayOrder) { dueToday += qty; capacityUsedToday += qty; }
            }
        }

        // daily capacity usage also counts garments completed today
        long assignedToday = items.stream()
                .filter(i -> i.getCompletedAt() != null && i.getCompletedAt().toLocalDate().equals(today))
                .count();

        return new TailorEarningsDto(
                tailor.getId(), tailor.getName(),
                tailor.getDailyCapacity() != null ? tailor.getDailyCapacity() : 0,
                tailor.getDefaultPieceRate() != null ? tailor.getDefaultPieceRate() : 0.0,
                activeCount, assignedToday, dueToday, capacityUsedToday + assignedToday, completedCount,
                round2(earnedToday), round2(earnedThisWeek), round2(earnedThisMonth),
                round2(totalEarned), round2(pendingWages));
    }

    // ---------------- mapping ----------------

    private TailorAssignmentDto toAssignment(OrderItem item, LocalDate today) {
        Order order = item.getOrder();
        int qty = item.getQuantity() != null ? item.getQuantity() : 1;
        double wage = item.getTailorWage() != null ? item.getTailorWage() : 0.0;

        List<TailorAssignmentDto.TailorPhotoDto> photos = order != null
                ? orderPhotoRepository.findByOrderIdOrderByUploadedAtAsc(order.getId()).stream()
                .map(p -> new TailorAssignmentDto.TailorPhotoDto(p.getId(),
                        "/api/tailor/orders/" + order.getId() + "/photos/" + p.getId(),
                        p.getCaption(), p.getFileName()))
                .collect(Collectors.toList())
                : List.of();

        MeasurementDto snapshot = order != null && order.getMeasurementSnapshot() != null
                ? toMeasurementDto(order.getMeasurementSnapshot()) : null;

        boolean overdue = !isFinished(item) && order != null && order.getDeliveryDate() != null
                && order.getDeliveryDate().isBefore(today);

        return new TailorAssignmentDto(
                item.getId(),
                order != null ? order.getId() : null,
                order != null ? order.getOrderNumber() : null,
                item.getGarmentType(), qty, item.getStatus().name(),
                item.getFabricDetails(), item.getDesignNotes(),
                wage, round2(wage * qty),
                order != null ? order.getOrderDate() : null,
                order != null ? order.getTrialDate() : null,
                order != null ? order.getDeliveryDate() : null,
                overdue, item.getCompletedAt(), snapshot, photos,
                // customer name only (no phone/email/billing for tailors)
                order != null && order.getCustomer() != null ? order.getCustomer().getName() : null);
    }

    private MeasurementDto toMeasurementDto(OrderMeasurementSnapshot s) {
        return new MeasurementDto(
                s.getBust(), s.getWaist(), s.getHip(), s.getShoulder(), s.getSleeveLength(),
                s.getArmhole(), s.getBlouseLength(), s.getKurtiLength(), s.getFrontNeckDepth(),
                s.getBackNeckDepth(), s.getApexPoint(), s.getBlouseWaist(), s.getWaistToKnee(),
                s.getSalwarLength(), s.getPalazzoLength(), s.getBottomRound(), s.getLehengaLength(),
                s.getNotes(), null);
    }

    private boolean isFinished(OrderItem item) {
        return item.getStatus() == OrderStatus.READY || item.getStatus() == OrderStatus.DELIVERED;
    }

    private LocalDate urgencyDate(OrderItem item) {
        Order order = item.getOrder();
        if (order == null) return null;
        LocalDate trial = order.getTrialDate();
        LocalDate delivery = order.getDeliveryDate();
        if (trial != null && delivery != null) return trial.isBefore(delivery) ? trial : delivery;
        return trial != null ? trial : delivery;
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
}
