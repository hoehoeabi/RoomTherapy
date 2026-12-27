package com.roomtherapy.backend.domain.concurrency;

import com.roomtherapy.backend.domain.goods.entity.Goods;
import com.roomtherapy.backend.domain.goods.entity.GoodsStatus;
import com.roomtherapy.backend.domain.goods.repository.GoodsRepository;
import com.roomtherapy.backend.domain.goods.service.RedisGoodsStockService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RedisGoodsStockConcurrencyTest {

    @Autowired
    private RedisGoodsStockService redisGoodsStockService;

    @Autowired
    private GoodsRepository goodsRepository;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Test
    @DisplayName("재고 10개인 굿즈에 100개 스레드가 동시 차감 요청 시 정확히 10건만 성공하고 최종 재고는 0이다")
    void tryDecreaseStock_100ConcurrentThreads_only10Succeed() throws InterruptedException {
        int initialStock = 10;
        int threadCount = 100;

        Goods goods = goodsRepository.save(Goods.builder()
                .name("동시성 테스트 굿즈")
                .description("선착순 10개")
                .price(0)
                .stockQuantity(initialStock)
                .status(GoodsStatus.ACTIVE)
                .build());

        redisGoodsStockService.syncStock(goods.getId(), initialStock);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    if (redisGoodsStockService.tryDecreaseStock(goods.getId(), 1)) {
                        successCount.incrementAndGet();
                    } else {
                        failCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        Object remaining = redisTemplate.opsForValue().get(RedisGoodsStockService.REDIS_STOCK_PREFIX + goods.getId());

        assertThat(successCount.get()).isEqualTo(initialStock);
        assertThat(failCount.get()).isEqualTo(threadCount - initialStock);
        assertThat(String.valueOf(remaining)).isEqualTo("0");
    }
}
