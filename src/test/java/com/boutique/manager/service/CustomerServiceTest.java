package com.boutique.manager.service;

import com.boutique.manager.dto.CustomerRequest;
import com.boutique.manager.dto.CustomerResponse;
import com.boutique.manager.dto.MeasurementDto;
import com.boutique.manager.exception.DuplicatePhoneException;
import com.boutique.manager.exception.InvalidMeasurementException;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.Measurement;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.MeasurementHistoryRepository;
import com.boutique.manager.repository.OrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private MeasurementHistoryRepository measurementHistoryRepository;

    @InjectMocks
    private CustomerService customerService;

    @Test
    @DisplayName("Should create customer with expanded measurements and record first history entry")
    void createCustomer_success() {
        MeasurementDto measurement = new MeasurementDto(
                36.0, 30.0, 39.0, 14.5, 10.0, 16.0, 14.5, 42.0,
                7.5, 9.0, 8.25, 31.0, 24.0, 38.0, 37.0, 46.0, 42.0,
                "Boat neck", null);
        CustomerRequest request = new CustomerRequest("Ananya Kulkarni", "9845011223", "Main Road", measurement);

        when(customerRepository.existsByPhone("9845011223")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            customer.setId(1L);
            return customer;
        });

        CustomerResponse response = customerService.createCustomer(request);

        assertEquals(1L, response.id());
        assertEquals("Ananya Kulkarni", response.name());
        assertNotNull(response.measurement());
        assertEquals(36.0, response.measurement().bust());
        assertEquals(8.25, response.measurement().apexPoint());
        assertEquals(46.0, response.measurement().bottomRound());
        verify(customerRepository).save(any(Customer.class));
        verify(measurementHistoryRepository).save(any());
    }

    @Test
    @DisplayName("Should reject duplicate phone number on creation")
    void createCustomer_duplicatePhone_throwsException() {
        CustomerRequest request = new CustomerRequest("Priya", "9845011223", "Street 1", null);
        when(customerRepository.existsByPhone("9845011223")).thenReturn(true);

        assertThrows(DuplicatePhoneException.class, () -> customerService.createCustomer(request));
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should reject non-positive measurement values")
    void createCustomer_negativeMeasurement_throwsException() {
        MeasurementDto badMeasurement = new MeasurementDto(
                -34.0, 28.0, null, null, null, null, null, null, "Note", null);
        CustomerRequest request = new CustomerRequest("Megha", "9739044556", "2nd Cross", badMeasurement);

        when(customerRepository.existsByPhone("9739044556")).thenReturn(false);

        InvalidMeasurementException ex = assertThrows(
                InvalidMeasurementException.class,
                () -> customerService.createCustomer(request));
        assertTrue(ex.getMessage().contains("Bust"));
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("Updating measurements archives the previous fitting before overwriting")
    void updateCustomer_recordsMeasurementHistory() {
        Customer customer = new Customer();
        customer.setId(2L);
        customer.setName("Megha Patil");
        customer.setPhone("9739044556");
        Measurement oldMeasurement = new Measurement();
        oldMeasurement.setBust(34.0);
        oldMeasurement.setWaist(28.0);
        customer.setMeasurement(oldMeasurement);

        MeasurementDto newMeasurement = new MeasurementDto(
                35.0, 29.0, 38.0, 14.0, 16.0, 15.5, 14.0, 44.0, "Note", null);
        CustomerRequest request = new CustomerRequest("Megha Patil", "9739044556", "Vidya Nagar", newMeasurement);

        when(customerRepository.findById(2L)).thenReturn(Optional.of(customer));
        when(customerRepository.findByPhone("9739044556")).thenReturn(Optional.of(customer));
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(measurementHistoryRepository.findByCustomerIdOrderByRecordedAtDesc(2L)).thenReturn(List.of());
        when(orderRepository.findByCustomerIdOrderByOrderDateDesc(2L)).thenReturn(List.of());

        CustomerResponse response = customerService.updateCustomer(2L, request);

        assertEquals(35.0, response.measurement().bust());
        verify(measurementHistoryRepository).save(any());
    }

    @Test
    @DisplayName("Should block deletion when customer has active undelivered orders")
    void deleteCustomer_withActiveOrders_throwsIllegalState() {
        Customer customer = new Customer();
        customer.setId(5L);
        customer.setName("Lakshmi");

        when(customerRepository.findById(5L)).thenReturn(Optional.of(customer));
        when(orderRepository.existsByCustomerIdAndStatusNot(5L, OrderStatus.DELIVERED)).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> customerService.deleteCustomer(5L));
        verify(customerRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Should throw ResourceNotFoundException when customer ID does not exist")
    void getCustomerById_notFound_throwsException() {
        when(customerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> customerService.getCustomerById(99L));
    }
}
