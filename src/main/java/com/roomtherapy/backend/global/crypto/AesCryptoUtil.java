package com.roomtherapy.backend.global.crypto;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * 개인정보(이름, 주소, 우편번호 등) DB 저장용 AES-256-GCM 양방향 암호화 유틸리티
 * - 매 암호화마다 12바이트 랜덤 IV를 생성해 동일 평문도 매번 다른 암호문으로 저장
 * - 기존 평문 데이터 호환을 위해 암호문 접두사(ENC:v1:)로 암호화 여부 판별
 */
@Slf4j
@Component
public class AesCryptoUtil {

    public static final String ENC_PREFIX = "ENC:v1:";
    private static final String DEFAULT_DEV_KEY = "roomtherapy-local-dev-aes-256-secret-key";
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH_BIT = 128;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static volatile SecretKeySpec staticKeySpec = deriveKey(DEFAULT_DEV_KEY);

    private final String configuredSecretKey;
    private final Environment environment;

    public AesCryptoUtil(
            @Value("${app.crypto.aes-secret-key:" + DEFAULT_DEV_KEY + "}") String configuredSecretKey,
            Environment environment) {
        this.configuredSecretKey = configuredSecretKey;
        this.environment = environment;
    }

    @PostConstruct
    public void init() {
        String keyToUse = (configuredSecretKey != null && !configuredSecretKey.isBlank())
                ? configuredSecretKey
                : DEFAULT_DEV_KEY;

        boolean isProd = environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (isProd && DEFAULT_DEV_KEY.equals(keyToUse)) {
            throw new IllegalStateException(
                    "운영 환경(prod)에서는 기본 AES 암호화 키를 사용할 수 없습니다. 환경변수 AES_SECRET_KEY를 설정하세요.");
        }

        staticKeySpec = deriveKey(keyToUse);
    }

    private static SecretKeySpec deriveKey(String rawKey) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception e) {
            throw new IllegalStateException("AES-256 암호화 키 초기화에 실패했습니다.", e);
        }
    }

    public static boolean isEncrypted(String value) {
        return value != null && value.startsWith(ENC_PREFIX);
    }

    public static String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty() || isEncrypted(plainText)) {
            return plainText;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            SECURE_RANDOM.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, staticKeySpec, new GCMParameterSpec(GCM_TAG_LENGTH_BIT, iv));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv);
            buffer.put(cipherText);

            return ENC_PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception e) {
            throw new IllegalStateException("개인정보 AES 암호화에 실패했습니다.", e);
        }
    }

    public static String decrypt(String dbData) {
        if (dbData == null || dbData.isEmpty() || !isEncrypted(dbData)) {
            return dbData;
        }
        try {
            String encoded = dbData.substring(ENC_PREFIX.length());
            byte[] decoded = Base64.getDecoder().decode(encoded);
            if (decoded.length <= GCM_IV_LENGTH) {
                throw new IllegalArgumentException("손상된 암호문 길이입니다.");
            }

            byte[] iv = Arrays.copyOfRange(decoded, 0, GCM_IV_LENGTH);
            byte[] cipherText = Arrays.copyOfRange(decoded, GCM_IV_LENGTH, decoded.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, staticKeySpec, new GCMParameterSpec(GCM_TAG_LENGTH_BIT, iv));
            byte[] plainBytes = cipher.doFinal(cipherText);

            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("개인정보 AES 복호화에 실패했습니다.", e);
        }
    }
}
