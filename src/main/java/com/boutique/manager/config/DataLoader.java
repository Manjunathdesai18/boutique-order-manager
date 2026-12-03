package com.boutique.manager.config;

import com.boutique.manager.model.AppUser;
import com.boutique.manager.model.BoutiqueSettings;
import com.boutique.manager.model.Customer;
import com.boutique.manager.model.InventoryCategory;
import com.boutique.manager.model.InventoryItem;
import com.boutique.manager.model.Measurement;
import com.boutique.manager.model.MeasurementHistory;
import com.boutique.manager.model.Order;
import com.boutique.manager.model.OrderItem;
import com.boutique.manager.model.OrderMeasurementSnapshot;
import com.boutique.manager.model.OrderStatus;
import com.boutique.manager.model.PaymentMode;
import com.boutique.manager.model.PaymentTransaction;
import com.boutique.manager.model.Tailor;
import com.boutique.manager.model.UserRole;
import com.boutique.manager.repository.AppUserRepository;
import com.boutique.manager.repository.BoutiqueSettingsRepository;
import com.boutique.manager.repository.CustomerRepository;
import com.boutique.manager.repository.InventoryItemRepository;
import com.boutique.manager.repository.MeasurementHistoryRepository;
import com.boutique.manager.repository.OrderRepository;
import com.boutique.manager.repository.TailorRepository;
import com.boutique.manager.service.OrderNumberGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Seeds a useful demo dataset on a completely empty database. Everything is
 * idempotent: restarting the application never duplicates rows and never
 * overwrites data that a real shop has entered.
 */
@Component
public class DataLoader implements CommandLineRunner {

    private final AppUserRepository appUserRepository;
    private final BoutiqueSettingsRepository settingsRepository;
    private final CustomerRepository customerRepository;
    private final MeasurementHistoryRepository measurementHistoryRepository;
    private final OrderRepository orderRepository;
    private final TailorRepository tailorRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrderNumberGenerator orderNumberGenerator;

    @Value("${app.admin.username:admin}")
    private String defaultAdminUsername;

    @Value("${app.admin.password:boutique123}")
    private String defaultAdminPassword;

    public DataLoader(AppUserRepository appUserRepository,
                      BoutiqueSettingsRepository settingsRepository,
                      CustomerRepository customerRepository,
                      MeasurementHistoryRepository measurementHistoryRepository,
                      OrderRepository orderRepository,
                      TailorRepository tailorRepository,
                      InventoryItemRepository inventoryItemRepository,
                      PasswordEncoder passwordEncoder,
                      OrderNumberGenerator orderNumberGenerator) {
        this.appUserRepository = appUserRepository;
        this.settingsRepository = settingsRepository;
        this.customerRepository = customerRepository;
        this.measurementHistoryRepository = measurementHistoryRepository;
        this.orderRepository = orderRepository;
        this.tailorRepository = tailorRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.passwordEncoder = passwordEncoder;
        this.orderNumberGenerator = orderNumberGenerator;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedOwnerAccount();
        seedSettings();
        seedTailors();
        seedInventory();

        if (customerRepository.count() == 0) {
            seedCustomersAndOrders();
        }

        orderNumberGenerator.ensureCounterAtLeast(LocalDate.now().getYear(), 1L);
    }

    private void seedOwnerAccount() {
        if (appUserRepository.count() > 0) {
            return;
        }
        AppUser owner = new AppUser();
        owner.setUsername(defaultAdminUsername.trim().toLowerCase());
        owner.setFullName("Boutique Owner");
        owner.setPasswordHash(passwordEncoder.encode(defaultAdminPassword));
        owner.setRole(UserRole.OWNER);
        owner.setActive(true);
        appUserRepository.save(owner);
    }

