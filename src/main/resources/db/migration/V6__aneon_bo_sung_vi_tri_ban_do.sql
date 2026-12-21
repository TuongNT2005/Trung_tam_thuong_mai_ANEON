-- Bo sung cac vi tri moi cho khu vuc Tang 1 (Khu A) de gan tren ban do mat bang
INSERT IGNORE INTO vi_tri (id, zone_id, x, y, text_description, created_at, updated_at)
SELECT 'a0000000-0000-4000-8000-000000000101', id, 18.0000, 74.0000, 'Gian hàng mua sắm', NOW(), NOW()
FROM khu_vuc WHERE id = 'a0000000-0000-4000-8000-000000000003';

INSERT IGNORE INTO vi_tri (id, zone_id, x, y, text_description, created_at, updated_at)
SELECT 'a0000000-0000-4000-8000-000000000102', id, 31.0000, 74.0000, 'Gian hàng mua sắm lớn', NOW(), NOW()
FROM khu_vuc WHERE id = 'a0000000-0000-4000-8000-000000000003';

INSERT IGNORE INTO vi_tri (id, zone_id, x, y, text_description, created_at, updated_at)
SELECT 'a0000000-0000-4000-8000-000000000103', id, 33.0000, 45.0000, 'Khu gian hàng bán lẻ vừa & nhỏ', NOW(), NOW()
FROM khu_vuc WHERE id = 'a0000000-0000-4000-8000-000000000003';

INSERT IGNORE INTO vi_tri (id, zone_id, x, y, text_description, created_at, updated_at)
SELECT 'a0000000-0000-4000-8000-000000000104', id, 64.0000, 45.0000, 'Siêu thị tiêu dùng (Khu tiện ích)', NOW(), NOW()
FROM khu_vuc WHERE id = 'a0000000-0000-4000-8000-000000000003';
