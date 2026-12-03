package com.boutique.manager.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "tailoring_orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @NotBlank(message = "Garment type is required")
    @Column(nullable = false)
    private String garmentType;

    @Column(length = 300)
    private String fabricDetails;

    @Column(length = 500)
    private String designNotes;

    @Column(nullable = false)
    private Double subtotalAmount = 0.0;

    @Column(nullable = false)
    private Double gstPercent = 0.0;

    @Column(nullable = false)
    private Double gstAmount = 0.0;

    @NotNull(message = "Total price is required")
    @DecimalMin(value = "0.01", message = "Total price must be greater than zero")
    @Column(nullable = false)
    private Double totalPrice;

    @Column(nullable = false)
    private Double advancePaid = 0.0;

    @Column(nullable = false)
    private Double balanceAmount = 0.0;

    @Column(nullable = false)
    private LocalDate orderDate;

    private LocalDate trialDate;

    @NotNull(message = "Delivery date is required")
    @Column(nullable = false)
    private LocalDate deliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status = OrderStatus.RECEIVED;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("paidAt ASC, id ASC")
    private List<PaymentTransaction> payments = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("uploadedAt DESC")
    private List<OrderPhoto> photos = new ArrayList<>();

    @OneToOne(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private OrderMeasurementSnapshot measurementSnapshot;

    public Order() {}

    @PrePersist
    @PreUpdate
    protected void syncDefaultsAndBalance() {
        if (this.orderDate == null) {
            this.orderDate = LocalDate.now();
        }
        if (this.advancePaid == null) {
            this.advancePaid = 0.0;
        }
        if (this.gstPercent == null) {
            this.gstPercent = 0.0;
        }
        if (this.gstAmount == null) {
            this.gstAmount = 0.0;
        }
        if (this.subtotalAmount == null || this.subtotalAmount <= 0) {
            if (this.totalPrice != null) {
                this.subtotalAmount = Math.max(0.0, this.totalPrice - this.gstAmount);
            } else {
                this.subtotalAmount = 0.0;
            }
        }
        if (this.status == null) {
            this.status = OrderStatus.RECEIVED;
        }
        recalculateBalance();
    }

    public void addItem(OrderItem item) {
        item.setOrder(this);
        this.items.add(item);
    }

    public void addPayment(PaymentTransaction tx) {
        tx.setOrder(this);
        this.payments.add(tx);
    }

    public void addPhoto(OrderPhoto photo) {
        photo.setOrder(this);
        this.photos.add(photo);
    }

    public void setMeasurementSnapshot(OrderMeasurementSnapshot snapshot) {
        this.measurementSnapshot = snapshot;
        if (snapshot != null) {
            snapshot.setOrder(this);
        }
    }

    public void recalculateAdvanceFromLedger() {
        double sum = this.payments.stream()
                .mapToDouble(p -> p.getAmount() != null ? p.getAmount() : 0.0)
                .sum();
        this.advancePaid = Math.round(sum * 100.0) / 100.0;
        recalculateBalance();
    }

    private void recalculateBalance() {
        if (this.totalPrice != null) {
            double paid = (this.advancePaid == null) ? 0.0 : this.advancePaid;
            this.balanceAmount = Math.max(0.0, Math.round((this.totalPrice - paid) * 100.0) / 100.0);
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getOrderNumber() { return orderNumber; }
    public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }

    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer customer) { this.customer = customer; }

    public String getGarmentType() { return garmentType; }
    public void setGarmentType(String garmentType) { this.garmentType = garmentType; }

    public String getFabricDetails() { return fabricDetails; }
    public void setFabricDetails(String fabricDetails) { this.fabricDetails = fabricDetails; }

    public String getDesignNotes() { return designNotes; }
    public void setDesignNotes(String designNotes) { this.designNotes = designNotes; }

    public Double getSubtotalAmount() { return subtotalAmount; }
    public void setSubtotalAmount(Double subtotalAmount) { this.subtotalAmount = subtotalAmount; }

    public Double getGstPercent() { return gstPercent; }
    public void setGstPercent(Double gstPercent) { this.gstPercent = gstPercent; }

    public Double getGstAmount() { return gstAmount; }
    public void setGstAmount(Double gstAmount) { this.gstAmount = gstAmount; }

    public Double getTotalPrice() { return totalPrice; }
    public void setTotalPrice(Double totalPrice) {
        this.totalPrice = totalPrice;
        recalculateBalance();
    }

    public Double getAdvancePaid() { return advancePaid; }
    public void setAdvancePaid(Double advancePaid) {
        this.advancePaid = (advancePaid == null) ? 0.0 : advancePaid;
        recalculateBalance();
    }

    public Double getBalanceAmount() { return balanceAmount; }
    public void setBalanceAmount(Double balanceAmount) { this.balanceAmount = balanceAmount; }

    public LocalDate getOrderDate() { return orderDate; }
    public void setOrderDate(LocalDate orderDate) { this.orderDate = orderDate; }

    public LocalDate getTrialDate() { return trialDate; }
    public void setTrialDate(LocalDate trialDate) { this.trialDate = trialDate; }

    public LocalDate getDeliveryDate() { return deliveryDate; }
    public void setDeliveryDate(LocalDate deliveryDate) { this.deliveryDate = deliveryDate; }

    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }

    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }

    public List<PaymentTransaction> getPayments() { return payments; }
    public void setPayments(List<PaymentTransaction> payments) { this.payments = payments; }

    public List<OrderPhoto> getPhotos() { return photos; }
    public void setPhotos(List<OrderPhoto> photos) { this.photos = photos; }

    public OrderMeasurementSnapshot getMeasurementSnapshot() { return measurementSnapshot; }
}
