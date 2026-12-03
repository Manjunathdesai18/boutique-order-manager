package com.boutique.manager.controller;

import com.boutique.manager.model.AppUser;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.Measurement;
import com.boutique.manager.model.Order;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.model.UserRole;
import com.boutique.manager.repository.AppUserRepository;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardAnalyticsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    private Customer savedCustomer;

    @BeforeEach
    void resetDatabase() {
        orderRepository.deleteAll();
        // Customer logins created by other integration tests hold a foreign
        // key to customers; remove them before clearing the customer table.
        appUserRepository.findAll().stream()
                .filter(user -> user.getRole() == UserRole.CUSTOMER)
                .forEach(appUserRepository::delete);
        customerRepository.deleteAll();

        Customer c = new Customer();
        c.setName("Megha Patil");
        c.setPhone("9739044556");
        c.setAddress("Vidya Nagar");
        Measurement m = new Measurement();
        m.setBust(34.0);
        m.setWaist(28.0);
        c.setMeasurement(m);
        savedCustomer = customerRepository.save(c);

        LocalDate today = LocalDate.now();
        LocalDate currentMonthDay = today.withDayOfMonth(1);
        LocalDate lastMonthDay = currentMonthDay.minusMonths(1);

        // 1. Current month - Overdue & active (Balance: 700)
        saveOrder("ORD-TEST-0001", "Silk Blouse", 1200.0, 500.0,
                currentMonthDay, today.minusDays(1), OrderStatus.STITCHING);

        // 2. Current month - Due today & Ready (Balance: 1000)
        saveOrder("ORD-TEST-0002", "Anarkali Suit", 1800.0, 800.0,
                currentMonthDay, today, OrderStatus.READY);

        // 3. Last month - Delivered & fully paid (Balance: 0)
        saveOrder("ORD-TEST-0003", "Bridal Lehenga", 4000.0, 4000.0,
                lastMonthDay, lastMonthDay.plusDays(5), OrderStatus.DELIVERED);
    }

    @Test
    @WithMockUser(username = "admin", roles = "OWNER")
    @DisplayName("Dashboard summary and monthly analytics endpoints return accurate aggregates")
    void dashboardSummaryAndMonthlyAnalytics_returnExpectedValues() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeOrders").value(2))
                .andExpect(jsonPath("$.dueToday").value(1))
                .andExpect(jsonPath("$.overdueOrders").value(1))
                .andExpect(jsonPath("$.readyForPickup").value(1))
                .andExpect(jsonPath("$.totalPendingBalance").value(1700.0));

        String currentMonthLabel = YearMonth.now()
                .format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));

        mockMvc.perform(get("/api/dashboard/monthly?months=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].orderCount").value(1))
                .andExpect(jsonPath("$[0].totalCollected").value(4000.0))
                .andExpect(jsonPath("$[1].month").value(currentMonthLabel))
                .andExpect(jsonPath("$[1].orderCount").value(2))
                .andExpect(jsonPath("$[1].totalBilled").value(3000.0))
                .andExpect(jsonPath("$[1].totalCollected").value(1300.0))
                .andExpect(jsonPath("$[1].pendingBalance").value(1700.0));
    }

    @Test
    @WithMockUser(username = "admin", roles = "OWNER")
    @DisplayName("CSV export endpoint returns downloadable UTF-8 CSV containing orders")
    void exportOrdersCsv_returnsCsvContent() throws Exception {
        mockMvc.perform(get("/api/orders/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/csv")))
                .andExpect(content().string(containsString("Order Number,Customer Name")))
                .andExpect(content().string(containsString("ORD-TEST-0001")))
                .andExpect(content().string(containsString("Megha Patil")));
    }

    private void saveOrder(String orderNumber, String garmentType, double totalPrice, double advancePaid,
                           LocalDate orderDate, LocalDate deliveryDate, OrderStatus status) {
        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setCustomer(savedCustomer);
        order.setGarmentType(garmentType);
        order.setTotalPrice(totalPrice);
        order.setAdvancePaid(advancePaid);
        order.setOrderDate(orderDate);
        order.setDeliveryDate(deliveryDate);
        order.setStatus(status);
        orderRepository.save(order);
    }
}
