package com.boutique.manager.service;

import com.boutique.manager.dto.TailorRequest;
import com.boutique.manager.dto.TailorWorkloadDto;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.OrderItem;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.model.Tailor;
import com.boutique.manager.repository.OrderItemRepository;
import com.boutique.manager.repository.TailorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class TailorService {

    private final TailorRepository tailorRepository;
    private final OrderItemRepository orderItemRepository;

    public TailorService(TailorRepository tailorRepository, OrderItemRepository orderItemRepository) {
        this.tailorRepository = tailorRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional(readOnly = true)
    public List<TailorWorkloadDto> getAllTailorsWithWorkload() {
        LocalDate today = LocalDate.now();
        return tailorRepository.findAllByOrderByNameAsc().stream()
                .map(t -> toWorkloadDto(t, today))
                .toList();
    }

    @Transactional
    public TailorWorkloadDto createTailor(TailorRequest request) {
        Tailor tailor = new Tailor();
        applyFields(tailor, request);
        return toWorkloadDto(tailorRepository.save(tailor), LocalDate.now());
    }

    @Transactional
    public TailorWorkloadDto updateTailor(Long id, TailorRequest request) {
        Tailor tailor = tailorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tailor not found with ID: " + id));
        applyFields(tailor, request);
        return toWorkloadDto(tailorRepository.save(tailor), LocalDate.now());
    }

    @Transactional
    public void deleteTailor(Long id) {
        Tailor tailor = tailorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tailor not found with ID: " + id));
        List<OrderItem> assigned = orderItemRepository.findByTailorId(id);
        boolean hasActive = assigned.stream().anyMatch(item -> item.getStatus() != OrderStatus.DELIVERED);
        if (hasActive) {
            throw new IllegalStateException("Cannot delete tailor with active assigned garments. Mark inactive instead.");
        }
        assigned.forEach(item -> item.setTailor(null));
        orderItemRepository.saveAll(assigned);
        tailorRepository.delete(tailor);
    }

    private void applyFields(Tailor t, TailorRequest req) {
        t.setName(req.name().trim());
        t.setPhone(req.phone() != null ? req.phone().trim() : "");
        t.setSpecialty(req.specialty() != null ? req.specialty().trim() : "");
        t.setDailyCapacity(req.dailyCapacity());
        t.setDefaultPieceRate(req.defaultPieceRate() != null ? req.defaultPieceRate() : 0.0);
        if (req.active() != null) {
            t.setActive(req.active());
        }
    }

    private TailorWorkloadDto toWorkloadDto(Tailor t, LocalDate today) {
        List<OrderItem> items = orderItemRepository.findByTailorId(t.getId());
        long activeCount = 0;
        long dueTodayCount = 0;
        long completedCount = 0;
        double earnedWages = 0.0;
        double pendingWages = 0.0;

        for (OrderItem item : items) {
            int qty = item.getQuantity() != null ? item.getQuantity() : 1;
            double wage = (item.getTailorWage() != null ? item.getTailorWage() : 0.0) * qty;
            if (item.getStatus() == OrderStatus.READY || item.getStatus() == OrderStatus.DELIVERED) {
                completedCount += qty;
                earnedWages += wage;
            } else {
                activeCount += qty;
                pendingWages += wage;
                if (item.getOrder() != null && today.equals(item.getOrder().getDeliveryDate())) {
                    dueTodayCount += qty;
                }
            }
        }

        return new TailorWorkloadDto(
                t.getId(),
                t.getName(),
                t.getPhone(),
                t.getSpecialty(),
                t.getDailyCapacity(),
                t.getDefaultPieceRate(),
                t.isActive(),
                activeCount,
                dueTodayCount,
                completedCount,
                Math.round(earnedWages * 100.0) / 100.0,
                Math.round(pendingWages * 100.0) / 100.0
        );
    }
}
