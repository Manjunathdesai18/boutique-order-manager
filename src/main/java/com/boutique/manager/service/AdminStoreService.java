package com.boutique.manager.service;

import com.boutique.manager.dto.*;
import com.boutique.manager.exception.ResourceNotFoundException;
import com.boutique.manager.model.*;
import com.boutique.manager.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class AdminStoreService {

    private final StoreCategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final HeroBannerRepository heroBannerRepository;
    private final MediaStorageService mediaStorageService;
    private final StorefrontService storefrontService;

    public AdminStoreService(StoreCategoryRepository categoryRepository,
                             ProductRepository productRepository,
                             ProductImageRepository productImageRepository,
                             HeroBannerRepository heroBannerRepository,
                             MediaStorageService mediaStorageService,
                             StorefrontService storefrontService) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.heroBannerRepository = heroBannerRepository;
        this.mediaStorageService = mediaStorageService;
        this.storefrontService = storefrontService;
    }

    // ------------------------------------------------------------------
    // Products
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<ProductDto> listProducts() {
        return productRepository.findAll(PageRequest.of(0, 1000)).getContent().stream()
                .map(storefrontService::toDtoWithImages).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProductDto getProduct(Long id) {
        return storefrontService.toDtoWithImages(findProduct(id));
    }

    @Transactional
    public ProductDto createProduct(ProductRequest request) {
        Product product = new Product();
        applyProductFields(product, request, true);
        return storefrontService.toDtoWithImages(productRepository.save(product));
    }

    @Transactional
    public ProductDto updateProduct(Long id, ProductRequest request) {
        Product product = findProduct(id);
        applyProductFields(product, request, false);
        return storefrontService.toDtoWithImages(productRepository.save(product));
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = findProduct(id);
        // remove stored files
        for (ProductImage image : product.getImages()) {
            mediaStorageService.deleteByUrl(image.getImageUrl());
        }
        productRepository.delete(product);
    }

    private void applyProductFields(Product product, ProductRequest request, boolean creating) {
        String name = request.name().trim();
        product.setName(name);

        String slug = request.slug() != null && !request.slug().isBlank()
                ? StorefrontService.slugify(request.slug())
                : StorefrontService.slugify(name);
        String base = slug.isBlank() ? "product" : slug;
        if (creating) {
            String candidate = base;
            int n = 2;
            while (productRepository.existsBySlug(candidate)) candidate = base + "-" + n++;
            product.setSlug(candidate);
        } else if (request.slug() != null && !request.slug().isBlank()) {
            product.setSlug(base);
        }

        if (creating) {
            String sku = request.sku() != null && !request.sku().isBlank()
                    ? request.sku().trim().toUpperCase(Locale.ROOT)
                    : generateSku(name);
            while (productRepository.existsBySkuIgnoreCase(sku)) sku = sku + "-" + (int) (Math.random() * 1000);
            product.setSku(sku);
        } else if (request.sku() != null && !request.sku().isBlank()) {
            product.setSku(request.sku().trim().toUpperCase(Locale.ROOT));
        }

        if (request.categoryId() != null) {
            product.setCategory(categoryRepository.findById(request.categoryId())
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + request.categoryId())));
        } else if (request.categoryId() == null && !creating) {
            // explicit null clears category
            product.setCategory(null);
        }
        product.setDescription(request.description());
        product.setFabricDetails(request.fabricDetails());
        product.setTags(request.tags());
        product.setMrp(request.mrp() != null ? Math.max(0.0, request.mrp()) : 0.0);
        product.setSellingPrice(request.sellingPrice() != null ? Math.max(0.0, request.sellingPrice()) : 0.0);
        product.setStockQuantity(request.stockQuantity() != null ? Math.max(0, request.stockQuantity()) : 0);
        product.setAvailableSizes(request.availableSizes());
        product.setFeatured(request.featured() != null ? request.featured() : product.isFeatured());
        product.setActive(request.active() != null ? request.active() : (creating || product.isActive()));
    }

    private String generateSku(String name) {
        String base = name.replaceAll("[^a-zA-Z0-9]+", "-").toUpperCase(Locale.ROOT);
        if (base.length() > 12) base = base.substring(0, 12);
        String sku = "AIR-" + base;
        int n = 1;
        String candidate = sku;
        while (productRepository.existsBySkuIgnoreCase(candidate)) candidate = sku + "-" + n++;
        return candidate;
    }

    // ------------------------------------------------------------------
    // Product images (multi-image upload, primary, delete)
    // ------------------------------------------------------------------

    @Transactional
    public ProductDto uploadProductImages(Long productId, List<MultipartFile> files) {
        Product product = findProduct(productId);
        int sort = product.getImages().size();
        boolean noPrimary = product.getImages().stream().noneMatch(ProductImage::isPrimary);
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) continue;
            String url = mediaStorageService.storeImage(file, MediaStorageService.PRODUCTS);
            ProductImage image = new ProductImage(product, url, noPrimary && sort == product.getImages().size(), sort++);
            product.getImages().add(image);
            noPrimary = false;
        }
        return storefrontService.toDtoWithImages(productRepository.save(product));
    }

    @Transactional
    public ProductDto setPrimaryImage(Long productId, Long imageId) {
        Product product = findProduct(productId);
        ProductImage target = product.getImages().stream()
                .filter(i -> i.getId().equals(imageId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Image not found with ID: " + imageId));
        for (ProductImage image : product.getImages()) {
            image.setPrimary(image.getId().equals(target.getId()));
        }
        return storefrontService.toDtoWithImages(productRepository.save(product));
    }

    @Transactional
    public ProductDto deleteProductImage(Long productId, Long imageId) {
        Product product = findProduct(productId);
        ProductImage target = product.getImages().stream()
                .filter(i -> i.getId().equals(imageId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Image not found with ID: " + imageId));
        boolean wasPrimary = target.isPrimary();
        product.getImages().removeIf(i -> i.getId().equals(imageId));
        mediaStorageService.deleteByUrl(target.getImageUrl());
        if (wasPrimary && !product.getImages().isEmpty()) {
            product.getImages().get(0).setPrimary(true);
        }
        return storefrontService.toDtoWithImages(productRepository.save(product));
    }

    // ------------------------------------------------------------------
    // Categories
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<StoreCategoryDto> listCategories() {
        return categoryRepository.findAllByOrderByDisplayOrderAsc().stream()
                .map(storefrontService::toCategoryDto).collect(Collectors.toList());
    }

    @Transactional
    public StoreCategoryDto createCategory(CategoryRequest request) {
        StoreCategory category = new StoreCategory();
        applyCategoryFields(category, request, true);
        return storefrontService.toCategoryDto(categoryRepository.save(category));
    }

    @Transactional
    public StoreCategoryDto updateCategory(Long id, CategoryRequest request) {
        StoreCategory category = findCategory(id);
        applyCategoryFields(category, request, false);
        return storefrontService.toCategoryDto(categoryRepository.save(category));
    }

    @Transactional
    public void deleteCategory(Long id) {
        StoreCategory category = findCategory(id);
        // unlink products
        productRepository.findAll().forEach(p -> {
            if (p.getCategory() != null && p.getCategory().getId().equals(id)) {
                p.setCategory(null);
                productRepository.save(p);
            }
        });
        mediaStorageService.deleteByUrl(category.getImageUrl());
        categoryRepository.delete(category);
    }

    @Transactional
    public StoreCategoryDto uploadCategoryImage(Long id, MultipartFile file) {
        StoreCategory category = findCategory(id);
        String url = mediaStorageService.storeImage(file, MediaStorageService.CATEGORIES);
        mediaStorageService.deleteByUrl(category.getImageUrl());
        category.setImageUrl(url);
        return storefrontService.toCategoryDto(categoryRepository.save(category));
    }

    private void applyCategoryFields(StoreCategory category, CategoryRequest request, boolean creating) {
        String name = request.name().trim();
        category.setName(name);
        String slug = request.slug() != null && !request.slug().isBlank()
                ? StorefrontService.slugify(request.slug()) : StorefrontService.slugify(name);
        String base = slug.isBlank() ? "category" : slug;
        if (creating) {
            String candidate = base;
            int n = 2;
            while (categoryRepository.existsBySlug(candidate)) candidate = base + "-" + n++;
            category.setSlug(candidate);
        } else if (request.slug() != null && !request.slug().isBlank()) {
            category.setSlug(base);
        }
        if (request.imageUrl() != null) category.setImageUrl(request.imageUrl());
        if (request.displayOrder() != null) category.setDisplayOrder(request.displayOrder());
        category.setActive(request.active() != null ? request.active() : (creating || category.isActive()));
    }

    // ------------------------------------------------------------------
    // Hero banners
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<HeroBannerDto> listBanners() {
        return heroBannerRepository.findAllByOrderByDisplayOrderAsc().stream()
                .map(storefrontService::toBannerDto).collect(Collectors.toList());
    }

    @Transactional
    public HeroBannerDto createBanner(BannerRequest request) {
        HeroBanner banner = new HeroBanner();
        applyBannerFields(banner, request);
        if (banner.getMediaUrl() == null || banner.getMediaUrl().isBlank()) {
            banner.setMediaUrl("/assets/hero-airaa.svg");
        }
        return storefrontService.toBannerDto(heroBannerRepository.save(banner));
    }

    @Transactional
    public HeroBannerDto updateBanner(Long id, BannerRequest request) {
        HeroBanner banner = findBanner(id);
        applyBannerFields(banner, request);
        return storefrontService.toBannerDto(heroBannerRepository.save(banner));
    }

    @Transactional
    public HeroBannerDto toggleBanner(Long id) {
        HeroBanner banner = findBanner(id);
        banner.setActive(!banner.isActive());
        return storefrontService.toBannerDto(heroBannerRepository.save(banner));
    }

    @Transactional
    public HeroBannerDto uploadBannerMedia(Long id, MultipartFile file) {
        HeroBanner banner = findBanner(id);
        String url = mediaStorageService.storeBannerMedia(file, MediaStorageService.BANNERS);
        mediaStorageService.deleteByUrl(banner.getMediaUrl());
        banner.setMediaUrl(url);
        // Infer media type from the stored extension.
        banner.setMediaType(isVideoUrl(url) ? HeroMediaType.VIDEO : HeroMediaType.IMAGE);
        return storefrontService.toBannerDto(heroBannerRepository.save(banner));
    }

    @Transactional
    public void deleteBanner(Long id) {
        HeroBanner banner = findBanner(id);
        mediaStorageService.deleteByUrl(banner.getMediaUrl());
        heroBannerRepository.delete(banner);
    }

    private void applyBannerFields(HeroBanner banner, BannerRequest request) {
        banner.setTitleCaption(request.titleCaption());
        if (request.mediaType() != null && !request.mediaType().isBlank()) {
            banner.setMediaType(HeroMediaType.valueOf(request.mediaType().trim().toUpperCase(Locale.ROOT)));
        }
        if (request.mediaUrl() != null && !request.mediaUrl().isBlank()) banner.setMediaUrl(request.mediaUrl());
        banner.setLinkCategorySlug(request.linkCategorySlug());
        if (request.active() != null) banner.setActive(request.active());
        if (request.displayOrder() != null) banner.setDisplayOrder(request.displayOrder());
    }

    private boolean isVideoUrl(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp4") || lower.endsWith(".webm");
    }

    // ------------------------------------------------------------------
    // finders
    // ------------------------------------------------------------------

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + id));
    }

    private StoreCategory findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with ID: " + id));
    }

    private HeroBanner findBanner(Long id) {
        return heroBannerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Banner not found with ID: " + id));
    }
}