    private void seedSettings() {
        if (settingsRepository.existsById(1L)) {
            return;
        }
        BoutiqueSettings settings = new BoutiqueSettings();
        settings.setId(1L);
        settings.setShopName("Boutique & Tailoring Studio");
        settings.setShopTagline("Custom Women's Stitching & Designer Wear");
        settings.setShopPhone("");
        settings.setShopAddress("");
        settings.setWhatsappCountryCode("91");
        settings.setGstPercent(0.0);
        settings.setGstin("");
        settings.setUpiId("");
        settings.setUpiPayeeName("Boutique Studio");
        settingsRepository.save(settings);
    }

    private void seedTailors() {
        if (tailorRepository.count() > 0) {
            return;
        }
        tailorRepository.save(tailor("Ramesh Kumar", "9900112233", "Cutting Master", 5, 150.0));
        tailorRepository.save(tailor("Sunita Devi", "9811223344", "Blouse & Kurti Stitching", 4, 220.0));
        tailorRepository.save(tailor("Imran Shaikh", "9722334455", "Lehenga, Gown & Heavy Work", 2, 650.0));
    }

    private Tailor tailor(String name, String phone, String specialty, int capacity, double pieceRate) {
        Tailor tailor = new Tailor();
        tailor.setName(name);
        tailor.setPhone(phone);
        tailor.setSpecialty(specialty);
        tailor.setDailyCapacity(capacity);
        tailor.setDefaultPieceRate(pieceRate);
        tailor.setActive(true);
        return tailor;
    }

    private void seedInventory() {
        if (inventoryItemRepository.count() > 0) {
            return;
        }
        inventoryItemRepository.save(inventory("FAB-001", "Kanchipuram Silk - Maroon",
                InventoryCategory.FABRIC, "meters", 9, 4, 850, 1150, "Sri Lakshmi Silks"));
        inventoryItemRepository.save(inventory("LIN-001", "Cotton Lining Cloth",
                InventoryCategory.LINING, "meters", 45, 15, 95, 120, "Balaji Textiles"));
        inventoryItemRepository.save(inventory("LIN-002", "Crepe Lining Cloth",
                InventoryCategory.LINING, "meters", 8, 10, 110, 145, "Balaji Textiles"));
        inventoryItemRepository.save(inventory("TRM-001", "Gold Zari Border",
                InventoryCategory.TRIM_LACE, "meters", 12, 5, 180, 240, "Zari House"));
        inventoryItemRepository.save(inventory("TRM-002", "Latkan Tassels (Pair)",
                InventoryCategory.ACCESSORY, "pairs", 30, 10, 35, 60, "Zari House"));
        inventoryItemRepository.save(inventory("RM-001", "Ready-Made Cotton Kurti",
                InventoryCategory.READY_MADE, "pieces", 6, 3, 420, 699, "Jaipur Wholesale"));
        inventoryItemRepository.save(inventory("RM-002", "Ready-Made Georgette Saree",
                InventoryCategory.READY_MADE, "pieces", 4, 2, 1250, 1899, "Surat Saree Mart"));
    }

    private InventoryItem inventory(String sku, String name, InventoryCategory category, String unit,
                                    double quantity, double reorderLevel, double unitCost,
                                    double sellingPrice, String supplier) {
        InventoryItem item = new InventoryItem();
        item.setSku(sku);
        item.setName(name);
        item.setCategory(category);
        item.setUnit(unit);
        item.setQuantityInStock(quantity);
        item.setReorderLevel(reorderLevel);
        item.setUnitCost(unitCost);
        item.setSellingPrice(sellingPrice);
        item.setSupplierName(supplier);
        return item;
    }

