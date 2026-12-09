package dev.moon5.dumm2.order;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * 이미 받은 오더번호인데 내용(제품, 수량, 납기)이 다르다. 409로 응답한다.
 *
 * <p>ERP 쪽 실수일 수 있으므로 덮어쓰지 않는다. 오더 변경은 별도 업무로 다룬다.
 */
class OrderConflictException extends ErrorResponseException {

    OrderConflictException(String orderNo) {
        super(
                HttpStatus.CONFLICT,
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "같은 오더번호로 다른 내용의 오더가 이미 있습니다: " + orderNo),
                null);
    }
}
