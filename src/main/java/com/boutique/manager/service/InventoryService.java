package com.boutique.manager.service;

import com.boutique.manager.dto.InventoryItemRequest;
import com.boutique.manager.dto.InventoryItemResponse;
import com.boutique.manager.dto.StockAdjustmentRequest;
import com.boutique.manager.dto.StockMovementDto;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.InventoryCategory;
import com.boutique.manager.model.InventoryItem;
import com.boutique.manager.model.MovementType;
import com.boutique.manager.model.StockMovement;
import com.boutique.manager.repository.InventoryItemRepository;
import com.boutique.manager.repository.StockMovementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryService {

    private final InventoryItemRepository inventoryRepository;
    private final StockMovementRepository movementRepository;

    public InventoryService(InventoryItemRepository inventoryRepository,
                            StockMovementRepository movementRepository) {
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> getItems(String category, String search, boolean lowStockOnly) {
        List<InventoryItem> items = (category != null && !category.isBlank() && !category.equalsIgnoreCase("ALL"))
                ? inventoryRepository.findByCategoryOrderByNameAsc(InventoryCategory.valueOf(category.trim().toUpperCase()))
                : inventoryRepository.findAllByOrderByNameAsc();

        return items.stream()
                .filter(i -> {
                    if (search != null && !search.isBlank()) {
                        String q = search.trim().toLowerCase();
                        return i.getName().toLowerCase().contains(q)
                                || i.getSku().toLowerCase().contains(q)
                                || (i.getSupplierName() != null && i.getSupplierName().toLowerCase().contains(q));
                    }
                    return true;
                })
                .filter(i -> !lowStockOnly || isLowStock(i))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public InventoryItemResponse createItem(InventoryItemRequest request) {
        String sku = request.sku().trim().toUpperCase();
        if (inventoryRepository.existsBySkuIgnoreCase(sku)) {
            throw new IllegalStateException("Inventory SKU '" + sku + "' already exists.");
        }

        InventoryItem item = new InventoryItem();
        applyFields(item, request, sku);
        InventoryItem saved = inventoryRepository.save(item);

        if (saved.getQuantityInStock() > 0) {
            recordMovement(saved, saved.getQuantityInStock(), MovementType.IN, "Opening stock");
        }
        return toResponse(saved);
    }

    @Transactional
    public InventoryItemResponse updateItem(Long id, InventoryItemRequest request) {
        InventoryItem item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found with ID: " + id));
        String sku = request.sku().trim().toUpperCase();
        if (!item.getSku().equalsIgnoreCase(sku) && inventoryRepository.existsBySkuIgnoreCase(sku)) {
            throw new IllegalStateException("Inventory SKU '" + sku + "' already exists.");
        }
        applyFields(item, request, sku);
        return toResponse(inventoryRepository.save(item));
    }

    @Transactional
    public InventoryItemResponse adjustStock(Long id, StockAdjustmentRequest request) {
        InventoryItem item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found with ID: " + id));

        double qty = request.quantity();
        double delta = switch (request.movementType()) {
            case IN -> Math.abs(qty);
            case OUT -> -Math.abs(qty);
            case ADJUSTMENT -> qty;
        };

        double nextStock = Math.round((item.getQuantityInStock() + delta) * 100.0) / 100.0;
        if (nextStock < 0) {
            throw new IllegalArgumentException("Insufficient stock. Available: " + item.getQuantityInStock() + " " + item.getUnit());
        }

        item.setQuantityInStock(nextStock);
        InventoryItem saved = inventoryRepository.save(item);
        recordMovement(saved, delta, request.movementType(), request.reason());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<StockMovementDto> getMovements(Long id) {
        if (!inventoryRepository.existsById(id)) {
            throw new ResourceNotFoundException("Inventory item not found with ID: " + id);
        }
        return movementRepository.findTop20ByInventoryItemIdOrderByCreatedAtDesc(id)
                .stream()
                .map(m -> new StockMovementDto(m.getId(), m.getChangeQuantity(), m.getMovementType(), m.getReason(), m.getCreatedAt()))
                .toList();
    }

    @Transactional
    public void deleteItem(Long id) {
        if (!inventoryRepository.existsById(id)) {
            throw new ResourceNotFoundException("Inventory item not found with ID: " + id);
        }
        inventoryRepository.deleteById(id);
    }

    private void recordMovement(InventoryItem item, double delta, MovementType type, String reason) {
        StockMovement movement = new StockMovement();
        movement.setInventoryItem(item);
        movement.setChangeQuantity(delta);
        movement.setMovementType(type);
        movement.setReason(reason != null ? reason.trim() : "");
        movementRepository.save(movement);
    }

    private void applyFields(InventoryItem item, InventoryItemRequest req, String sku) {
        item.setSku(sku);
        item.setName(req.name().trim());
        item.setCategory(req.category());
        item.setUnit(req.unit().trim());
        if (req.quantityInStock() != null) item.setQuantityInStock(req.quantityInStock());
        if (req.reorderLevel() != null) item.setReorderLevel(req.reorderLevel());
        if (req.unitCost() != null) item.setUnitCost(req.unitCost());
        if (req.sellingPrice() != null) item.setSellingPrice(req.sellingPrice());
        item.setSupplierName(req.supplierName() != null ? req.supplierName().trim() : "");
    }

    private boolean isLowStock(InventoryItem item) {
        return item.getQuantityInStock() <= item.getReorderLevel();
    }

    private InventoryItemResponse toResponse(InventoryItem i) {
        return new InventoryItemResponse(
                i.getId(),
                i.getSku(),
                i.getName(),
                i.getCategory(),
                i.getUnit(),
                i.getQuantityInStock(),
                i.getReorderLevel(),
                i.getUnitCost(),
                i.getSellingPrice(),
                i.getSupplierName(),
                isLowStock(i),
                i.getUpdatedAt()
        );
    }
}
