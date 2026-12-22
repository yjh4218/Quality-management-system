-- V162: Idempotent seeding of default packaging_space_rules for prod (PostgreSQL) & ci/local (H2)
INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'KR_GENERAL', 'KR', '한국 단위 일반 화장품 (향수 제외)', 10.0, 30.0, 5.0, FALSE, 2,
       '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1 / KS T 1303', '2024-04-30',
       '내용량 30mL/30g 이하 단위 화장품 제외, 고정·완충재 가산 여유치 5mm(2.5mm×2), 2차 이내 포장'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'KR_GENERAL');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'KR_CLEANSING', 'KR', '한국 인체·두발 세정용 화장품', 15.0, 30.0, 5.0, FALSE, 2,
       '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1', '2024-04-30',
       '샴푸·바디워시·클렌징 등 세정용 15% 이하, 내용량 30mL/30g 이하 제외'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'KR_CLEANSING');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'KR_SET_STANDARD', 'KR', '한국 종합제품(기획세트) 일반 완충재', 25.0, NULL, 5.0, FALSE, 2,
       '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1', '2024-04-30',
       '종합제품 25% 이하 (고정·완충재 5mm 가산)'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'KR_SET_STANDARD');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'KR_SET_PVC', 'KR', '한국 종합제품(복합합성수지/PVC 받침·완충재)', 20.0, NULL, 5.0, FALSE, 2,
       '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1', '2024-04-30',
       '복합합성수지 또는 PVC 재질 받침·완충재 사용 시 20% 이하'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'KR_SET_PVC');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'KR_PARCEL', 'KR', '한국 수송용 택배 포장', 50.0, NULL, 5.0, FALSE, 1,
       '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 (일회용 수송포장)', '2024-04-30',
       '일회용 수송포장 공간비율 50% 이하 (1차 이내)'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'KR_PARCEL');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'EU_TRANSPORT', 'EU', 'EU PPWR 집합·운송·이커머스 포장', 50.0, NULL, 0.0, TRUE, NULL,
       'Regulation (EU) 2025/40 (PPWR) Article 24', '2026-08-12',
       '최대 공극률 50% 이하 (에어캡·종이 등 Void fill도 빈 공간으로 산입). 판매포장은 기능상 최소한 축소 의무(이중벽·가짜 바닥 금지)'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'EU_TRANSPORT');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'CN_GB23350', 'CN', '중국 GB 23350-2021 화장품 과대포장 제한', 30.0, NULL, 0.0, FALSE, 4,
       'GB 23350-2021 限制商品过度包装要求 食品和化妆品', '2023-09-01',
       '순함량 구간별 상한(<=1:85%, 1~5:70%, 5~15:60%, 15~30:50%, 30~50:40%, >50:30%), 필요공간계수 k(액체 9.0 등), 포장층수 4층 이하'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'CN_GB23350');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'US_FPLA', 'US', '미국 FDA FPLA / 캘리포니아 Slack-fill', NULL, NULL, 0.0, FALSE, NULL,
       'FDA FDCA §362(d) / FPLA / California B&P §12606', '2024-01-01',
       '고정 % 상한 대신 비기능적 빈 공간(Non-functional Slack-fill) 오도 금지 정성 평가'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'US_FPLA');

INSERT INTO packaging_space_rules (rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes)
SELECT 'JP_VOLUNTARY', 'JP', '일본 화장품공업협회 적정포장 자율규제', NULL, NULL, 0.0, FALSE, NULL,
       '일본화장품공업연합회(JCIA) 적정포장 가이드라인', '2024-01-01',
       '자율 규제 가이드라인 기반 과대포장 지양 권고'
WHERE NOT EXISTS (SELECT 1 FROM packaging_space_rules WHERE rule_key = 'JP_VOLUNTARY');
