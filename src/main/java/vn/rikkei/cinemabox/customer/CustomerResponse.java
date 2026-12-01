package vn.rikkei.cinemabox.customer;

import java.time.LocalDateTime;

public record CustomerResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        String memberLevel,
        LocalDateTime createdAt
) {
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getMemberLevel() != null ? customer.getMemberLevel().toString() : "STANDARD",
                customer.getCreatedAt()
        );
    }
}