    private void seedCustomersAndOrders() {
        Tailor cuttingMaster = tailorRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(t -> t.getName().startsWith("Ramesh")).findFirst().orElse(null);
        Tailor blouseSpecialist = tailorRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(t -> t.getName().startsWith("Sunita")).findFirst().orElse(null);
        Tailor heavyWorkMaster = tailorRepository.findByActiveTrueOrderByNameAsc().stream()
                .filter(t -> t.getName().startsWith("Imran")).findFirst().orElse(null);

        LocalDate today = LocalDate.now();

        // ---------------- Customer 1 ----------------
        Customer ananya = new Customer();
        ananya.setName("Ananya Kulkarni");
        ananya.setPhone("9845011223");
        ananya.setAddress("Main Road, Gandhi Nagar");
        Measurement m1 = measurement(36.0, 30.0, 39.0, 14.5, 10.5, 16.0, 14.5, 42.0,
                7.5, 9.0, 8.25, 31.0, null, null, null, null, null,
                "Prefers boat neck with back hooks and cotton lining.");
        ananya.setMeasurement(m1);
        ananya = customerRepository.save(ananya);
        measurementHistoryRepository.save(history(ananya, 34.5, 29.0, 38.0, 14.0, 10.0, 15.5,
                14.0, 42.0, today.minusMonths(8)));

        // ---------------- Customer 2 ----------------
        Customer megha = new Customer();
        megha.setName("Megha Patil");
        megha.setPhone("9739044556");
        megha.setAddress("2nd Cross, Vidya Nagar");
        megha.setMeasurement(measurement(34.0, 28.5, 37.0, 14.0, 16.0, 15.5, 14.0, 44.0,
                6.5, 8.0, 7.75, 29.0, 24.0, 38.0, 37.0, null, null,
                "Slim fit sleeves, deep round back neck with dori."));
        megha = customerRepository.save(megha);
        measurementHistoryRepository.save(history(megha, 34.0, 29.0, 37.0, 14.0, 16.0, 15.5,
                14.0, 44.0, today.minusMonths(5)));

        // ---------------- Customer 3 ----------------
        Customer lakshmi = new Customer();
        lakshmi.setName("Lakshmi Rao");
        lakshmi.setPhone("9900177889");
        lakshmi.setAddress("Temple Street, Old Town");
        lakshmi.setMeasurement(measurement(38.0, 33.0, 41.5, 15.0, 9.0, 17.0, 15.0, 40.0,
                8.0, 9.5, 9.0, 34.0, 26.0, 40.0, 40.0, 46.0, 42.0,
                "Comfortable fit around waist; prefers side zip on kurtis and lehenga."));
        lakshmi = customerRepository.save(lakshmi);
        measurementHistoryRepository.save(history(lakshmi, 38.0, 32.0, 41.0, 15.0, 9.0, 17.0,
                15.0, 40.0, today.minusMonths(3)));

        // ---------------- Orders ----------------
        Order overdue = baseOrder("ORD-" + today.getYear() + "-0001", ananya, today.minusDays(9),
                today.minusDays(4), today.minusDays(1), OrderStatus.STITCHING, "Maroon Kanchipuram silk with cotton lining",
                "Princess cut, gold piping, elbow sleeves");
        addItem(overdue, "Designer Silk Blouse", 2, 1200.0, blouseSpecialist, 200.0,
                "Maroon Kanchipuram silk", "Princess cut, gold piping");
        addItem(overdue, "Saree Fall & Pico", 1, 250.0, cuttingMaster, 40.0,
                "Peach chiffon saree", "Fall + pico with matching thread");
        addPayment(overdue, 800.0, PaymentMode.UPI, "UPI/4411220099", "Advance at booking");
        saveOrder(overdue);

        Order dueToday = baseOrder("ORD-" + today.getYear() + "-0002", megha, today.minusDays(4),
                today.minusDays(1), today, OrderStatus.READY, "Pastel green georgette with crepe lining",
                "Sweetheart neck, 3/4 sleeves, latkan tassels");
        addItem(dueToday, "Anarkali Salwar Suit", 1, 1800.0, blouseSpecialist, 320.0,
                "Pastel green georgette", "Sweetheart neck, latkan tassels");
        addPayment(dueToday, 800.0, PaymentMode.CASH, null, "Advance at booking");
        addPayment(dueToday, 500.0, PaymentMode.UPI, "UPI/7712004411", "Part payment on trial");
        saveOrder(dueToday);

        Order bridal = baseOrder("ORD-" + today.getYear() + "-0003", lakshmi, today.minusDays(6),
                today.plusDays(1), today.plusDays(2), OrderStatus.CUTTING,
                "Royal blue raw silk with heavy border", "Padded choli, can-can skirt, side zip");
        addItem(bridal, "Bridal Lehenga Choli", 1, 4500.0, heavyWorkMaster, 900.0,
                "Royal blue raw silk", "Padded choli, can-can skirt");
        addPayment(bridal, 2000.0, PaymentMode.BANK_TRANSFER, "NEFT/8899", "Advance at booking");
        saveOrder(bridal);

        Order kurti = baseOrder("ORD-" + today.getYear() + "-0004", ananya, today,
                null, today.plusDays(6), OrderStatus.RECEIVED,
                "Mustard printed handloom cotton", "Mandarin collar, front slit, pocket on right side");
        addItem(kurti, "Cotton Daily Kurti", 2, 650.0, cuttingMaster, 110.0,
                "Mustard handloom cotton", "Mandarin collar, front slit");
        addPayment(kurti, 200.0, PaymentMode.CASH, null, "Advance at booking");
        saveOrder(kurti);

        Order delivered = baseOrder("ORD-" + today.getYear() + "-0005", megha, today.minusDays(12),
                null, today.minusDays(3), OrderStatus.DELIVERED,
                "Peach chiffon saree", "Tighten waist by 1 inch and attach tassels");
        addItem(delivered, "Saree Fall & Pico + Blouse Alteration", 1, 400.0, cuttingMaster, 60.0,
                "Peach chiffon saree", "Tighten waist, attach tassels");
        addPayment(delivered, 400.0, PaymentMode.CASH, null, "Paid in full at delivery");
        saveOrder(delivered);

        Order gown = baseOrder("ORD-" + today.getYear() + "-0006", lakshmi, today.minusDays(2),
                today.plusDays(1), today.plusDays(5), OrderStatus.STITCHING,
                "Wine velvet with sequin work", "Off-shoulder neckline with cape sleeves");
        addItem(gown, "Reception Gown", 1, 3200.0, heavyWorkMaster, 700.0,
                "Wine velvet", "Off-shoulder with cape sleeves");
        addItem(gown, "Inner Lining Blouse", 1, 600.0, blouseSpecialist, 150.0,
                "Cotton lining", "No padding, back hooks");
        addPayment(gown, 1000.0, PaymentMode.UPI, "UPI/6612003388", "Advance at booking");
        saveOrder(gown);

        orderNumberGenerator.ensureCounterAtLeast(today.getYear(), 7L);
    }

