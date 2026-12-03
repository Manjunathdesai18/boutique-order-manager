package com.boutique.manager.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @NotBlank(message = "Garment type is required")
    @Column(nullable = false)
    private String garmentType;

    @NotNull
    @Min(value = 1, message = "Quantity must be at least 1")
    @Column(nullable = false)
    private Integer quantity = 1;

    @NotNull
    @DecimalMin(value = "0.01", message = "Unit price must be greater than zero")
    @Column(nullable = false)
    private Double unitPrice;

    @Column(nullable = false)
    private Double lineTotal = 0.0;

    @Column(length = 300)
    private String fabricDetails;

    @Column(length = 500)
    private String designNotes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status = OrderStatus.RECEIVED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tailor_id")
    private Tailor tailor;

    @Column(nullable = false)
    private Double tailorWage = 0.0;

    // When this garment reached a finished state (READY/DELIVERED); null when active.
    @Column(name = "completed_at")
    private java.time.LocalDateTime completedAt;

    public OrderItem() {}

    @PrePersist
    @PreUpdate
    public void syncLineTotal() {
        int qty = (this.quantity == null || this.quantity < 1) ? 1 : this.quantity;
        double price = (this.unitPrice == null) ? 0.0 : this.unitPrice;
        this.quantity = qty;
        this.lineTotal = Math.round(qty * price * 100.0) / 100.0;
        if (this.status == null) {
            this.status = OrderStatus.RECEIVED;
        }
        if (this.tailorWage == null) {
            this.tailorWage = 0.0;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }

    public String getGarmentType() { return garmentType; }
    public void setGarmentType(String garmentType) { this.garmentType = garmentType; }

    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }

    public Double getUnitPrice() { return unitPrice; }
    public void setUnitPrice(Double unitPrice) { this.unitPrice = unitPrice; }

    public Double getLineTotal() { return lineTotal; }
    public void setLineTotal(Double lineTotal) { this.lineTotal = lineTotal; }

    public String getFabricDetails() { return fabricDetails; }
    public void setFabricDetails(String fabricDetails) { this.fabricDetails = fabricDetails; }

    public String getDesignNotes() { return designNotes; }
    public void setDesignNotes(String designNotes) { this.designNotes = designNotes; }

    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }

    public Tailor getTailor() { return tailor; }
    public void setTailor(Tailor tailor) { this.tailor = tailor; }

    public Double getTailorWage() { return tailorWage; }
    public void setTailorWage(Double tailorWage) { this.tailorWage = tailorWage; }

    public java.time.LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(java.time.LocalDateTime completedAt) { this.completedAt = completedAt; }
}
