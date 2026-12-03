package com.boutique.manager.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "boutique_settings")
public class BoutiqueSettings {

    @Id
    private Long id = 1L;

    @Column(nullable = false, length = 200)
    private String shopName = "Boutique & Tailoring Studio";

    @Column(length = 255)
    private String shopTagline = "Custom Women's Stitching & Designer Wear";

    @Column(length = 30)
    private String shopPhone = "";

    @Column(length = 300)
    private String shopAddress = "";

    @Column(nullable = false, length = 10)
    private String whatsappCountryCode = "91";

    @Column(nullable = false)
    private Double gstPercent = 0.0;

    @Column(length = 30)
    private String gstin = "";

    @Column(length = 120)
    private String upiId = "";

    @Column(length = 150)
    private String upiPayeeName = "Boutique Studio";

    /** Razorpay Key ID is public (used by checkout.js); the secret must never be exposed. */
    @Column(length = 100)
    private String razorpayKeyId = "";

    @Column(length = 255)
    private String razorpayKeySecret = "";

    // ---- Customer OTP verification ----
    @Column(name = "otp_enabled", nullable = false)
    private boolean otpEnabled = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "sms_provider", nullable = false, length = 30)
    private SmsProvider smsProvider = SmsProvider.NONE;

    @Column(name = "sms_api_key", length = 255)
    private String smsApiKey = "";

    @Column(name = "sms_api_secret", length = 255)
    private String smsApiSecret = "";

    @Column(name = "sms_sender_id", length = 30)
    private String smsSenderId = "";

    @Column(name = "sms_template_id", length = 60)
    private String smsTemplateId = "";

    // ---- Transactional email ----
    @Column(name = "email_notifications_enabled", nullable = false)
    private boolean emailNotificationsEnabled = false;

    @Column(name = "smtp_host", length = 150)
    private String smtpHost = "";

    @Column(name = "smtp_port", nullable = false)
    private Integer smtpPort = 587;

    @Column(name = "smtp_username", length = 150)
    private String smtpUsername = "";

    @Column(name = "smtp_password", length = 255)
    private String smtpPassword = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "smtp_security", nullable = false, length = 20)
    private SmtpSecurity smtpSecurity = SmtpSecurity.STARTTLS;

    @Column(name = "email_from_address", length = 150)
    private String emailFromAddress = "";

    @Column(name = "email_from_name", length = 150)
    private String emailFromName = "";

    @Column(name = "owner_email", length = 150)
    private String ownerEmail = "";

    private LocalDateTime updatedAt;

    public BoutiqueSettings() {}

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
        if (this.gstPercent == null) this.gstPercent = 0.0;
        if (this.whatsappCountryCode == null || this.whatsappCountryCode.isBlank()) {
            this.whatsappCountryCode = "91";
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getShopName() { return shopName; }
    public void setShopName(String shopName) { this.shopName = shopName; }

    public String getShopTagline() { return shopTagline; }
    public void setShopTagline(String shopTagline) { this.shopTagline = shopTagline; }

    public String getShopPhone() { return shopPhone; }
    public void setShopPhone(String shopPhone) { this.shopPhone = shopPhone; }

    public String getShopAddress() { return shopAddress; }
    public void setShopAddress(String shopAddress) { this.shopAddress = shopAddress; }

    public String getWhatsappCountryCode() { return whatsappCountryCode; }
    public void setWhatsappCountryCode(String whatsappCountryCode) { this.whatsappCountryCode = whatsappCountryCode; }

    public Double getGstPercent() { return gstPercent; }
    public void setGstPercent(Double gstPercent) { this.gstPercent = gstPercent; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getUpiId() { return upiId; }
    public void setUpiId(String upiId) { this.upiId = upiId; }

    public String getUpiPayeeName() { return upiPayeeName; }
    public void setUpiPayeeName(String upiPayeeName) { this.upiPayeeName = upiPayeeName; }

    public String getRazorpayKeyId() { return razorpayKeyId; }
    public void setRazorpayKeyId(String razorpayKeyId) { this.razorpayKeyId = razorpayKeyId; }

    public String getRazorpayKeySecret() { return razorpayKeySecret; }
    public void setRazorpayKeySecret(String razorpayKeySecret) { this.razorpayKeySecret = razorpayKeySecret; }

    public boolean isOtpEnabled() { return otpEnabled; }
    public void setOtpEnabled(boolean otpEnabled) { this.otpEnabled = otpEnabled; }

    public SmsProvider getSmsProvider() { return smsProvider; }
    public void setSmsProvider(SmsProvider smsProvider) { this.smsProvider = smsProvider; }

    public String getSmsApiKey() { return smsApiKey; }
    public void setSmsApiKey(String smsApiKey) { this.smsApiKey = smsApiKey; }

    public String getSmsApiSecret() { return smsApiSecret; }
    public void setSmsApiSecret(String smsApiSecret) { this.smsApiSecret = smsApiSecret; }

    public String getSmsSenderId() { return smsSenderId; }
    public void setSmsSenderId(String smsSenderId) { this.smsSenderId = smsSenderId; }

    public String getSmsTemplateId() { return smsTemplateId; }
    public void setSmsTemplateId(String smsTemplateId) { this.smsTemplateId = smsTemplateId; }

    public boolean isEmailNotificationsEnabled() { return emailNotificationsEnabled; }
    public void setEmailNotificationsEnabled(boolean emailNotificationsEnabled) { this.emailNotificationsEnabled = emailNotificationsEnabled; }

    public String getSmtpHost() { return smtpHost; }
    public void setSmtpHost(String smtpHost) { this.smtpHost = smtpHost; }

    public Integer getSmtpPort() { return smtpPort; }
    public void setSmtpPort(Integer smtpPort) { this.smtpPort = smtpPort; }

    public String getSmtpUsername() { return smtpUsername; }
    public void setSmtpUsername(String smtpUsername) { this.smtpUsername = smtpUsername; }

    public String getSmtpPassword() { return smtpPassword; }
    public void setSmtpPassword(String smtpPassword) { this.smtpPassword = smtpPassword; }

    public SmtpSecurity getSmtpSecurity() { return smtpSecurity; }
    public void setSmtpSecurity(SmtpSecurity smtpSecurity) { this.smtpSecurity = smtpSecurity; }

    public String getEmailFromAddress() { return emailFromAddress; }
    public void setEmailFromAddress(String emailFromAddress) { this.emailFromAddress = emailFromAddress; }

    public String getEmailFromName() { return emailFromName; }
    public void setEmailFromName(String emailFromName) { this.emailFromName = emailFromName; }

    public String getOwnerEmail() { return ownerEmail; }
    public void setOwnerEmail(String ownerEmail) { this.ownerEmail = ownerEmail; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
