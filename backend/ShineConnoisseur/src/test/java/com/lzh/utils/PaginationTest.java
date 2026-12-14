package com.lzh.utils;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.RowBounds;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PaginationTest {
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 10, 11, 20, 21, 33})
    void lookaheadTraversesEveryRecordExactlyOnce(int total) {
        List<Integer> source = IntStream.rangeClosed(1, total).boxed().toList();
        List<Integer> seen = new ArrayList<>();
        for (int current = 1; ; current++) {
            Page<Integer> page = Pagination.lookahead(current);
            var search = Pagination.searchLookahead(current);
            assertEquals(page.offset(), search.getOffset());
            assertEquals(11, search.getPageSize());
            assertFalse(page.searchCount());
            int start = Math.min((int) page.offset(), total);
            List<Integer> batch = source.subList(start, Math.min(start + (int) page.getSize(), total));
            seen.addAll(batch.subList(0, Math.min(10, batch.size())));
            if (batch.size() <= 10) break;
        }
        assertEquals(source, seen);
    }

    @Test
    void mysqlInterceptorUsesTenRowStrideAndElevenRowLimit() throws Exception {
        Configuration config = new Configuration();
        var source = new StaticSqlSource(config, "SELECT id FROM review ORDER BY id");
        var statement = new MappedStatement.Builder(config, "pagination", source, SqlCommandType.SELECT).build();
        var parameters = Map.of("page", Pagination.lookahead(2));
        var sql = statement.getBoundSql(parameters);
        new PaginationInnerInterceptor(DbType.MYSQL)
                .beforeQuery(null, statement, parameters, RowBounds.DEFAULT, null, sql);
        assertTrue(sql.getSql().contains("LIMIT"));
        List<Long> values = sql.getParameterMappings().stream()
                .map(p -> ((Number) sql.getAdditionalParameter(p.getProperty())).longValue()).toList();
        assertEquals(List.of(10L, 11L), values);
    }

    @Test
    void normalizesInvalidPagesAndAvoidsIntegerOverflow() {
        assertEquals(1, Pagination.current(null));
        assertEquals(1, Pagination.current(-1));
        assertEquals(1, Pagination.current(0));
        assertEquals(0, Pagination.lookahead(-1).offset());
        assertEquals(0, Pagination.searchLookahead(null).getOffset());
        assertEquals(990, Pagination.offset(100));
        assertThrows(com.lzh.common.BusinessException.class, () -> Pagination.offset(101));
        assertThrows(com.lzh.common.BusinessException.class, () -> Pagination.offset(Integer.MAX_VALUE));
    }
}
