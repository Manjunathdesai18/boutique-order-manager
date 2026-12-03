package com.boutique.manager.service;

import com.boutique.manager.dto.DashboardSummary;
import com.boutique.manager.dto.MeasurementDto;
import com.boutique.manager.dto.MonthlySummaryDto;
import com.boutique.manager.dto.OrderItemRequest;
import com.boutique.manager.dto.OrderRequest;
import com.boutique.manager.dto.OrderResponse;
import com.boutique.manager.dto.PaymentRequest;
import com.boutique.manager.exception.InvalidPaymentException;
import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.Measurement;
import com.boutique.manager.model.Order;
import com.boutique.manager.model.OrderItem;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.model.PaymentMode;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.OrderRepository;
import com.boutique.manager.repository.TailorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private TailorRepository tailorRepository;

    @Mock
    private OrderNumberGenerator orderNumberGenerator;

    @Mock
    private BoutiqueSettingsService settingsService;

    @Mock
    private UpiQrService upiQrService;

    @Mock
    private PhotoStorageService photoStorageService;

    @InjectMocks
    private OrderService orderService;

    private Customer sampleCustomer;

    @BeforeEach
    void setUp() {
        sampleCustomer = new Customer();
        sampleCustomer.setId(1L);
        sampleCustomer.setName("Ananya Kulkarni");
        sampleCustomer.setPhone("9845011223");

        Measurement measurement = new Measurement();
        measurement.setBust(36.0);
        measurement.setWaist(30.0);
        sampleCustomer.setMeasurement(measurement);

        BoutiqueSettings settings = new BoutiqueSettings();
        settings.setShopName("Test Boutique");
        settings.setGstPercent(5.0);
        settings.setUpiId("test@upi");
        settings.setUpiPayeeName("Test Boutique");
        lenient().when(settingsService.getOrCreateEntity()).thenReturn(settings);
    }

    @Test
    @DisplayName("Multi-item order aggregates line totals, GST, balance and stores a measurement snapshot")
    void createOrder_multiItem_calculatesTotalsAndSnapshot() {
        OrderRequest request = new OrderRequest(
                1L,
                null,
                "Maroon silk lot",
                "Gold piping for both blouses",
                null,
                500.0,
                PaymentMode.UPI,
                "UPI/12345",
                "Booking advance",
                LocalDate.now().plusDays(2),
                LocalDate.now().plusDays(6),
                List.of(
                        new OrderItemRequest("Silk Blouse", 2, 1000.0,
                                "Maroon Kanchipuram silk", "Princess cut", null, null),
                        new OrderItemRequest("Saree Fall & Pico", 1, 400.0,
                                "Peach chiffon", "Fall with matching thread", null, null)
                ));

        when(customerRepository.findById(1L)).thenReturn(Optional.of(sampleCustomer));
        when(orderNumberGenerator.next()).thenReturn("ORD-2026-0001");
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(10L);
            return order;
        });

        OrderResponse response = orderService.createOrder(request);

        assertEquals("ORD-2026-0001", response.orderNumber());
        assertEquals(2400.0, response.subtotalAmount());
        assertEquals(5.0, response.gstPercent());
        assertEquals(120.0, response.gstAmount());
        assertEquals(2520.0, response.totalPrice());
        assertEquals(500.0, response.advancePaid());
        assertEquals(2020.0, response.balanceAmount());
        assertEquals(2, response.items().size());
        assertEquals(2000.0, response.items().get(0).lineTotal());
        assertEquals(1, response.payments().size());
        assertEquals(PaymentMode.UPI, response.payments().get(0).paymentMode());
        assertNotNull(response.measurementSnapshot());
        assertEquals(36.0, response.measurementSnapshot().bust());
        assertEquals(OrderStatus.RECEIVED, response.status());
        assertFalse(response.overdue());
    }

    @Test
    @DisplayName("Legacy quick-booking without line items still creates a valid order")
    void createOrder_legacySingleGarment_stillSupported() {
        OrderRequest request = new OrderRequest(
                1L, "Cotton Kurti", "Mustard cotton", "Mandarin collar",
                1000.0, 200.0, LocalDate.now().plusDays(4));

        when(customerRepository.findById(1L)).thenReturn(Optional.of(sampleCustomer));
        when(orderNumberGenerator.next()).thenReturn("ORD-2026-0002");
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(11L);
            return order;
        });

        OrderResponse response = orderService.createOrder(request);

        assertEquals(1000.0, response.totalPrice());
        assertEquals(200.0, response.advancePaid());
        assertEquals(800.0, response.balanceAmount());
        assertTrue(response.items().isEmpty());
        assertEquals("Cotton Kurti", response.garmentType());
    }

    @Test
    @DisplayName("Should reject order when advance exceeds the calculated total")
    void createOrder_advanceExceedsTotal_throwsInvalidPayment() {
        OrderRequest request = new OrderRequest(
                1L, "Kurti", "Cotton", "Straight cut",
                800.0, 1000.0, LocalDate.now().plusDays(3));

        when(customerRepository.findById(1L)).thenReturn(Optional.of(sampleCustomer));

        assertThrows(InvalidPaymentException.class, () -> orderService.createOrder(request));
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("Trial date after delivery date is rejected")
    void createOrder_trialAfterDelivery_throws() {
        OrderRequest request = new OrderRequest(
                1L,
                "Kurti",
                "Cotton",
                "Straight cut",
                800.0,
                0.0,
                PaymentMode.CASH,
                null,
                null,
                LocalDate.now().plusDays(9),
                LocalDate.now().plusDays(5),
                List.of());

        when(customerRepository.findById(1L)).thenReturn(Optional.of(sampleCustomer));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> orderService.createOrder(request));
        assertTrue(ex.getMessage().contains("Trial"));
    }

    @Test
    @DisplayName("Payments append to the ledger and reject overpayment")
    void recordPayment_appendsLedgerAndRejectsOverpayment() {
        Order order = new Order();
        order.setId(2L);
        order.setOrderNumber("ORD-2026-0003");
        order.setCustomer(sampleCustomer);
        order.setGarmentType("Lehenga");
        order.setTotalPrice(2000.0);
        order.setAdvancePaid(500.0);
        order.setOrderDate(LocalDate.now());
        order.setDeliveryDate(LocalDate.now().plusDays(5));
        order.setStatus(OrderStatus.STITCHING);

        when(orderRepository.findById(2L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThrows(InvalidPaymentException.class,
                () -> orderService.recordPayment(2L, new PaymentRequest(1600.0)));

        OrderResponse updated = orderService.recordPayment(2L,
                new PaymentRequest(1000.0, PaymentMode.CARD, "CARD/9988", "Balance part payment"));

        assertEquals(1500.0, updated.advancePaid());
        assertEquals(500.0, updated.balanceAmount());
        assertEquals(1, updated.payments().size());
        assertEquals(PaymentMode.CARD, updated.payments().get(0).paymentMode());
    }

    @Test
    @DisplayName("Item-level stitching status rolls the order status up correctly")
    void updateItemStatus_derivesOrderStatus() {
        Order order = new Order();
        order.setId(3L);
        order.setOrderNumber("ORD-2026-0004");
        order.setCustomer(sampleCustomer);
        order.setTotalPrice(2000.0);
        order.setOrderDate(LocalDate.now());
        order.setDeliveryDate(LocalDate.now().plusDays(4));
        order.setStatus(OrderStatus.RECEIVED);

        OrderItem blouse = new OrderItem();
        blouse.setId(100L);
        blouse.setGarmentType("Blouse");
        blouse.setQuantity(1);
        blouse.setUnitPrice(1200.0);
        blouse.setStatus(OrderStatus.RECEIVED);
        order.addItem(blouse);

        OrderItem kurti = new OrderItem();
        kurti.setId(101L);
        kurti.setGarmentType("Kurti");
        kurti.setQuantity(1);
        kurti.setUnitPrice(800.0);
        kurti.setStatus(OrderStatus.READY);
        order.addItem(kurti);

        when(orderRepository.findById(3L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderResponse inStitching = orderService.updateItemStatus(3L, 100L, "STITCHING");
        assertEquals(OrderStatus.STITCHING, inStitching.status());

        OrderResponse allReady = orderService.updateItemStatus(3L, 100L, "READY");
        assertEquals(OrderStatus.READY, allReady.status());
    }

    @Test
    @DisplayName("Dashboard summary counts trials and pending balances")
    void getDashboardSummary_countsTrialsAndBalances() {
        LocalDate today = LocalDate.now();

        Order trialOrder = new Order();
        trialOrder.setId(4L);
        trialOrder.setCustomer(sampleCustomer);
        trialOrder.setTotalPrice(1000.0);
        trialOrder.setAdvancePaid(200.0);
        trialOrder.setOrderDate(today);
        trialOrder.setTrialDate(today.plusDays(1));
        trialOrder.setDeliveryDate(today.plusDays(6));
        trialOrder.setStatus(OrderStatus.STITCHING);

        when(orderRepository.findAll()).thenReturn(List.of(trialOrder));

        DashboardSummary summary = orderService.getDashboardSummary();

        assertEquals(1, summary.activeOrders());
        assertEquals(1, summary.trialDueNext3Days());
        assertEquals(800.0, summary.totalPendingBalance());
    }

    @Test
    @DisplayName("Should aggregate monthly billing and collections accurately")
    void getMonthlySummary_aggregatesBuckets() {
        LocalDate today = LocalDate.now();
        Order order = new Order();
        order.setId(5L);
        order.setCustomer(sampleCustomer);
        order.setTotalPrice(1200.0);
        order.setAdvancePaid(400.0);
        order.setOrderDate(today);
        order.setDeliveryDate(today.plusDays(2));

        when(orderRepository.findAll()).thenReturn(List.of(order));

        List<MonthlySummaryDto> summary = orderService.getMonthlySummary(3);
        assertEquals(3, summary.size());

        String currentMonthLabel = YearMonth.from(today)
                .format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));
        MonthlySummaryDto currentBucket = summary.get(summary.size() - 1);
        assertEquals(currentMonthLabel, currentBucket.month());
        assertEquals(1L, currentBucket.orderCount());
        assertEquals(1200.0, currentBucket.totalBilled());
        assertEquals(400.0, currentBucket.totalCollected());
        assertEquals(800.0, currentBucket.pendingBalance());
    }
}
