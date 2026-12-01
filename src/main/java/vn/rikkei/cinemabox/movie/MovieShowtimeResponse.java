package vn.rikkei.cinemabox.movie;

import vn.rikkei.cinemabox.showtime.Showtime;
import java.time.LocalDateTime;

public record MovieShowtimeResponse(
        Long id,
        String roomName,
        LocalDateTime startTime,
        Integer price,
        Integer availableSeats
) {
    public static MovieShowtimeResponse from(Showtime showtime) {
        return new MovieShowtimeResponse(
                showtime.getId(),
                showtime.getRoom().getName(),
                showtime.getStartTime(),
                showtime.getPrice(),
                showtime.getAvailableSeats()
        );
    }
}