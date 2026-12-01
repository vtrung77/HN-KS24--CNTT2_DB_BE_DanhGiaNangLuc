-- I1. Phim dành cho khán giả từ 16 tuổi (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT title, age_rating, duration_min
FROM movies
WHERE age_rating IN ('T16', 'T18')
ORDER BY age_rating DESC, title ASC;