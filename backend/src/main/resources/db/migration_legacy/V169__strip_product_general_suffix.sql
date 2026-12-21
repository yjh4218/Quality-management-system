-- P2-9: 기존 제품명에 자동 부착된 _GENERAL 접미사 정리
UPDATE products
SET product_name = REGEXP_REPLACE(product_name, '_GENERAL$', '')
WHERE product_name LIKE '%\_GENERAL' ESCAPE '\';
