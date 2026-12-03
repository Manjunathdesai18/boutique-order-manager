package com.boutique.manager.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Stores design reference photos (neck patterns, fabric swatches, embroidery)
 * on disk outside the public static folder. Files are only ever served through
 * an authenticated order-photo endpoint.
 */
@Service
public class PhotoStorageService {

    private static final Map<String, String> CONTENT_TYPE_EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/gif", "gif"
    );

    private final Path uploadRoot;

    public PhotoStorageService(@Value("${app.upload.dir:./uploads}") String uploadDirectory) {
        this.uploadRoot = Paths.get(uploadDirectory).toAbsolutePath().normalize();
    }

    public StoredPhoto store(Long orderId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a photo to upload.");
        }

        String contentType = file.getContentType() == null
                ? ""
                : file.getContentType().toLowerCase(Locale.ROOT);
        if (!contentType.startsWith("image/")) {
            throw new IllegalArgumentException("Only image files (JPG, PNG, WEBP, GIF) can be attached.");
        }

        String extension = CONTENT_TYPE_EXTENSIONS.getOrDefault(contentType, "img");
        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "design-reference." + extension : file.getOriginalFilename());

        String relativePath = "orders/" + orderId + "/" + UUID.randomUUID() + "." + extension;
        Path target = uploadRoot.resolve(relativePath).normalize();

        if (!target.startsWith(uploadRoot)) {
            throw new IllegalArgumentException("Invalid photo path.");
        }

        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save the photo. Please try again.", ex);
        }

        return new StoredPhoto(relativePath, originalName, contentType);
    }

    public Resource load(String relativePath) {
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target)) {
            throw new IllegalArgumentException("Photo file is no longer available.");
        }
        return new FileSystemResource(target);
    }

    public void delete(String relativePath) {
        if (relativePath == null) {
            return;
        }
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot)) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // A missing reference image must never block deleting an order.
        }
    }

    public record StoredPhoto(String relativePath, String originalFileName, String contentType) {}
}
