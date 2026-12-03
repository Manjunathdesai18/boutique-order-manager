package com.boutique.manager.service;

import com.boutique.manager.model.*;
import com.boutique.manager.repository.NotificationMessageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Builds and queues customer/steward emails. Rows are written inside the same
 * transaction as the order change, then delivered asynchronously by
 * {@link NotificationDispatcher}. A failed SMTP server therefore never breaks
 * checkout.
 */
@Service
public class NotificationService {

    private final NotificationMessageRepository notificationRepository;
    private final BoutiqueSettingsService settingsService;
    private final EmailService emailService;

    @Value("${app.public-url:}")
    private String publicUrl;

    public NotificationService(NotificationMessageRepository notificationRepository,
                               BoutiqueSettingsService settingsService,
                               EmailService emailService) {
        this.notificationRepository = notificationRepository;
        this.settingsService = settingsService;
        this.emailService = emailService;
    }

    @Transactional
    public void onOrderPlaced(ShopOrder order) {
        if (!notificationsEnabled()) return;
        String number = order.getOrderNumber();
        String customerEmail = trim(order.getCustomerEmail());
        if (!customerEmail.isBlank()) {
            enqueue(customerEmail, "Order " + number + " received — " + shopName(),
                    customerOrderPlacedBody(order), number);
        }
        String ownerEmail = ownerEmail();
        if (!ownerEmail.isBlank()) {
            enqueue(ownerEmail, "New online order " + number + " — " + money(order.getTotalAmount()),
                    ownerNewOrderBody(order), number);
        }
    }

    @Transactional
    public void onUpiReferenceSubmitted(ShopOrder order) {
        if (!notificationsEnabled()) return;
        String number = order.getOrderNumber();
        String reference = trim(order.getPaymentReference());
        if (reference.isBlank()) return;

        String customerEmail = trim(order.getCustomerEmail());
        if (!customerEmail.isBlank()) {
            enqueue(customerEmail, "UPI reference received for " + number,
                    "Hello " + order.getCustomerName() + ",\n\n"
                            + "We received your UPI reference " + reference + " for order " + number + ".\n"
                            + "The studio will verify the payment and confirm your order shortly.\n\n"
                            + orderSummary(order)
                            + "\nIf you did not make this payment, contact the studio immediately.\n\n"
                            + signature(), number);
        }
        String ownerEmail = ownerEmail();
        if (!ownerEmail.isBlank()) {
            enqueue(ownerEmail, "Verify UPI payment for " + number,
                    "A customer submitted a UPI reference.\n\n"
                            + "Order: " + number + "\n"
                            + "Customer: " + order.getCustomerName() + " (" + order.getCustomerPhone() + ")\n"
                            + "Reference/UTR: " + reference + "\n"
                            + "Amount: " + money(order.getTotalAmount()) + "\n\n"
                            + "Open Online Orders in the admin to verify and mark the payment PAID.\n"
                            + adminUrl(), number);
        }
    }

    @Transactional
    public void onPaymentReceived(ShopOrder order) {
        if (!notificationsEnabled()) return;
        String number = order.getOrderNumber();
        String customerEmail = trim(order.getCustomerEmail());
        if (!customerEmail.isBlank()) {
            enqueue(customerEmail, "Payment received for " + number,
                    "Hello " + order.getCustomerName() + ",\n\n"
                            + "We have received " + money(order.getTotalAmount()) + " for order " + number + ".\n"
                            + "Thank you! Your order is now marked as paid.\n\n"
                            + orderSummary(order)
                            + "\n" + signature(), number);
        }
        String ownerEmail = ownerEmail();
        if (!ownerEmail.isBlank()) {
            enqueue(ownerEmail, "Payment received for " + number,
                    "Payment received for order " + number + ".\n\n"
                            + "Customer: " + order.getCustomerName() + " (" + order.getCustomerPhone() + ")\n"
                            + "Amount: " + money(order.getTotalAmount()) + "\n"
                            + "Mode: " + order.getPaymentMode() + "\n"
                            + "Reference: " + safe(order.getPaymentReference()) + "\n"
                            + adminUrl(), number);
        }
    }

    @Transactional
    public void onOrderStatusChanged(ShopOrder order, ShopOrderStatus previous) {
        if (!notificationsEnabled() || previous == order.getOrderStatus()) return;
        String customerEmail = trim(order.getCustomerEmail());
        if (customerEmail.isBlank()) return;

        String number = order.getOrderNumber();
        String status = statusLabel(order.getOrderStatus());
        String extra = switch (order.getOrderStatus()) {
            case CONFIRMED -> "Your order has been confirmed and will be prepared next.";
            case PACKED -> "Your order is packed and ready for the next step.";
            case SHIPPED -> "Your order is on its way. The studio will share tracking details if applicable.";
            case DELIVERED -> "Your order has been delivered. We hope you love it!";
            case CANCELLED -> "Your order has been cancelled. If you paid online, the studio will contact you about the refund.";
            default -> "Your order has been updated.";
        };
        enqueue(customerEmail, "Order " + number + " is now " + status,
                "Hello " + order.getCustomerName() + ",\n\n"
                        + extra + "\n\n"
                        + "Current status: " + status + "\n"
                        + orderSummary(order)
                        + "\n" + signature(), number);
    }

    @Transactional
    public void onPaymentStatusChanged(ShopOrder order, ShopPaymentStatus previous) {
        if (order.getPaymentStatus() == ShopPaymentStatus.PAID && previous != ShopPaymentStatus.PAID) {
            onPaymentReceived(order);
        }
    }

