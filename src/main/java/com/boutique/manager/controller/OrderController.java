package com.boutique.manager.controller;

import com.boutique.manager.dto.AssignTailorRequest;
import com.boutique.manager.dto.OrderRequest;
import com.boutique.manager.dto.OrderResponse;
import com.boutique.manager.dto.OrderUpdateRequest;
import com.boutique.manager.dto.PagedResponse;
import com.boutique.manager.dto.PaymentRequest;
import com.boutique.manager.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public PagedResponse<OrderResponse> getOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return orderService.getOrders(status, search, filter, page, size, sort);
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportOrdersCsv(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String filter) {

        String csvContent = orderService.exportOrdersToCsv(status, search, filter);
        byte[] csvBytes = csvContent.getBytes(StandardCharsets.UTF_8);
        String filename = "boutique-orders-" + LocalDate.now() + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csvBytes);
    }

    @GetMapping("/{id}")
    public OrderResponse getOrderById(@PathVariable Long id) {
        return orderService.getOrderById(id);
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody OrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.createOrder(request));
    }

    @PatchMapping("/{id}")
    public OrderResponse updateOrderDetails(@PathVariable Long id,
                                            @RequestBody OrderUpdateRequest request) {
        return orderService.updateOrderDetails(id, request);
    }

    @PatchMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @RequestBody Map<String, String> payload) {
        return orderService.updateOrderStatus(id, payload.get("status"));
    }

    @PatchMapping("/{id}/items/{itemId}/status")
    public OrderResponse updateItemStatus(@PathVariable Long id,
                                          @PathVariable Long itemId,
                                          @RequestBody Map<String, String> payload) {
        return orderService.updateItemStatus(id, itemId, payload.get("status"));
    }

    @PatchMapping("/{id}/items/{itemId}/tailor")
    public OrderResponse assignTailor(@PathVariable Long id,
                                      @PathVariable Long itemId,
                                      @RequestBody AssignTailorRequest request) {
        return orderService.assignTailor(id, itemId, request);
    }

    @PatchMapping("/{id}/payment")
    public OrderResponse recordPayment(@PathVariable Long id, @Valid @RequestBody PaymentRequest request) {
        return orderService.recordPayment(id, request);
    }

    @PostMapping("/{id}/photos")
    public ResponseEntity<OrderResponse> uploadPhoto(@PathVariable Long id,
                                                     @RequestParam("file") MultipartFile file,
                                                     @RequestParam(required = false) String caption) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.addPhoto(id, file, caption));
    }

    @GetMapping("/{id}/photos/{photoId}")
    public ResponseEntity<Resource> getPhoto(@PathVariable Long id, @PathVariable Long photoId) {
        Resource resource = orderService.loadPhoto(id, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(orderService.getPhotoContentType(id, photoId)))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .body(resource);
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    public OrderResponse deletePhoto(@PathVariable Long id, @PathVariable Long photoId) {
        return orderService.deletePhoto(id, photoId);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteOrder(@PathVariable Long id) {
        orderService.deleteOrder(id);
        return ResponseEntity.noContent().build();
    }
}
