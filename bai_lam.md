# Bài làm CinemaBox – Database + Backend

Họ tên: Nguyễn Việt Trung
Mã sinh viên: PTIT-HN-174
Lớp: CNTT2

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/movies/{id}/showtimes
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):
- Hoàn thành đầy đủ phần Database (4.1.1–4.1.3, 4.2.1–4.2.3) và Backend Pha 1 (4.1.4, 4.2.4) gồm `GET /api/movies/{id}/showtimes`, các API khách hàng (`POST /api/customers`, `GET /api/customers/{id}`, `GET /api/customers` phân trang và lọc `memberLevel`) cùng validate và xử lý lỗi chuẩn `ApiError`.

## Pha 2 (được dùng AI)

Tự đánh dấu phần đã hoàn thành ở Pha 2:

- [x] 4.3.1 Ràng buộc `CHECK (available_seats >= 0)` trong `src/main/resources/schema.sql`
- [x] 4.3.2 Xử lý lỗi tập trung trong `GlobalExceptionHandler` (`409 NOT_ENOUGH_SEATS`, `402 PAYMENT_FAILED`, `409 INVALID_STATE`, `400 VALIDATION_FAILED`)
- [x] 4.3.3 Khóa bi quan `@Lock(LockModeType.PESSIMISTIC_WRITE)` trong `ShowtimeRepository` (và `BookingRepository`)
- [x] 4.3.4 (a, b, c, d) API đặt vé `POST /api/bookings` (`CreateBookingRequest`, `BookingResponse`, giảm giá 5% hạng `GOLD`, rollback khi lỗi thanh toán) & API hủy vé `POST /api/bookings/{id}/cancel`
- [x] 4.3.5 Bộ test tự động `BookingConcurrencyTest.java` & nhật ký sử dụng AI có kiểm soát

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

