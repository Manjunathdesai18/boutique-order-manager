package com.boutique.manager.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;

@Service
public class UpiQrService {

    public String generateUpiQrDataUri(String upiId, String payeeName, double amount, String orderNumber) {
        if (upiId == null || upiId.isBlank() || amount <= 0) {
            return null;
        }
        try {
            String pn = (payeeName == null || payeeName.isBlank()) ? "Boutique Studio" : payeeName.trim();
            String upiUri = String.format(Locale.ENGLISH,
                    "upi://pay?pa=%s&pn=%s&am=%.2f&cu=INR&tn=%s",
                    encode(upiId.trim()),
                    encode(pn),
                    amount,
                    encode("Order " + orderNumber));

            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(upiUri, BarcodeFormat.QR_CODE, 180, 180,
                    Map.of(EncodeHintType.MARGIN, 1));

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception ex) {
            return null;
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
