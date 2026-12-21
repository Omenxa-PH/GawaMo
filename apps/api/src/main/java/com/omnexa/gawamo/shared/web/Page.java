package com.omnexa.gawamo.shared.web;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

public record Page<T>(List<T> items, String nextCursor) {
    public <R> Page<R> map(Function<T,R> transform) {
        return new Page<>(items.stream().map(transform).toList(), nextCursor);
    }

    // All SQL fragments are internal literals. Cursor values are only bound parameters.
    public static <T> Page<T> query(JdbcTemplate db, String query, RowMapper<T> mapper,
                                    String cursor, int limit, Object... args) {
        Failure.check(limit >= 1 && limit <= 50);
        List<Object> values = new ArrayList<>(Arrays.asList(args));
        String seek = "";
        if (cursor != null) {
            try {
                if (cursor.length() != 38) throw new IllegalArgumentException();
                var buffer = ByteBuffer.wrap(Base64.getUrlDecoder().decode(cursor));
                Instant time = Instant.ofEpochSecond(buffer.getLong(), buffer.getInt());
                if (time.isBefore(Instant.EPOCH) || time.getEpochSecond() > 253402300799L) throw new IllegalArgumentException();
                values.add(Timestamp.from(time));
                values.add(new UUID(buffer.getLong(), buffer.getLong()));
                seek = " WHERE (created_at,id) < (?,?)";
            } catch (RuntimeException invalid) {
                throw new Failure(400, "INVALID_CURSOR");
            }
        }
        values.add(limit + 1);
        String[] next = {null};
        List<T> fetched = db.query("SELECT * FROM (" + query + ") scoped" + seek + " ORDER BY created_at DESC,id DESC LIMIT ?",
                (rs, i) -> {
                    if (i == limit - 1) {
                        Instant time = rs.getTimestamp("created_at").toInstant();
                        UUID id = rs.getObject("id", UUID.class);
                        byte[] data = ByteBuffer.allocate(28).putLong(time.getEpochSecond()).putInt(time.getNano())
                                .putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
                        next[0] = Base64.getUrlEncoder().withoutPadding().encodeToString(data);
                    }
                    return mapper.mapRow(rs,i);
                }, values.toArray());
        return new Page<>(fetched.subList(0, Math.min(limit, fetched.size())), fetched.size() > limit ? next[0] : null);
    }
}
