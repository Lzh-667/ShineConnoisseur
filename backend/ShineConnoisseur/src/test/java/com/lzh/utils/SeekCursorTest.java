package com.lzh.utils;

import com.lzh.common.BusinessException;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class SeekCursorTest {
    @Test
    void compositeSeekIncludesAllTieBreakersWithBoundParameters() {
        var time = LocalDateTime.of(2026, 10, 29, 12, 0);
        var token = SeekCursor.encode("root:1", 5, time, 10001);
        var filter = SeekCursor.after(token, "root:1", "like_count", "create_time", "id");
        String sql = filter.getSqlSegment();
        assertTrue(sql.contains("like_count <"));
        assertTrue(sql.contains("create_time <"));
        assertTrue(sql.contains("id <"));
        assertFalse(sql.contains("10001"));
        assertEquals(6, filter.getParamNameValuePairs().size());
        assertTrue(filter.getParamNameValuePairs().containsValue(10001L));
        assertTrue(filter.getParamNameValuePairs().containsValue(time));
        assertEquals(0, Pagination.lookahead(1).offset());
    }

    @Test
    void malformedWrongScopeAndWrongValueTypesAreRejected() {
        assertThrows(BusinessException.class, () -> SeekCursor.after("bad", "root:1", "id"));
        assertThrows(BusinessException.class, () -> SeekCursor.after(SeekCursor.encode("root:2", 3), "root:1", "id"));
        assertThrows(BusinessException.class, () -> SeekCursor.after(SeekCursor.encode("root:1", "oops"), "root:1", "id"));
        assertThrows(BusinessException.class, () -> SeekCursor.after(SeekCursor.encode("root:1", 0), "root:1", "id"));
        assertThrows(BusinessException.class, () -> SeekCursor.after("a".repeat(2049), "root:1", "id"));
        assertTrue(SeekCursor.after(null, "root:1", "id").isEmptyOfWhere());
    }

    @Test
    void esWindowErrorsAreNotTreatedAsServiceOutages() {
        assertThrows(BusinessException.class, () -> Pagination.rejectWindowFailure(
                new RuntimeException("wrapped", new RuntimeException("Result window is too large"))));
        assertDoesNotThrow(() -> Pagination.rejectWindowFailure(new RuntimeException("connection refused")));
    }
}