    /** Sends an immediate test email so the owner can validate SMTP settings. */
    public String sendTestEmail(String requestedTo) {
        String to = trim(requestedTo);
        if (to.isBlank()) to = ownerEmail();
        if (to.isBlank()) {
            to = settingsService.getEmailConfig().map(BoutiqueSettingsService.EmailConfig::fromAddress).orElse("");
        }
        if (to.isBlank()) {
            throw new IllegalArgumentException("Enter an email address or save a studio alert inbox first.");
        }
        if (!isValidEmail(to)) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        if (!emailService.isConfigured()) {
            throw new IllegalStateException("Save a valid SMTP host, from address and enable email notifications first.");
        }
        emailService.send(to, "Airaa email test",
                "This is a test email from your Airaa boutique site.\n\n"
                        + "If you received this, order notifications are working.\n\n"
                        + signature());
        return to;
    }

    private void enqueue(String to, String subject, String body, String orderNumber) {
        if (!isValidEmail(to)) return;
        NotificationMessage message = new NotificationMessage();
        message.setChannel(NotificationChannel.EMAIL);
        message.setRecipient(to.trim());
        message.setSubject(truncate(subject, 255));
        message.setBody(truncate(body, 4000));
        message.setStatus(NotificationStatus.PENDING);
        message.setRelatedOrder(truncate(orderNumber, 50));
        message.setCreatedAt(LocalDateTime.now());
        notificationRepository.save(message);
    }

    private boolean notificationsEnabled() {
        return settingsService.isEmailNotificationsEnabled();
    }

    private String ownerEmail() {
        return settingsService.getOwnerEmail();
    }

    private String shopName() {
        return safe(settingsService.getSettings().shopName());
    }

    private String signature() {
        return "— " + shopName() + "\n" + safe(settingsService.getSettings().shopPhone());
    }

    private String adminUrl() {
        return publicUrl == null || publicUrl.isBlank() ? "" : "\nAdmin: " + trimEnd(publicUrl) + "/admin.html";
    }

    private String customerOrderPlacedBody(ShopOrder order) {
        return "Hello " + order.getCustomerName() + ",\n\n"
                + "Thank you for your order " + order.getOrderNumber() + "!\n\n"
                + orderSummary(order)
                + "\nWe will email you again when the payment or order status changes.\n"
                + (publicUrl == null || publicUrl.isBlank() ? "" : "\nView your orders: " + trimEnd(publicUrl) + "/customer.html\n")
                + "\n" + signature();
    }

    private String ownerNewOrderBody(ShopOrder order) {
        return "A new online order has been placed.\n\n"
                + "Order: " + order.getOrderNumber() + "\n"
                + "Customer: " + order.getCustomerName() + " (" + order.getCustomerPhone() + ")\n"
                + "Email: " + safe(order.getCustomerEmail()) + "\n"
                + "Payment: " + order.getPaymentMode() + " / " + order.getPaymentStatus() + "\n"
                + "Delivery: " + order.getDeliveryType()
                + (order.getShippingAddress() == null || order.getShippingAddress().isBlank()
                ? "" : "\nAddress: " + order.getShippingAddress())
                + "\n\n" + orderSummary(order)
                + adminUrl();
    }

    private String orderSummary(ShopOrder order) {
        StringBuilder text = new StringBuilder();
        text.append("Items:\n");
        for (ShopOrderItem item : order.getItems()) {
            text.append("  - ").append(item.getQuantity() == null ? 1 : item.getQuantity())
                    .append(" x ").append(safe(item.getProductName()));
            if (item.getSelectedSize() != null && !item.getSelectedSize().isBlank()) {
                text.append(" (").append(item.getSelectedSize()).append(")");
            }
            text.append(" — ").append(money(item.getLineTotal())).append("\n");
        }
        text.append("\nSubtotal: ").append(money(order.getSubtotalAmount())).append("\n");
        if (order.getGstAmount() != null && order.getGstAmount() > 0) {
            text.append("GST: ").append(money(order.getGstAmount())).append("\n");
        }
        text.append("Total: ").append(money(order.getTotalAmount())).append("\n");
        text.append("Payment: ").append(order.getPaymentMode()).append(" / ")
                .append(paymentLabel(order.getPaymentStatus())).append("\n");
        text.append("Delivery: ").append("DELIVERY".equals(order.getDeliveryType()) ? "Home delivery" : "Store pickup");
        if (order.getShippingAddress() != null && !order.getShippingAddress().isBlank()) {
            text.append(" — ").append(order.getShippingAddress());
        }
        text.append("\n");
        return text.toString();
    }

    private static String paymentLabel(ShopPaymentStatus status) {
        return switch (status) {
            case PAID -> "Paid";
            case AWAITING_VERIFICATION -> "Awaiting verification";
            default -> "Pending";
        };
    }

    private static String statusLabel(ShopOrderStatus status) {
        return switch (status) {
            case PLACED -> "placed";
            case CONFIRMED -> "confirmed";
            case PACKED -> "packed";
            case SHIPPED -> "shipped";
            case DELIVERED -> "delivered";
            case CANCELLED -> "cancelled";
        };
    }

    private static String money(Double value) {
        double amount = value == null ? 0.0 : value;
        return "Rs. " + String.format(Locale.ENGLISH, "%,.2f", amount);
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String trimEnd(String value) {
        String trimmed = value.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static boolean isValidEmail(String value) {
        return value != null && value.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");
    }
}
