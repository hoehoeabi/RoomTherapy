package com.roomtherapy.backend.global.crypto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

/**
 * 기존 DB에 평문으로 저장된 개인정보(users, delivery_orders)를
 * 서버 기동 시 커서 기반 청크(200건) 단위로 탐지해 AES-256-GCM 암호문으로 일괄 마이그레이션합니다.
 * (ENC:v1: 접두사가 이미 있는 행은 건너뛰므로 멱등성이 보장됩니다.)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PiiEncryptionMigrationRunner implements ApplicationRunner {

    private static final int CHUNK_SIZE = 200;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void run(ApplicationArguments args) {
        int migratedUsers = migrateTableInChunks(
                "users",
                List.of("recipient_name", "phone", "zipcode", "address", "detail_address")
        );
        int migratedOrders = migrateTableInChunks(
                "delivery_orders",
                List.of("recipient_name", "phone", "zipcode", "address", "detail_address")
        );

        if (migratedUsers > 0 || migratedOrders > 0) {
            log.info("[개인정보 암호화 마이그레이션 완료] users={}건, delivery_orders={}건 암호화 전환",
                    migratedUsers, migratedOrders);
        }
    }

    private int migrateTableInChunks(String tableName, List<String> columns) {
        String selectCols = "id, " + String.join(", ", columns);
        String sql = "SELECT " + selectCols + " FROM " + tableName
                + " WHERE id > ? ORDER BY id ASC LIMIT " + CHUNK_SIZE;

        long lastId = 0L;
        int totalUpdated = 0;

        while (true) {
            final long cursorId = lastId;
            List<Map<String, Object>> chunk;
            try {
                chunk = jdbcTemplate.queryForList(sql, cursorId);
            } catch (Exception e) {
                log.error("[개인정보 암호화 마이그레이션 조회 실패] table={}, cursorId={}", tableName, cursorId, e);
                break;
            }

            if (chunk.isEmpty()) {
                break;
            }

            Integer chunkUpdated = transactionTemplate.execute(status -> processChunk(tableName, columns, chunk));
            if (chunkUpdated != null) {
                totalUpdated += chunkUpdated;
            }

            Object lastRowId = chunk.get(chunk.size() - 1).get("id");
            lastId = ((Number) lastRowId).longValue();

            if (chunk.size() < CHUNK_SIZE) {
                break;
            }
        }
        return totalUpdated;
    }

    private int processChunk(String tableName, List<String> columns, List<Map<String, Object>> rows) {
        int updatedRows = 0;
        for (Map<String, Object> row : rows) {
            Object id = row.get("id");
            boolean needsUpdate = false;

            Object[] params = new Object[columns.size() + 1];
            StringBuilder setClause = new StringBuilder();

            for (int i = 0; i < columns.size(); i++) {
                String col = columns.get(i);
                Object rawObj = row.get(col);
                String rawVal = rawObj != null ? rawObj.toString() : null;

                if (rawVal != null && !rawVal.isEmpty() && !AesCryptoUtil.isEncrypted(rawVal)) {
                    params[i] = AesCryptoUtil.encrypt(rawVal);
                    needsUpdate = true;
                } else {
                    params[i] = rawVal;
                }

                if (i > 0) setClause.append(", ");
                setClause.append(col).append(" = ?");
            }

            if (needsUpdate) {
                params[columns.size()] = id;
                try {
                    jdbcTemplate.update("UPDATE " + tableName + " SET " + setClause + " WHERE id = ?", params);
                    updatedRows++;
                } catch (Exception e) {
                    log.error("[개인정보 암호화 마이그레이션 업데이트 실패] table={}, id={}", tableName, id, e);
                    throw e;
                }
            }
        }
        return updatedRows;
    }
}
