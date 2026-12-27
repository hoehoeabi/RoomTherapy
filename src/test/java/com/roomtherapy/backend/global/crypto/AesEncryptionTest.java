package com.roomtherapy.backend.global.crypto;

import com.roomtherapy.backend.domain.delivery.entity.DeliveryOrder;
import com.roomtherapy.backend.domain.delivery.entity.DeliveryStatus;
import com.roomtherapy.backend.domain.delivery.repository.DeliveryOrderRepository;
import com.roomtherapy.backend.domain.user.entity.Role;
import com.roomtherapy.backend.domain.user.entity.User;
import com.roomtherapy.backend.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class AesEncryptionTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DeliveryOrderRepository deliveryOrderRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PiiEncryptionMigrationRunner migrationRunner;

    @Test
    @DisplayName("AES-256-GCM 암호화 시 매번 랜덤 IV가 적용되어 동일 평문도 다른 암호문이 생성된다")
    void encryptAndDecrypt_randomIvAndRoundTrip() {
        String plain = "서울특별시 강남구 테헤란로 123";

        String enc1 = AesCryptoUtil.encrypt(plain);
        String enc2 = AesCryptoUtil.encrypt(plain);

        assertThat(enc1).startsWith(AesCryptoUtil.ENC_PREFIX);
        assertThat(enc2).startsWith(AesCryptoUtil.ENC_PREFIX);
        assertThat(enc1).isNotEqualTo(enc2);
        assertThat(AesCryptoUtil.decrypt(enc1)).isEqualTo(plain);
        assertThat(AesCryptoUtil.decrypt(enc2)).isEqualTo(plain);
    }

    @Test
    @DisplayName("기존 평문 데이터는 접두사(ENC:v1:)가 없으므로 복호화 시 원본 그대로 반환된다")
    void decrypt_plaintextFallback() {
        String legacyPlain = "홍길동";
        assertThat(AesCryptoUtil.decrypt(legacyPlain)).isEqualTo(legacyPlain);
    }

    @Test
    @DisplayName("User 및 DeliveryOrder 저장 시 실제 DB에는 암호문이 저장되고 JPA 조회 시 자동 복호화된다")
    void jpaConverter_encryptsInDbAndDecryptsOnRead() {
        User user = userRepository.save(User.builder()
                .kakaoId("kakao-enc-test-" + UUID.randomUUID())
                .nickname("테스터")
                .role(Role.USER)
                .recipientName("김철수")
                .zipcode("06234")
                .address("서울특별시 강남구 테헤란로 152")
                .detailAddress("강남파이낸스센터 10층")
                .build());

        DeliveryOrder order = deliveryOrderRepository.save(DeliveryOrder.builder()
                .user(user)
                .stageCode("RT-TEST-ENC1")
                .recipientName("김철수")
                .zipcode("06234")
                .address("서울특별시 강남구 테헤란로 152")
                .detailAddress("강남파이낸스센터 10층")
                .status(DeliveryStatus.ORDERED)
                .build());

        // 1. 실제 DB 컬럼 원문은 암호문(ENC:v1:...)이어야 함
        String rawDbUserName = jdbcTemplate.queryForObject(
                "SELECT recipient_name FROM users WHERE id = ?", String.class, user.getId());
        String rawDbOrderAddr = jdbcTemplate.queryForObject(
                "SELECT address FROM delivery_orders WHERE id = ?", String.class, order.getId());
        String rawDbOrderZip = jdbcTemplate.queryForObject(
                "SELECT zipcode FROM delivery_orders WHERE id = ?", String.class, order.getId());

        assertThat(rawDbUserName).startsWith(AesCryptoUtil.ENC_PREFIX);
        assertThat(rawDbOrderAddr).startsWith(AesCryptoUtil.ENC_PREFIX);
        assertThat(rawDbOrderZip).startsWith(AesCryptoUtil.ENC_PREFIX);

        // 2. JPA 엔티티 조회 시에는 평문으로 자동 복호화되어야 함
        DeliveryOrder foundOrder = deliveryOrderRepository.findById(order.getId()).orElseThrow();
        assertThat(foundOrder.getRecipientName()).isEqualTo("김철수");
        assertThat(foundOrder.getZipcode()).isEqualTo("06234");
        assertThat(foundOrder.getAddress()).isEqualTo("서울특별시 강남구 테헤란로 152");
        assertThat(foundOrder.getDetailAddress()).isEqualTo("강남파이낸스센터 10층");
    }

    @Test
    @DisplayName("PiiEncryptionMigrationRunner 실행 시 기존 DB의 평문 데이터가 암호문으로 일괄 전환된다")
    void migrationRunner_encryptsLegacyPlaintextRows() {
        User user = userRepository.save(User.builder()
                .kakaoId("kakao-mig-test-" + UUID.randomUUID())
                .nickname("마이그레이션유저")
                .role(Role.USER)
                .recipientName("초기값")
                .zipcode("11111")
                .address("초기주소")
                .build());

        // 강제로 DB에 기존 평문 상태를 모사
        jdbcTemplate.update(
                "UPDATE users SET recipient_name = ?, zipcode = ?, address = ?, detail_address = ? WHERE id = ?",
                "이영희", "12345", "경기도 성남시 분당구", "101동 202호", user.getId()
        );

        // 마이그레이션 러너 실행
        migrationRunner.run(new DefaultApplicationArguments());

        // DB 컬럼이 암호화되었는지 확인
        String migratedName = jdbcTemplate.queryForObject(
                "SELECT recipient_name FROM users WHERE id = ?", String.class, user.getId());
        String migratedZip = jdbcTemplate.queryForObject(
                "SELECT zipcode FROM users WHERE id = ?", String.class, user.getId());

        assertThat(migratedName).startsWith(AesCryptoUtil.ENC_PREFIX);
        assertThat(migratedZip).startsWith(AesCryptoUtil.ENC_PREFIX);

        // JPA로 조회 시 정상 복호화 확인
        User found = userRepository.findById(user.getId()).orElseThrow();
        assertThat(found.getRecipientName()).isEqualTo("이영희");
        assertThat(found.getZipcode()).isEqualTo("12345");
        assertThat(found.getAddress()).isEqualTo("경기도 성남시 분당구");
        assertThat(found.getDetailAddress()).isEqualTo("101동 202호");

        // 재실행(멱등성) 시 기존 암호문이 이중 암호화되지 않고 그대로 유지되는지 확인
        migrationRunner.run(new DefaultApplicationArguments());
        String afterSecondRun = jdbcTemplate.queryForObject(
                "SELECT recipient_name FROM users WHERE id = ?", String.class, user.getId());
        assertThat(afterSecondRun).isEqualTo(migratedName);
    }

    @Test
    @DisplayName("prod 프로필에서 기본 AES 키를 사용하면 Fail-Fast로 기동 예외가 발생한다")
    void init_prodWithDefaultKey_throwsException() {
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        AesCryptoUtil util = new AesCryptoUtil("roomtherapy-local-dev-aes-256-secret-key", prodEnv);

        assertThatThrownBy(util::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AES_SECRET_KEY");
    }
}