    private Measurement measurement(Double bust, Double waist, Double hip, Double shoulder,
                                    Double sleeve, Double armhole, Double blouseLength, Double kurtiLength,
                                    Double frontNeck, Double backNeck, Double apexPoint, Double blouseWaist,
                                    Double waistToKnee, Double salwarLength, Double palazzoLength,
                                    Double bottomRound, Double lehengaLength, String notes) {
        Measurement measurement = new Measurement();
        measurement.setBust(bust);
        measurement.setWaist(waist);
        measurement.setHip(hip);
        measurement.setShoulder(shoulder);
        measurement.setSleeveLength(sleeve);
        measurement.setArmhole(armhole);
        measurement.setBlouseLength(blouseLength);
        measurement.setKurtiLength(kurtiLength);
        measurement.setFrontNeckDepth(nonZero(frontNeck));
        measurement.setBackNeckDepth(nonZero(backNeck));
        measurement.setApexPoint(nonZero(apexPoint));
        measurement.setBlouseWaist(nonZero(blouseWaist));
        measurement.setWaistToKnee(nonZero(waistToKnee));
        measurement.setSalwarLength(nonZero(salwarLength));
        measurement.setPalazzoLength(nonZero(palazzoLength));
        measurement.setBottomRound(nonZero(bottomRound));
        measurement.setLehengaLength(nonZero(lehengaLength));
        measurement.setNotes(notes);
        return measurement;
    }

