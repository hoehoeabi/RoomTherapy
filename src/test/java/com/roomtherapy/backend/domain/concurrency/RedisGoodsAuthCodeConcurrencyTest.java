package com.roomtherapy.backend.domain.concurrency;

import com.roomtherapy.backend.domain.goods.entity.Goods;
import com.roomtherapy.backend.domain.goods.entity.GoodsStatus;
import com.roomtherapy.backend.domain.goods.repository.GoodsRepository;
import com.roomtherapy.backend.domain.goods.service.GoodsAuthCodeManager;
import com.roomtherapy.backend.domain.goods.validator.RedisGoodsAuthCodeValidator;
import com.roomtherapy.backend.global.error.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RedisGoodsAuthCodeConcurrencyTest {

    @Autowired
    private GoodsAuthCodeManager goodsAuthCodeManager;

    @Autowired
    private GoodsRepository goodsRepository;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Test
    @DisplayName("동일한 1회성 굿즈 인증코드로 50개 스레드가 동시 신청 시 단 1건만 성공하고 나머지는 차단된다")
    void validateAndConsume_50ConcurrentThreads_only1Succeeds() throws InterruptedException {
        int threadCount = 50;

        Goods goods = goodsRepository.save(Goods.builder()
                .name("인증코드 동시성 굿즈")
                .description("1회용 코드 경합 테스트")
                .price(0)
                .stockQuantity(100)
                .status(GoodsStatus.ACTIVE)
                .build());

        String code = "RT-CONC-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String redisKey = RedisGoodsAuthCodeValidator.REDIS_GOODS_CODE_PREFIX + code;
        redisTemplate.opsForValue().set(redisKey, String.valueOf(goods.getId()), Duration.ofMinutes(10));

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            final long userId = 10000L + i;
            executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    goodsAuthCodeManager.validateAndConsume(goods.getId(), code, userId);
                    successCount.incrementAndGet();
                } catch (BusinessException e) {
                    failCount.incrementAndGet();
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

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(threadCount - 1);
        assertThat(redisTemplate.hasKey(redisKey)).isFalse();
    }
}
