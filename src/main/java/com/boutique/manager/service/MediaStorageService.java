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
import java.util.Set;
import java.util.UUID;

/**
 * Reusable media storage for storefront assets (product photos, category
 * thumbnails, hero banners) on local disk, configurable via
 * {@code app.upload.dir}. Files are organised under:
 * <ul>
 *   <li>{@code uploads/products/}</li>
 *   <li>{@code uploads/categories/}</li>
 *   <li>{@code uploads/banners/}</li>
 * </ul>
 * and served publicly under {@code /uploads/**}. UUID-prefixed sanitised
 * filenames prevent overwrites and path traversal. Order reference photos
 * are NOT stored here; those live under {@code uploads/orders/} and are only
 * served through authenticated order-photo endpoints.
 */
@Service
public class MediaStorageService {

    public static final String PRODUCTS = "products";
    public static final String CATEGORIES = "categories";
    public static final String BANNERS = "banners";

    public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;   // 5MB images
    public static final long MAX_VIDEO_BYTES = 25L * 1024 * 1024;  // 25MB videos

    private static final Map<String, String> IMAGE_CONTENT_EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private static final Map<String, String> VIDEO_CONTENT_EXTENSIONS = Map.of(
            "video/mp4", "mp4",
            "video/webm", "webm"
    );

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "webm");

    private final Path uploadRoot;

    public MediaStorageService(@Value("${app.upload.dir:./uploads}") String uploadDirectory) {
        this.uploadRoot = Paths.get(uploadDirectory).toAbsolutePath().normalize();
    }

    public Path uploadRoot() {
        return uploadRoot;
    }

    /** Store an image; returns the public URL (e.g. /uploads/products/uuid.jpg). */
    public String storeImage(MultipartFile file, String subfolder) {
        return store(file, subfolder, false);
    }

    /** Store an image or hero-reel video (banners only); returns public URL. */
    public String storeBannerMedia(MultipartFile file, String subfolder) {
        return store(file, subfolder, true);
    }

    public void deleteByUrl(String url) {
        if (url == null || url.isBlank() || !url.startsWith("/uploads/")) return;
        String relative = url.substring("/uploads/".length());
        delete(relative);
    }

    public void delete(String relativePath) {
        if (relativePath == null) return;
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot)) return;
        try {
            Files.deleteIfExists(target);
        } catch (IOException ignored) {
            // Missing media must never block CMS updates.
        }
    }

    public Resource load(String relativePath) {
        Path target = uploadRoot.resolve(relativePath).normalize();
        if (!target.startsWith(uploadRoot) || !Files.exists(target)) {
            throw new IllegalArgumentException("Media file is no longer available.");
        }
        return new FileSystemResource(target);
    }

    private String store(MultipartFile file, String subfolder, boolean allowVideo) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload.");
        }

        String folder = sanitizeSubfolder(subfolder);
        String contentType = file.getContentType() == null
                ? ""
                : file.getContentType().toLowerCase(Locale.ROOT);

        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename());
        // Prevent traversal: strip any directory components.
        originalName = originalName.replaceAll("^.*[\\\\/]", "");
        String extension = extensionOf(originalName);

        boolean isImage = IMAGE_CONTENT_EXTENSIONS.containsKey(contentType) || IMAGE_EXTENSIONS.contains(extension);
        boolean isVideo = allowVideo && (VIDEO_CONTENT_EXTENSIONS.containsKey(contentType) || VIDEO_EXTENSIONS.contains(extension));

        // Reject unknown/disallowed types explicitly (don't trust only the header).
        if (!isImage && !isVideo) {
            throw new IllegalArgumentException(allowVideo
                    ? "Unsupported file type. Allowed images: JPG, PNG, WEBP; videos: MP4, WEBM."
                    : "Unsupported file type. Allowed images: JPG, JPEG, PNG, WEBP.");
        }
        // Cross-check extension against content type when both are known.
        if (!extension.isBlank()) {
            if (isVideo && !VIDEO_EXTENSIONS.contains(extension)) {
                throw new IllegalArgumentException("Video extension must be .mp4 or .webm.");
            }
            if (isImage && !IMAGE_EXTENSIONS.contains(extension)
                    && !IMAGE_CONTENT_EXTENSIONS.containsValue(extension)) {
                throw new IllegalArgumentException("Image extension must be .jpg, .jpeg, .png or .webp.");
            }
        }

        long maxBytes = isVideo ? MAX_VIDEO_BYTES : MAX_IMAGE_BYTES;
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("File too large. Maximum "
                    + (isVideo ? "25MB for videos." : "5MB for images."));
        }

        String normalizedExt = normalizeExtension(extension, contentType, isVideo);
        String safeName = sanitizeBaseName(originalName);
        String storedName = UUID.randomUUID() + "-" + safeName + "." + normalizedExt;

        Path dir = uploadRoot.resolve(folder);
        Path target = dir.resolve(storedName).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new IllegalArgumentException("Invalid upload path.");
        }

        try {
            Files.createDirectories(dir);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save the file. Please try again.", ex);
        }

        return "/uploads/" + folder + "/" + storedName;
    }

    private String sanitizeSubfolder(String subfolder) {
        String clean = subfolder == null ? "" : subfolder.replaceAll("[^a-zA-Z0-9_-]", "");
        if (clean.isBlank() || clean.equals("orders")) {
            throw new IllegalArgumentException("Invalid media folder.");
        }
        return clean;
    }

    private String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private String sanitizeBaseName(String name) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String clean = base.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9._-]+", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("(^[-.]+)|([-.]+$)", "");
        if (clean.isBlank()) clean = "file";
        return clean.length() > 60 ? clean.substring(0, 60) : clean;
    }

    private String normalizeExtension(String extension, String contentType, boolean isVideo) {
        if (!extension.isBlank()) {
            return extension.equals("jpeg") ? "jpg" : extension;
        }
        if (isVideo) return VIDEO_CONTENT_EXTENSIONS.getOrDefault(contentType, "mp4");
        return IMAGE_CONTENT_EXTENSIONS.getOrDefault(contentType, "jpg");
    }
}
