package com.roomtherapy.backend.domain.goods.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 기존 goods.image_url 컬럼의 쉼표 구분 다중 이미지 URL을
 * 제1정규형 goods_images 자식 테이블로 무중단 자동 이관하는 러너 (멱등성 보장)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GoodsImageMigrationRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<Map<String, Object>> rows;
        try {
            rows = jdbcTemplate.queryForList(
                    "SELECT id, image_url FROM goods WHERE image_url IS NOT NULL AND image_url <> ''");
        } catch (Exception e) {
            // 신규 스키마에 image_url 컬럼이 없는 경우 정상 스킵
            log.debug("goods.image_url 레거시 컬럼 조회 스킵: {}", e.getMessage());
            return;
        }

        int migratedGoodsCount = 0;
        for (Map<String, Object> row : rows) {
            Long goodsId = ((Number) row.get("id")).longValue();
            String rawImageUrl = String.valueOf(row.get("image_url"));

            Integer existingCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM goods_images WHERE goods_id = ?", Integer.class, goodsId);
            if (existingCount != null && existingCount > 0) {
                continue;
            }

            List<String> urls = Arrays.stream(rawImageUrl.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();

            for (int i = 0; i < urls.size(); i++) {
                jdbcTemplate.update(
                        "INSERT INTO goods_images (goods_id, image_url, display_order, created_at, updated_at) " +
                        "VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                        goodsId, urls.get(i), i);
            }
            if (!urls.isEmpty()) {
                migratedGoodsCount++;
            }
        }

        if (migratedGoodsCount > 0) {
            log.info("[굿즈 이미지 1:N 마이그레이션 완료] {}개 굿즈의 이미지를 goods_images 테이블로 이관했습니다.", migratedGoodsCount);
        }
    }
}
