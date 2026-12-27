package com.roomtherapy.backend.domain.goods;

import com.roomtherapy.backend.domain.goods.entity.Goods;
import com.roomtherapy.backend.domain.goods.entity.GoodsAuthCode;
import com.roomtherapy.backend.domain.goods.entity.GoodsStatus;
import com.roomtherapy.backend.domain.goods.repository.GoodsAuthCodeRepository;
import com.roomtherapy.backend.domain.goods.repository.GoodsRepository;
import com.roomtherapy.backend.domain.goods.service.GoodsImageMigrationRunner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class DbNormalizationConstraintsTest {

    @Autowired
    private GoodsRepository goodsRepository;

    @Autowired
    private GoodsAuthCodeRepository goodsAuthCodeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GoodsImageMigrationRunner goodsImageMigrationRunner;

    @Test
    @DisplayName("Goods 저장 및 수정 시 다중 이미지가 goods_images 1:N 테이블에 순서대로 정규화되어 저장된다")
    void goodsImages_1NF_persistsAndUpdatesCleanly() {
        Goods goods = goodsRepository.save(Goods.builder()
                .name("정규화 테스트 굿즈")
                .description("1NF 이미지 분리 테스트")
                .price(10000)
                .imageUrl("/img/a.png, /img/b.png, /img/c.png")
                .stockQuantity(5)
                .status(GoodsStatus.ACTIVE)
                .build());

        List<String> dbUrls = jdbcTemplate.queryForList(
                "SELECT image_url FROM goods_images WHERE goods_id = ? ORDER BY display_order ASC",
                String.class, goods.getId());

        assertThat(dbUrls).containsExactly("/img/a.png", "/img/b.png", "/img/c.png");
        assertThat(goods.getImageUrl()).isEqualTo("/img/a.png,/img/b.png,/img/c.png");

        // 이미지 수정 시 orphanRemoval로 기존 행이 깔끔히 교체되는지 검증
        goods.update("정규화 테스트 굿즈", "수정됨", 12000, "/img/new1.png, /img/new2.png", 5, GoodsStatus.ACTIVE);
        goodsRepository.saveAndFlush(goods);

        List<String> updatedDbUrls = jdbcTemplate.queryForList(
                "SELECT image_url FROM goods_images WHERE goods_id = ? ORDER BY display_order ASC",
                String.class, goods.getId());

        assertThat(updatedDbUrls).containsExactly("/img/new1.png", "/img/new2.png");
    }

    @Test
    @DisplayName("동일 굿즈에 중복된 인증코드를 저장하려고 하면 DB UNIQUE 제약조건에 의해 차단된다")
    void goodsAuthCode_duplicateInSameGoods_throwsDataIntegrityViolation() {
        Goods goods = goodsRepository.save(Goods.builder()
                .name("유니크 제약 테스트 굿즈")
                .description("중복 코드 DB 차단")
                .price(0)
                .imageUrl("/img/a.png")
                .stockQuantity(10)
                .status(GoodsStatus.ACTIVE)
                .build());

        goodsAuthCodeRepository.saveAndFlush(GoodsAuthCode.builder()
                .goods(goods)
                .code("RT-UNIQUE-001")
                .build());

        assertThatThrownBy(() -> goodsAuthCodeRepository.saveAndFlush(GoodsAuthCode.builder()
                .goods(goods)
                .code("RT-UNIQUE-001")
                .build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("GoodsImageMigrationRunner가 레거시 image_url 컬럼 데이터를 goods_images로 멱등하게 이관한다")
    void goodsImageMigrationRunner_migratesLegacyColumnIdempotently() {
        // 테스트 DB에 레거시 image_url 컬럼이 존재하는 환경 모사
        jdbcTemplate.execute("ALTER TABLE goods ADD COLUMN IF NOT EXISTS image_url VARCHAR(2000)");

        Goods goods = goodsRepository.save(Goods.builder()
                .name("레거시 이관 테스트 굿즈")
                .description("마이그레이션 테스트")
                .price(0)
                .imageUrl("")
                .stockQuantity(3)
                .status(GoodsStatus.ACTIVE)
                .build());

        jdbcTemplate.update("UPDATE goods SET image_url = ? WHERE id = ?",
                "/legacy/1.png, /legacy/2.png", goods.getId());

        goodsImageMigrationRunner.run(new DefaultApplicationArguments());

        List<String> migrated = jdbcTemplate.queryForList(
                "SELECT image_url FROM goods_images WHERE goods_id = ? ORDER BY display_order ASC",
                String.class, goods.getId());
        assertThat(migrated).containsExactly("/legacy/1.png", "/legacy/2.png");

        // 재실행 시 중복 삽입되지 않는지 멱등성 검증
        goodsImageMigrationRunner.run(new DefaultApplicationArguments());
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM goods_images WHERE goods_id = ?", Integer.class, goods.getId());
        assertThat(count).isEqualTo(2);
    }
}
