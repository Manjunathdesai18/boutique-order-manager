package com.boutique.manager.model;

import jakarta.persistence.*;

@Entity
@Table(name = "hero_banners")
public class HeroBanner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "title_caption", length = 300)
    private String titleCaption;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 20)
    private HeroMediaType mediaType = HeroMediaType.IMAGE;

    @Column(name = "media_url", nullable = false, length = 500)
    private String mediaUrl;

    @Column(name = "link_category_slug", length = 120)
    private String linkCategorySlug;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    public HeroBanner() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitleCaption() { return titleCaption; }
    public void setTitleCaption(String titleCaption) { this.titleCaption = titleCaption; }

    public HeroMediaType getMediaType() { return mediaType; }
    public void setMediaType(HeroMediaType mediaType) { this.mediaType = mediaType; }

    public String getMediaUrl() { return mediaUrl; }
    public void setMediaUrl(String mediaUrl) { this.mediaUrl = mediaUrl; }

    public String getLinkCategorySlug() { return linkCategorySlug; }
    public void setLinkCategorySlug(String linkCategorySlug) { this.linkCategorySlug = linkCategorySlug; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }
}
