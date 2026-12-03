package com.boutique.manager.controller;

import com.boutique.manager.dto.InventoryItemRequest;
import com.boutique.manager.dto.InventoryItemResponse;
import com.boutique.manager.dto.StockAdjustmentRequest;
import com.boutique.manager.dto.StockMovementDto;
import com.boutique.manager.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    public List<InventoryItemResponse> getItems(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean lowStock) {
        return inventoryService.getItems(category, search, lowStock);
    }

    @PostMapping
    public ResponseEntity<InventoryItemResponse> createItem(@Valid @RequestBody InventoryItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.createItem(request));
    }

    @PutMapping("/{id}")
    public InventoryItemResponse updateItem(@PathVariable Long id,
                                            @Valid @RequestBody InventoryItemRequest request) {
        return inventoryService.updateItem(id, request);
    }

    @PostMapping("/{id}/adjust")
    public InventoryItemResponse adjustStock(@PathVariable Long id,
                                             @Valid @RequestBody StockAdjustmentRequest request) {
        return inventoryService.adjustStock(id, request);
    }

    @GetMapping("/{id}/movements")
    public List<StockMovementDto> getMovements(@PathVariable Long id) {
        return inventoryService.getMovements(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItem(@PathVariable Long id) {
        inventoryService.deleteItem(id);
        return ResponseEntity.noContent().build();
    }
}
