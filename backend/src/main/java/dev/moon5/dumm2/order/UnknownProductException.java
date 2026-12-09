package dev.moon5.dumm2.order;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** 제품 기준정보에 없는 제품 코드로 오더가 왔다. 400으로 응답한다. */
class UnknownProductException extends ErrorResponseException {

    UnknownProductException(String productCode) {
        super(
                HttpStatus.BAD_REQUEST,
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "등록되지 않은 제품 코드입니다: " + productCode),
                null);
    }
}
