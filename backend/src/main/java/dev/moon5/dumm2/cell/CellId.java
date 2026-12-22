package dev.moon5.dumm2.cell;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class CellId {
    private CellId() {}

    public static String format(long id) {
        return "CELL-" + id;
    }

    public static long parse(String value) {
        if (value.matches("CELL-[1-9][0-9]{0,18}")) {
            try {
                return Long.parseLong(value.substring("CELL-".length()));
            } catch (NumberFormatException ignored) {
                // 19자리 숫자도 BIGINT 범위를 넘을 수 있다.
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "셀 ID 형식을 확인하세요. 예: CELL-1");
    }
}
