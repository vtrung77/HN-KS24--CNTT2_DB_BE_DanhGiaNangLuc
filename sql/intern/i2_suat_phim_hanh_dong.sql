-- I2. Suất chiếu phim hành động từ 04/12 đến 06/12 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title, r.name AS room_name, s.start_time
FROM showtimes s
         JOIN movies m ON s.movie_id = m.id
         JOIN rooms r ON s.room_id = r.id
WHERE m.genre = 'ACTION'
  AND s.start_time >= '2026-12-04 00:00:00'
  AND s.start_time < '2026-12-07 00:00:00'
ORDER BY s.start_time ASC, r.name ASC;