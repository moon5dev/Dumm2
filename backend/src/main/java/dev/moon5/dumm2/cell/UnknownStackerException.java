package dev.moon5.dumm2.cell;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class UnknownStackerException extends ResponseStatusException {
    UnknownStackerException() {
        super(HttpStatus.NOT_FOUND, "적층기를 찾을 수 없습니다.");
    }
}
