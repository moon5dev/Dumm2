package dev.moon5.dumm2.mes;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

record MesPage<T>(List<T> items, int page, boolean hasMore) {
    static final int SIZE = 20;
    static final int MAX_PAGE = 100_000;

    static <T> MesPage<T> read(JdbcClient.StatementSpec query, Class<T> type, int page) {
        var rows = query.param("limit", SIZE + 1)
                .param("offset", page * SIZE)
                .query(type)
                .list();
        return new MesPage<>(rows.subList(0, Math.min(SIZE, rows.size())), page, page < MAX_PAGE && rows.size() > SIZE);
    }
}
