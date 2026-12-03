package com.boutique.manager.service;

import com.boutique.manager.dto.CustomerRequest;
import com.boutique.manager.dto.CustomerResponse;
import com.boutique.manager.dto.MeasurementDto;
import com.boutique.manager.dto.OrderItemResponse;
import com.boutique.manager.dto.OrderResponse;
import com.boutique.manager.dto.PagedResponse;
import com.boutique.manager.exception.DuplicatePhoneException;
import com.boutique.manager.exception.InvalidMeasurementException;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.Measurement;
import com.boutique.manager.model.MeasurementFields;
import com.boutique.manager.model.MeasurementHistory;
import com.boutique.manager.model.Order;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.MeasurementHistoryRepository;
import com.boutique.manager.repository.OrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CustomerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final MeasurementHistoryRepository measurementHistoryRepository;

    public CustomerService(CustomerRepository customerRepository,
                           OrderRepository orderRepository,
                           MeasurementHistoryRepository measurementHistoryRepository) {
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.measurementHistoryRepository = measurementHistoryRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<CustomerResponse> getAllCustomers(String search, int page, int size) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                size <= 0 ? 20 : Math.min(size, MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Customer> result = (search != null && !search.isBlank())
                ? customerRepository.searchByNameOrPhonePaged(search.trim(), pageable)
                : customerRepository.findAllByOrderByCreatedAtDesc(pageable);

        return new PagedResponse<>(
                result.getContent().stream().map(customer -> toResponse(customer, false)).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast()
        );
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));
        return toResponse(customer, true);
    }

    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        String cleanPhone = request.phone().trim();
        if (customerRepository.existsByPhone(cleanPhone)) {
            throw new DuplicatePhoneException("A customer with phone number " + cleanPhone + " already exists.");
        }
        validateMeasurement(request.measurement());

        Customer customer = new Customer();
        customer.setName(request.name().trim());
        customer.setPhone(cleanPhone);
        customer.setAddress(request.address() != null ? request.address().trim() : "");

        Measurement measurement = new Measurement();
        applyMeasurement(measurement, request.measurement());
        customer.setMeasurement(measurement);

        Customer saved = customerRepository.save(customer);
        recordHistory(saved, measurement);
        return toResponse(saved, false);
    }

    @Transactional
    public CustomerResponse updateCustomer(Long id, CustomerRequest request) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));

        String cleanPhone = request.phone().trim();
        customerRepository.findByPhone(cleanPhone).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new DuplicatePhoneException(
                        "Phone number " + cleanPhone + " is already registered to another customer.");
            }
        });
        validateMeasurement(request.measurement());

        customer.setName(request.name().trim());
        customer.setPhone(cleanPhone);
        customer.setAddress(request.address() != null ? request.address().trim() : "");

        Measurement measurement = customer.getMeasurement();
        if (measurement == null) {
            measurement = new Measurement();
            customer.setMeasurement(measurement);
        } else if (hasAnyValue(measurement)) {
            // Preserve the previous fitting before overwriting the live card.
            recordHistory(customer, measurement);
        }
        applyMeasurement(measurement, request.measurement());

        Customer updated = customerRepository.save(customer);
        return toResponse(updated, true);
    }

    @Transactional
    public void deleteCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));

        boolean hasActiveOrders = orderRepository.existsByCustomerIdAndStatusNot(id, OrderStatus.DELIVERED);
        if (hasActiveOrders) {
            throw new IllegalStateException("Cannot delete customer while active (undelivered) orders exist.");
        }
        customerRepository.delete(customer);
    }

    // ------------------------------------------------------------------
    // Validation & mapping
    // ------------------------------------------------------------------

    private void recordHistory(Customer customer, MeasurementFields source) {
        MeasurementHistory history = new MeasurementHistory();
        history.copyMeasurementsFrom(source);
        history.setCustomer(customer);
        measurementHistoryRepository.save(history);
    }

    private boolean hasAnyValue(MeasurementFields measurement) {
        return measurement.getBust() != null
                || measurement.getWaist() != null
                || measurement.getHip() != null
                || measurement.getShoulder() != null
                || measurement.getSleeveLength() != null
                || measurement.getArmhole() != null
                || measurement.getBlouseLength() != null
                || measurement.getKurtiLength() != null
                || measurement.getFrontNeckDepth() != null
                || measurement.getBackNeckDepth() != null
                || measurement.getApexPoint() != null
                || measurement.getBlouseWaist() != null
                || measurement.getWaistToKnee() != null
                || measurement.getSalwarLength() != null
                || measurement.getPalazzoLength() != null
                || measurement.getBottomRound() != null
                || measurement.getLehengaLength() != null
                || (measurement.getNotes() != null && !measurement.getNotes().isBlank());
    }

    private void validateMeasurement(MeasurementDto dto) {
        if (dto == null) {
            return;
        }
        checkPositive(dto.bust(), "Bust");
        checkPositive(dto.waist(), "Waist");
        checkPositive(dto.hip(), "Hip");
        checkPositive(dto.shoulder(), "Shoulder");
        checkPositive(dto.sleeveLength(), "Sleeve length");
        checkPositive(dto.armhole(), "Armhole");
        checkPositive(dto.blouseLength(), "Blouse length");
        checkPositive(dto.kurtiLength(), "Kurti length");
        checkPositive(dto.frontNeckDepth(), "Front neck depth");
        checkPositive(dto.backNeckDepth(), "Back neck depth");
        checkPositive(dto.apexPoint(), "Apex / dart point");
        checkPositive(dto.blouseWaist(), "Blouse waist");
        checkPositive(dto.waistToKnee(), "Waist to knee");
        checkPositive(dto.salwarLength(), "Salwar length");
        checkPositive(dto.palazzoLength(), "Palazzo length");
        checkPositive(dto.bottomRound(), "Bottom round");
        checkPositive(dto.lehengaLength(), "Lehenga length");
    }

    private void checkPositive(Double value, String fieldName) {
        if (value != null && value <= 0) {
            throw new InvalidMeasurementException(fieldName + " measurement must be greater than zero.");
        }
    }

    private void applyMeasurement(Measurement target, MeasurementDto dto) {
        if (dto == null) {
            return;
        }
        target.setBust(dto.bust());
        target.setWaist(dto.waist());
        target.setHip(dto.hip());
        target.setShoulder(dto.shoulder());
        target.setSleeveLength(dto.sleeveLength());
        target.setArmhole(dto.armhole());
        target.setBlouseLength(dto.blouseLength());
        target.setKurtiLength(dto.kurtiLength());
        target.setFrontNeckDepth(dto.frontNeckDepth());
        target.setBackNeckDepth(dto.backNeckDepth());
        target.setApexPoint(dto.apexPoint());
        target.setBlouseWaist(dto.blouseWaist());
        target.setWaistToKnee(dto.waistToKnee());
        target.setSalwarLength(dto.salwarLength());
        target.setPalazzoLength(dto.palazzoLength());
        target.setBottomRound(dto.bottomRound());
        target.setLehengaLength(dto.lehengaLength());
        target.setNotes(dto.notes() != null ? dto.notes().trim() : null);
    }

    private CustomerResponse toResponse(Customer customer, boolean includeDetails) {
        Measurement measurement = customer.getMeasurement();
        MeasurementDto measurementDto = measurement == null
                ? null
                : measurementDto(measurement, measurement.getUpdatedAt());

        List<MeasurementDto> history = includeDetails
                ? measurementHistoryRepository.findByCustomerIdOrderByRecordedAtDesc(customer.getId())
                    .stream()
                    .map(entry -> measurementDto(entry, entry.getRecordedAt()))
                    .toList()
                : List.of();

        List<OrderResponse> orders = List.of();
        if (includeDetails) {
            LocalDate today = LocalDate.now();
            orders = orderRepository.findByCustomerIdOrderByOrderDateDesc(customer.getId())
                    .stream()
                    .map(order -> toOrderSummary(order, today))
                    .toList();
        }

        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getAddress(),
                customer.getCreatedAt(),
                measurementDto,
                orders,
                history
        );
    }

    private MeasurementDto measurementDto(MeasurementFields fields, LocalDateTime updatedAt) {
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
                updatedAt
        );
    }

    private OrderResponse toOrderSummary(Order order, LocalDate today) {
        boolean overdue = order.getStatus() != OrderStatus.DELIVERED
                && order.getDeliveryDate() != null
                && order.getDeliveryDate().isBefore(today);

        List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getId(),
                        item.getGarmentType(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getLineTotal(),
                        item.getFabricDetails(),
                        item.getDesignNotes(),
                        item.getStatus(),
                        item.getTailor() == null ? null : item.getTailor().getId(),
                        item.getTailor() == null ? null : item.getTailor().getName(),
                        item.getTailorWage()))
                .toList();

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
                List.of(),
                List.of(),
                null,
                null
        );
    }
}