- **Giải pháp đã chọn:** Sử dụng khóa bi quan ở tầng cơ sở dữ liệu bằng `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `ShowtimeRepository.findByIdForUpdate(Long id)` (`SELECT s FROM Showtime s WHERE s.id = :id` sinh câu lệnh `SELECT ... FOR UPDATE`) kết hợp với `@Transactional` trong `BookingService`. Ngoài ra, `BookingRepository.findByIdForUpdate(Long id)` cũng sử dụng `PESSIMISTIC_WRITE` khi hủy vé để ngăn hai request hủy đồng thời hoàn ghế hai lần.
- **Lý do chọn:** Khóa ở mức bản ghi (`row-level lock`) theo từng `showtimeId` giúp tuần tự hóa việc đọc/kiểm tra/trừ `available_seats` đối với các request tranh chấp cùng một suất chiếu để không bao giờ bán vượt số ghế, trong khi các request đặt vé ở các suất chiếu khác nhau vẫn chạy song song bình thường. Đồng thời bổ sung lớp bảo vệ thứ hai trực tiếp ở tầng database bằng ràng buộc `CONSTRAINT chk_showtimes_available_seats CHECK (available_seats >= 0)` trong `src/main/resources/schema.sql`.
- **Cách kiểm chứng:** Viết và chạy bộ test tự động đa luồng bằng JUnit 5 với `ExecutorService` và `CountDownLatch` trong `BookingConcurrencyTest` (bắn đồng thời 25 request tranh chấp một suất chiếu có 10 ghế trống và bắn hỗn hợp luồng `201` + `402`), xác nhận tổng ghế ban đầu luôn bằng ghế còn lại cộng tổng số lượng vé `CONFIRMED` và không bao giờ âm ghế.

### Cách bạn hoàn tác khi thanh toán lỗi

- Trong phương thức `BookingService.create(CreateBookingRequest)` được đánh dấu `@Transactional`, luồng xử lý thực hiện theo thứ tự: tìm `Customer`, khóa bản ghi `Showtime` bằng `PESSIMISTIC_WRITE`, kiểm tra `availableSeats >= quantity` (thiếu ghế ném `NotEnoughSeatsException` -> `409 NOT_ENOUGH_SEATS`), tính `totalAmount` (áp dụng giảm 5% làm tròn xuống tới đồng với khách hạng `GOLD` bằng `(totalAmount * 95) / 100`), trừ `availableSeats` của suất chiếu, rồi gọi `paymentGateway.charge(customer.getId(), totalAmount)`.
- Khi `PaymentGateway.charge(...)` từ chối giao dịch (vượt hạn mức `1.000.000` đồng) và ném `PaymentFailedException` (là một `RuntimeException`), Spring Transaction Manager tự động kích hoạt rollback toàn bộ giao dịch hiện tại: số ghế `available_seats` đã trừ trước đó được khôi phục nguyên vẹn và bản ghi `Booking` không được lưu vào CSDL.
- Ngoại lệ sau đó được `GlobalExceptionHandler.handlePaymentFailed(...)` bắt lại và chuyển đổi thành phản hồi HTTP `402` đúng định dạng `ApiError` với `"error": "PAYMENT_FAILED"`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- **Lớp `vn.rikkei.cinemabox.BookingConcurrencyTest`** (`@SpringBootTest` + `MockMvc`):
  1. `rollbackKhiThanhToanLoi402PaymentFailed()`: Tạo suất chiếu giá `300_000` đồng với `10` ghế trống, gọi `POST /api/bookings` với `quantity = 4` (tổng `1.200.000` đồng vượt hạn mức của `FakePaymentGateway`). Kiểm tra API trả về HTTP `402` với `"error": "PAYMENT_FAILED"`, `availableSeats` trong DB giữ nguyên `10` và không có bản ghi `Booking` mới nào được lưu.
  2. `datVeDongThoi25LuongVaoSuatChieu10Ghe()`: Dùng `ExecutorService` và `CountDownLatch` bắn đồng thời `25` luồng gọi `POST /api/bookings` (`quantity = 1`) vào cùng một suất chiếu có `10` ghế trống (giá `100_000` đồng). Kiểm tra có đúng `10` request trả `201 Created`, đúng `15` request trả `409 NOT_ENOUGH_SEATS`, không có lỗi `500`, và `availableSeats` cuối cùng trong DB bằng `0`.
  3. `datVeDongThoiXenKeThanhToanThatBai402VaHopLe201()`: Trên suất chiếu giá `300_000` đồng và `10` ghế trống, bắn đồng thời lẫn lộn `14` request gồm `quantity = 4` (`1.200.000` đồng -> `402`) và `quantity = 2` (`600.000` đồng -> `201`). Kiểm tra sau khi mọi luồng kết thúc: `ghế ban đầu == ghế còn lại + tổng quantity các vé CONFIRMED` trong DB và mọi vé `CONFIRMED` đều có `paymentRef` khác null/rỗng.
  4. `huyVeThanhCongVaHuyLaiLanHaiTraVe409InvalidState()`: Đặt một vé `CONFIRMED` (`quantity = 3`), gọi `POST /api/bookings/{id}/cancel` lần 1 kiểm tra trả về `200`, `status = CANCELLED` và `availableSeats` được hoàn lại đúng `3` ghế; gọi hủy lại chính vé đó lần 2 kiểm tra trả về `409` với `"error": "INVALID_STATE"`.
  5. `datVeSaiValidationVaKhongTimThayVaGiamGiaGoldVaCheckDb()`: Kiểm tra sai validation (`customerId = null`, `quantity = 6`) trả về `400 VALIDATION_FAILED` kèm `details`, không tìm thấy khách hàng trả về `404 NOT_FOUND`, khách hạng `GOLD` được giảm 5% làm tròn xuống theo số nguyên (`75555 -> 71777`), và ràng buộc DB `CHECK (available_seats >= 0)` chặn cập nhật `available_seats = -1` (`DataIntegrityViolationException`).

- **Lớp `vn.rikkei.cinemabox.TuKiemTraTest`** (file kiểm tra mẫu có sẵn, giữ nguyên không chỉnh sửa):
  1. `apiMauTraVePhim()`: Kiểm tra `GET /api/movies/1` trả về HTTP `200` với thông tin phim `"Biệt Đội Sấm Sét"`.
  2. `loiKhongTimThayDungDinhDangChung()`: Kiểm tra `GET /api/movies/9999` trả về HTTP `404 NOT_FOUND` đúng định dạng `ApiError`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Hỗ trợ thiết kế luồng xử lý đồng thời cho API đặt vé (`POST /api/bookings`), API hủy vé (`POST /api/bookings/{id}/cancel`) và bổ sung ràng buộc `CHECK (available_seats >= 0)` trong `schema.sql`. | Gợi ý dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `ShowtimeRepository` kết hợp `@Transactional` trong `BookingService` để khóa bản ghi suất chiếu và tự động rollback khi `PaymentFailedException` xảy ra; thêm handler trong `GlobalExceptionHandler`. | **Giữ:** Cơ chế khóa bi quan theo từng bản ghi (`PESSIMISTIC_WRITE`) trên `ShowtimeRepository` (và bổ sung thêm khóa cho `BookingRepository` khi hủy vé) cùng cơ chế rollback tự động của `@Transactional`. **Sửa:** Điều chỉnh lại đúng quy tắc nghiệp vụ của đề (giới hạn `quantity` từ `1` đến `5`, công thức giảm giá `5%` cho khách hạng `GOLD` dùng phép tính số nguyên `(totalAmount * 95) / 100` để làm tròn xuống chính xác tới đồng thay vì dùng `double` dễ sai số, đồng thời đối chiếu chặt kiểu `Long`/`Integer`/`String` của `Booking`, `Showtime`, `Customer` để biên dịch sạch). **Bỏ:** Loại bỏ các xử lý ngoại lệ thừa không nằm trong bảng mã lỗi `ApiError` quy định của đề (`400 VALIDATION_FAILED`, `402 PAYMENT_FAILED`, `404 NOT_FOUND`, `409 NOT_ENOUGH_SEATS`, `409 INVALID_STATE`). |
| 2 | Hỗ trợ sinh bộ test đa luồng bằng JUnit 5 (`@SpringBootTest` + `MockMvc`) để kiểm thử rollback `402`, tranh chấp ghế đồng thời, luồng hỗn hợp `201` + `402` và hủy vé. | Gợi ý dùng `ExecutorService` kết hợp `CountDownLatch` để ép các thread bắn đồng thời vào cùng một `showtimeId`, sau đó đối chiếu HTTP status và số ghế còn lại trong DB. | **Giữ:** Cấu trúc test đa luồng dùng `ExecutorService` + `CountDownLatch` và các assertion kiểm tra bất biến số ghế (`initialSeats == remainingSeats + tổng quantity vé CONFIRMED`). **Sửa:** Tinh chỉnh kịch bản để mỗi test tự tạo suất chiếu riêng biệt qua `ShowtimeRepository` (không gắn `@Transactional` lên test đa luồng để các thread kết nối DB thực sự thấy dữ liệu) và tránh các assertion phụ thuộc thứ tự chạy ngẫu nhiên của thread. |

- **Cách kiểm chứng sau khi dùng AI:** Chạy bộ kiểm thử tự động (`gradle test --rerun-tasks`) xác nhận 100% test xanh (gồm `TuKiemTraTest`: 2/2 pass và `BookingConcurrencyTest`: 5/5 pass, tổng 7/7 pass, 0 failures, 0 errors), kết hợp kiểm tra lại lược đồ `schema.sql`, các DTO/Controller/Service và đối chiếu dữ liệu thực tế trên H2.
