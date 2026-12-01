-- F1. Lệnh CREATE TABLE refunds (xem đề). Chỉ tạo bảng refunds, không sửa bảng có sẵn.
CREATE TABLE refunds (
                         id BIGINT AUTO_INCREMENT PRIMARY KEY,
                         booking_id BIGINT NOT NULL,
                         amount BIGINT NOT NULL,
                         reason VARCHAR(200) NOT NULL,
                         status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                         created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                         CONSTRAINT fk_refunds_booking FOREIGN KEY (booking_id) REFERENCES bookings(id),
                         CONSTRAINT uq_refunds_booking UNIQUE (booking_id),
                         CONSTRAINT ck_refunds_amount CHECK (amount > 0),
                         CONSTRAINT ck_refunds_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);