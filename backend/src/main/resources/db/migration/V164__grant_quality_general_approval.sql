-- Grant default general approval permissions to ROLE_QUALITY once (idempotent, H2 + PostgreSQL compatible)
UPDATE roles
SET allowed_menus = '{"dashboard":["VIEW"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"]}'
WHERE role_key = 'ROLE_QUALITY'
  AND (allowed_menus IS NULL OR TRIM(allowed_menus) = '' OR TRIM(allowed_menus) = '{}');

UPDATE roles
SET allowed_menus = CONCAT(
    SUBSTRING(TRIM(allowed_menus), 1, LENGTH(TRIM(allowed_menus)) - 1),
    ',"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"]}'
)
WHERE role_key = 'ROLE_QUALITY'
  AND TRIM(allowed_menus) LIKE '{%_}'
  AND allowed_menus NOT LIKE '%approvalPending%';
