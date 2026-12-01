package vn.rikkei.cinemabox.common;

/** Ném ra khi thao tác không hợp lệ với trạng thái hiện tại. GlobalExceptionHandler chuyển thành 409 INVALID_STATE. */
public class InvalidStateException extends RuntimeException {

    public InvalidStateException(String message) {
        super(message);
    }
}