    private Double nonZero(Double value) {
        return value == null || value == 0 ? null : value;
    }

    private MeasurementHistory history(Customer customer, Double bust, Double waist, Double hip,
                                       Double shoulder, Double sleeve, Double armhole,
                                       Double blouseLength, Double kurtiLength, LocalDate recordedOn) {
        MeasurementHistory history = new MeasurementHistory();
        history.setCustomer(customer);
        history.setBust(bust);
        history.setWaist(waist);
        history.setHip(hip);
        history.setShoulder(shoulder);
        history.setSleeveLength(sleeve);
        history.setArmhole(armhole);
        history.setBlouseLength(blouseLength);
        history.setKurtiLength(kurtiLength);
        history.setNotes("Older fitting recorded during a previous visit.");
        history.setRecordedAt(recordedOn.atTime(11, 0));
        return history;
    }

    private Order baseOrder(String orderNumber, Customer customer, LocalDate orderDate,
                            LocalDate trialDate, LocalDate deliveryDate, OrderStatus status,
                            String fabricDetails, String designNotes) {
        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setCustomer(customer);
        order.setOrderDate(orderDate);
        order.setTrialDate(trialDate);
        order.setDeliveryDate(deliveryDate);
        order.setStatus(status);
        order.setFabricDetails(fabricDetails);
        order.setDesignNotes(designNotes);
        order.setGstPercent(0.0);
        order.setGstAmount(0.0);
        return order;
    }

    private void addItem(Order order, String garmentType, int quantity, double unitPrice,
                         Tailor tailor, double wage, String fabricDetails, String designNotes) {
        OrderItem item = new OrderItem();
        item.setGarmentType(garmentType);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setLineTotal(Math.round(quantity * unitPrice * 100.0) / 100.0);
        item.setTailor(tailor);
        item.setTailorWage(wage);
        item.setFabricDetails(fabricDetails);
        item.setDesignNotes(designNotes);
        item.setStatus(order.getStatus());
        order.addItem(item);
    }

    private void addPayment(Order order, double amount, PaymentMode mode, String reference, String note) {
        PaymentTransaction transaction = new PaymentTransaction();
        transaction.setAmount(amount);
        transaction.setPaymentMode(mode);
        transaction.setReferenceNumber(reference);
        transaction.setNote(note);
        transaction.setPaidAt(LocalDateTime.now().minusDays(1));
        order.addPayment(transaction);
    }

    private void saveOrder(Order order) {
        double subtotal = order.getItems().stream()
                .mapToDouble(item -> item.getLineTotal() == null ? 0.0 : item.getLineTotal())
                .sum();
        subtotal = Math.round(subtotal * 100.0) / 100.0;
        double gstAmount = Math.round(subtotal * (order.getGstPercent() == null ? 0.0 : order.getGstPercent()) / 100.0 * 100.0) / 100.0;
        double total = Math.round((subtotal + gstAmount) * 100.0) / 100.0;
        double paid = order.getPayments().stream()
                .mapToDouble(payment -> payment.getAmount() == null ? 0.0 : payment.getAmount())
                .sum();
        paid = Math.round(paid * 100.0) / 100.0;

        order.setSubtotalAmount(subtotal);
        order.setGstAmount(gstAmount);
        order.setTotalPrice(total);
        order.setAdvancePaid(paid);
        order.setGarmentType(order.getItems().stream()
                .map(item -> item.getQuantity() + " × " + item.getGarmentType())
                .reduce((left, right) -> left + ", " + right)
                .orElse("Tailoring Order"));

        // Freeze the fitting exactly as it was on the booking date.
        OrderMeasurementSnapshot snapshot = new OrderMeasurementSnapshot();
        snapshot.copyMeasurementsFrom(order.getCustomer().getMeasurement());
        snapshot.setCapturedAt(order.getOrderDate().atTime(10, 30));
        order.setMeasurementSnapshot(snapshot);

        order.recalculateAdvanceFromLedger();
        orderRepository.save(order);
    }
}
