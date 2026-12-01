package vn.rikkei.cinemabox.common;

/** Ném ra khi tham số yêu cầu không hợp lệ. GlobalExceptionHandler chuyển thành 400 BAD_REQUEST. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
