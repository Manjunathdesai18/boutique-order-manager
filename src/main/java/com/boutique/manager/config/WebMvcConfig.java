package com.boutique.manager.config;

import com.boutique.manager.service.MediaStorageService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves publicly uploaded storefront media from {@code app.upload.dir} under
 * {@code /uploads/**}. Order reference photos under {@code uploads/orders/}
 * are NOT public — they are served only via authenticated endpoints, and
 * SecurityConfig denies {@code /uploads/orders/**}.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final MediaStorageService mediaStorageService;

    public WebMvcConfig(MediaStorageService mediaStorageService) {
        this.mediaStorageService = mediaStorageService;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String root = mediaStorageService.uploadRoot().toUri().toString();
        if (!root.endsWith("/")) root = root + "/";

        // Public storefront media.
        registry.addResourceHandler("/uploads/products/**")
                .addResourceLocations(root + "products/");
        registry.addResourceHandler("/uploads/categories/**")
                .addResourceLocations(root + "categories/");
        registry.addResourceHandler("/uploads/banners/**")
                .addResourceLocations(root + "banners/");

        // Catch-all, still safe: order photos are blocked in SecurityConfig.
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(root);
    }
}
