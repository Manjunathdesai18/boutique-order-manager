package com.boutique.manager.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_items")
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String sku;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private InventoryCategory category = InventoryCategory.FABRIC;

    @Column(nullable = false, length = 30)
    private String unit = "meters";

    @Column(nullable = false)
    private Double quantityInStock = 0.0;

    @Column(nullable = false)
    private Double reorderLevel = 5.0;

    @Column(nullable = false)
    private Double unitCost = 0.0;

    @Column(nullable = false)
    private Double sellingPrice = 0.0;

    @Column(length = 150)
    private String supplierName;

    private LocalDateTime updatedAt;

    public InventoryItem() {}

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
        if (this.quantityInStock == null) this.quantityInStock = 0.0;
        if (this.reorderLevel == null) this.reorderLevel = 5.0;
        if (this.unitCost == null) this.unitCost = 0.0;
        if (this.sellingPrice == null) this.sellingPrice = 0.0;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public InventoryCategory getCategory() { return category; }
    public void setCategory(InventoryCategory category) { this.category = category; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Double getQuantityInStock() { return quantityInStock; }
    public void setQuantityInStock(Double quantityInStock) { this.quantityInStock = quantityInStock; }

    public Double getReorderLevel() { return reorderLevel; }
    public void setReorderLevel(Double reorderLevel) { this.reorderLevel = reorderLevel; }

    public Double getUnitCost() { return unitCost; }
    public void setUnitCost(Double unitCost) { this.unitCost = unitCost; }

    public Double getSellingPrice() { return sellingPrice; }
    public void setSellingPrice(Double sellingPrice) { this.sellingPrice = sellingPrice; }

    public String getSupplierName() { return supplierName; }
    public void setSupplierName(String supplierName) { this.supplierName = supplierName; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
