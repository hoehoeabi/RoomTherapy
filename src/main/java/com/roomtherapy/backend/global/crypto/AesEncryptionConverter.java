package com.roomtherapy.backend.global.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * JPA 엔티티 개인정보 필드를 DB 저장 시 자동 암호화하고 조회 시 자동 복호화하는 컨버터
 */
@Converter
public class AesEncryptionConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return AesCryptoUtil.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return AesCryptoUtil.decrypt(dbData);
    }
}
