package dev.moon5.dumm2.board;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Tomcat이 multipart 본문을 읽다가 크기 제한에 걸리면 컨트롤러를 고르기 전에 예외가 난다.
 * 그래서 컨트롤러 안의 핸들러가 아니라 전역 advice에서 받고, Spring 기본 처리기보다 먼저 응답한다.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class UploadLimitAdvice {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.PAYLOAD_TOO_LARGE,
                "첨부파일은 최대 5개, 파일당 5MB까지 등록할 수 있습니다.");
    }
}
