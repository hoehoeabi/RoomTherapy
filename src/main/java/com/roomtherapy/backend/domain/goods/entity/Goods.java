package com.roomtherapy.backend.domain.goods.entity;

import com.roomtherapy.backend.domain.user.entity.User;
import com.roomtherapy.backend.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "goods")
public class Goods extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private int price; // 리워드 상품인 경우 0원

    @Column(nullable = false)
    private int stockQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GoodsStatus status;

    // 등록한 판매자 (추후 판매자/관리자 권한 분리용)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_id")
    private User seller;

    @jakarta.persistence.OneToMany(mappedBy = "goods", cascade = jakarta.persistence.CascadeType.ALL, orphanRemoval = true)
    private java.util.List<GoodsAuthCode> authCodes = new java.util.ArrayList<>();

    @jakarta.persistence.OneToMany(mappedBy = "goods", cascade = jakarta.persistence.CascadeType.ALL, orphanRemoval = true)
    @jakarta.persistence.OrderBy("displayOrder ASC, id ASC")
    private java.util.List<Goods3dObject> objects3d = new java.util.ArrayList<>();

    @jakarta.persistence.OneToMany(mappedBy = "goods", cascade = jakarta.persistence.CascadeType.ALL, orphanRemoval = true, fetch = jakarta.persistence.FetchType.EAGER)
    @jakarta.persistence.OrderBy("displayOrder ASC, id ASC")
    @org.hibernate.annotations.Fetch(org.hibernate.annotations.FetchMode.SUBSELECT)
    private java.util.List<GoodsImage> images = new java.util.ArrayList<>();

    @Builder
    public Goods(String name, String description, int price, String imageUrl,
                 int stockQuantity, GoodsStatus status, User seller) {
        this.name = name;
        this.description = description;
        this.price = Math.max(0, price);
        this.stockQuantity = Math.max(0, stockQuantity);
        this.status = status != null ? status : GoodsStatus.ACTIVE;
        this.seller = seller;
        replaceImages(imageUrl);
    }

    public void update(String name, String description, int price, String imageUrl, int stockQuantity, GoodsStatus status) {
        this.name = name;
        this.description = description;
        this.price = Math.max(0, price);
        replaceImages(imageUrl);
        this.stockQuantity = Math.max(0, stockQuantity);
        if (this.stockQuantity == 0) {
            this.status = GoodsStatus.SOLD_OUT;
        } else if (status != null) {
            this.status = status;
        } else if (this.status == GoodsStatus.SOLD_OUT && this.stockQuantity > 0) {
            this.status = GoodsStatus.ACTIVE;
        }
    }

    public void updateStock(int newStock) {
        this.stockQuantity = Math.max(0, newStock);
        if (this.stockQuantity == 0) {
            this.status = GoodsStatus.SOLD_OUT;
        } else if (this.status == GoodsStatus.SOLD_OUT && this.stockQuantity > 0) {
            this.status = GoodsStatus.ACTIVE;
        }
    }

    public void updateStatus(GoodsStatus status) {
        if (status != null) {
            this.status = status;
        }
    }

    public boolean isSoldOut() {
        return this.stockQuantity <= 0 || this.status == GoodsStatus.SOLD_OUT;
    }

    public void decreaseStock(int quantity) {
        int restStock = this.stockQuantity - quantity;
        if (restStock < 0) {
            throw new com.roomtherapy.backend.global.error.BusinessException(com.roomtherapy.backend.global.error.ErrorCode.GOODS_OUT_OF_STOCK);
        }
        this.stockQuantity = restStock;
        if (this.stockQuantity == 0) {
            this.status = GoodsStatus.SOLD_OUT;
        }
    }

    public boolean isOwnedBy(Long userId) {
        return this.seller != null && this.seller.getId().equals(userId);
    }

    public boolean isManageableBy(Long userId, boolean isAdmin) {
        if (isAdmin) {
            return true;
        }
        return userId != null && isOwnedBy(userId);
    }

    /**
     * 1:N 상품 이미지 컬렉션을 쉼표 구분 문자열로 재구성 (하위 호환용)
     */
    public String getImageUrl() {
        if (this.images == null || this.images.isEmpty()) {
            return "";
        }
        return this.images.stream()
                .map(GoodsImage::getImageUrl)
                .filter(url -> url != null && !url.isBlank())
                .collect(java.util.stream.Collectors.joining(","));
    }

    /**
     * 다중 이미지 URL 목록 반환 (goods_images 1:N 테이블 기반)
     */
    public java.util.List<String> getImageList() {
        if (this.images == null || this.images.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return this.images.stream()
                .map(GoodsImage::getImageUrl)
                .filter(url -> url != null && !url.isBlank())
                .toList();
    }

    /**
     * 쉼표 구분 이미지 URL 문자열을 파싱하여 1:N GoodsImage 엔티티 목록으로 동기화
     */
    public void replaceImages(String rawCommaSeparatedUrls) {
        this.images.clear();
        if (rawCommaSeparatedUrls == null || rawCommaSeparatedUrls.isBlank()) {
            return;
        }
        java.util.List<String> urls = java.util.Arrays.stream(rawCommaSeparatedUrls.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        for (int i = 0; i < urls.size(); i++) {
            this.images.add(GoodsImage.builder()
                    .goods(this)
                    .imageUrl(urls.get(i))
                    .displayOrder(i)
                    .build());
        }
    }
}
