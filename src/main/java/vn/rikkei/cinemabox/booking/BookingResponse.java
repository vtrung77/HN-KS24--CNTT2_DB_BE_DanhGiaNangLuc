package vn.rikkei.cinemabox.booking;

import java.time.LocalDateTime;

/** DTO trả về thông tin đơn đặt vé. Không trả entity trực tiếp từ controller. */
public record BookingResponse(
        Long id,
        Long customerId,
        Long showtimeId,
        Integer quantity,
        Long totalAmount,
        String status,
        String paymentRef,
        LocalDateTime createdAt
) {

    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getCustomer().getId(),
                booking.getShowtime().getId(),
                booking.getQuantity(),
                booking.getTotalAmount(),
                booking.getStatus(),
                booking.getPaymentRef(),
                booking.getCreatedAt()
        );
    }
}
