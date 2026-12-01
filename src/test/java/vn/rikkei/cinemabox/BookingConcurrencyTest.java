package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingConcurrencyTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Showtime createTestShowtime(long price, int availableSeats) {
        Showtime showtime = new Showtime();
        showtime.setMovie(movieRepository.findById(1L).orElseThrow());
        showtime.setRoom(roomRepository.findById(1L).orElseThrow());
        showtime.setStartTime(LocalDateTime.of(2026, 12, 20, 19, 0));
        showtime.setPrice(price);
        showtime.setAvailableSeats(availableSeats);
        return showtimeRepository.save(showtime);
    }

    @Test
    void rollbackKhiThanhToanLoi402PaymentFailed() throws Exception {
        Showtime showtime = createTestShowtime(300_000L, 10);
        int initialSeats = showtime.getAvailableSeats();
        long bookingCountBefore = bookingRepository.count();

        // 300_000 * 4 = 1_200_000 > 1_000_000 -> FakePaymentGateway từ chối
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": 2,
                                  "showtimeId": %d,
                                  "quantity": 4
                                }
                                """.formatted(showtime.getId())))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertThat(after.getAvailableSeats()).isEqualTo(initialSeats);
        assertThat(bookingRepository.count()).isEqualTo(bookingCountBefore);
        assertThat(bookingRepository.findByShowtimeId(showtime.getId())).isEmpty();
    }

    @Test
    void datVeDongThoi25LuongVaoSuatChieu10Ghe() throws Exception {
        Showtime showtime = createTestShowtime(100_000L, 10);
        int threads = 25;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();

        String body = """
                {
                  "customerId": 2,
                  "showtimeId": %d,
                  "quantity": 1
                }
                """.formatted(showtime.getId());

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn();
            }));
        }

        ready.await();
        start.countDown();

        int createdCount = 0;
        int conflictCount = 0;
        for (Future<MvcResult> future : futures) {
            MvcResult result = future.get();
            int status = result.getResponse().getStatus();
            assertThat(status).isNotEqualTo(500);
            if (status == 201) {
                createdCount++;
            } else if (status == 409) {
                JsonNode errJson = objectMapper.readTree(result.getResponse().getContentAsString());
                assertThat(errJson.get("error").asText()).isEqualTo("NOT_ENOUGH_SEATS");
                conflictCount++;
            } else {
                throw new AssertionError("Unexpected HTTP status: " + status);
            }
        }
        pool.shutdown();

        assertThat(createdCount).isEqualTo(10);
        assertThat(conflictCount).isEqualTo(15);
        assertThat(showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats()).isEqualTo(0);
    }

    @Test
    void datVeDongThoiXenKeThanhToanThatBai402VaHopLe201() throws Exception {
        int initialSeats = 10;
        Showtime showtime = createTestShowtime(300_000L, initialSeats);

        // Xen kẽ: 6 request quantity=4 (1.200.000 -> 402) và 8 request quantity=2 (600.000 -> 201)
        List<Integer> quantities = List.of(4, 2, 4, 2, 2, 4, 2, 4, 2, 2, 4, 2, 4, 2);
        int threads = quantities.size();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();

        for (int qty : quantities) {
            String body = """
                    {
                      "customerId": 2,
                      "showtimeId": %d,
                      "quantity": %d
                    }
                    """.formatted(showtime.getId(), qty);
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn();
            }));
        }

        ready.await();
        start.countDown();

        int createdCount = 0;
        for (Future<MvcResult> future : futures) {
            MvcResult result = future.get();
            int status = result.getResponse().getStatus();
            assertThat(status).isIn(201, 402, 409);
            if (status == 201) {
                createdCount++;
            }
        }
        pool.shutdown();

        assertThat(createdCount).isEqualTo(5);

        int remainingSeats = showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats();
        List<Booking> bookings = bookingRepository.findByShowtimeId(showtime.getId());
        List<Booking> confirmedBookings = bookings.stream()
                .filter(b -> "CONFIRMED".equals(b.getStatus()))
                .toList();

        int totalConfirmedQuantity = confirmedBookings.stream()
                .mapToInt(Booking::getQuantity)
                .sum();

        assertThat(initialSeats).isEqualTo(remainingSeats + totalConfirmedQuantity);
        assertThat(confirmedBookings).hasSize(5);
        assertThat(confirmedBookings).allSatisfy(b -> assertThat(b.getPaymentRef()).isNotBlank());
    }

    @Test
    void huyVeThanhCongVaHuyLaiLanHaiTraVe409InvalidState() throws Exception {
        Showtime showtime = createTestShowtime(100_000L, 10);

        MvcResult createResult = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": 2,
                                  "showtimeId": %d,
                                  "quantity": 3
                                }
                                """.formatted(showtime.getId())))
                .andExpect(status().isCreated())
                .andReturn();

        long bookingId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();
        assertThat(showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats()).isEqualTo(7);

        mvc.perform(post("/api/bookings/{id}/cancel", bookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats()).isEqualTo(10);

        mvc.perform(post("/api/bookings/{id}/cancel", bookingId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
    }

    @Test
    void datVeSaiValidationVaKhongTimThayVaGiamGiaGoldVaCheckDb() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": null,
                                  "showtimeId": 1,
                                  "quantity": 6
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(2));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": 99999,
                                  "showtimeId": 1,
                                  "quantity": 1
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        Showtime showtime = createTestShowtime(75_555L, 5);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": 1,
                                  "showtimeId": %d,
                                  "quantity": 1
                                }
                                """.formatted(showtime.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(71777))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE showtimes SET available_seats = -1 WHERE id = ?", showtime.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
