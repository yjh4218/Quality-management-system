-- Grant default general approval & packaging management permissions to ROLE_RESPONSIBLE_SALES once (idempotent, H2 + PostgreSQL compatible)
UPDATE roles
SET allowed_menus = '{"dashboard":["VIEW"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"packagingTemplates":["VIEW","EDIT"],"spaceRatioCalculator":["VIEW","EDIT"],"outboxCalculator":["VIEW","EDIT"]}'
WHERE role_key = 'ROLE_RESPONSIBLE_SALES'
  AND (allowed_menus IS NULL OR TRIM(allowed_menus) = '' OR TRIM(allowed_menus) = '{}');

UPDATE roles
SET allowed_menus = CONCAT(
    SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1),
    ',"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"]}'
)
WHERE role_key = 'ROLE_RESPONSIBLE_SALES'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%approvalPending%';

UPDATE roles
SET allowed_menus = CONCAT(
    SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1),
    ',"packagingTemplates":["VIEW","EDIT"],"spaceRatioCalculator":["VIEW","EDIT"],"outboxCalculator":["VIEW","EDIT"]}'
)
WHERE role_key = 'ROLE_RESPONSIBLE_SALES'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%spaceRatioCalculator%';
