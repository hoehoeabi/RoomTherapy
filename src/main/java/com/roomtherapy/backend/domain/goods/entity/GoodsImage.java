package com.roomtherapy.backend.domain.goods.entity;

import com.roomtherapy.backend.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * 굿즈(Goods)의 다중 상품 이미지를 제1정규형(1NF)에 맞게 1:N으로 분리한 엔티티
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "goods_images")
public class GoodsImage extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "goods_id", nullable = false)
    private Goods goods;

    @Column(nullable = false, length = 1000)
    private String imageUrl;

    @Column(nullable = false)
    private int displayOrder;

    @Builder
    public GoodsImage(Goods goods, String imageUrl, int displayOrder) {
        this.goods = goods;
        this.imageUrl = imageUrl != null ? imageUrl.trim() : "";
        this.displayOrder = Math.max(0, displayOrder);
    }
}
