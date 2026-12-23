-- ROLE_RESPONSIBLE_SALES 에 생산감리 공개 관리(AUDIT_DISCLOSE_MANAGE) 권한을 더한다. 다른 권한과 역할은 그대로 둔다.
-- JSON 배열이 아닌 값, 이미 권한이 있거나 ALL 인 값은 바꾸지 않는다. (PostgreSQL, H2 MODE=PostgreSQL)
UPDATE roles
SET allowed_permissions = CASE
        WHEN TRIM(SUBSTRING(TRIM(allowed_permissions), 2, LENGTH(TRIM(allowed_permissions)) - 2)) = ''
            THEN '["AUDIT_DISCLOSE_MANAGE"]'
        ELSE '["AUDIT_DISCLOSE_MANAGE",' || SUBSTRING(TRIM(allowed_permissions), 2)
    END
WHERE role_key = 'ROLE_RESPONSIBLE_SALES'
  AND TRIM(allowed_permissions) LIKE '[%]'
  AND allowed_permissions NOT LIKE '%"AUDIT_DISCLOSE_MANAGE"%'
  AND allowed_permissions NOT LIKE '%"ALL"%';
