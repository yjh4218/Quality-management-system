#!/usr/bin/env bash
# prod 프로파일 jar를 PostgreSQL에 기동해 마이그레이션·로그인·메뉴를 확인하고 종료한다.
# 사용: pg-boot-check.sh <jar> <db이름> <기대하는 Flyway 최신 버전>
# 필요 환경변수: PGHOST PGUSER PGPASSWORD ADMIN_INITIAL_PASSWORD APP_ENCRYPTION_SECRET_KEY APP_AUDIT_HMAC_KEY PROXY_SHARED_SECRET
set -euo pipefail
jar=$1 db=$2 expected=$3
port=18380
log="boot-$db.log"

export SPRING_DATASOURCE_URL="jdbc:postgresql://$PGHOST:${PGPORT:-5432}/$db"
export SPRING_DATASOURCE_USERNAME="$PGUSER"
export SPRING_DATASOURCE_PASSWORD="$PGPASSWORD"
export SPRING_SESSION_JDBC_INITIALIZE_SCHEMA=always
export CORS_ALLOWED_ORIGINS="http://localhost:14380"

# 닫힌 프록시로 외부 서비스(식약처·GitHub·메일) 호출을 막는다.
java -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=9 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=9 \
  "-Dhttp.nonProxyHosts=localhost|127.0.0.1" \
  -jar "$jar" --spring.profiles.active=prod --server.port=$port > "$log" 2>&1 &
pid=$!
trap 'kill $pid 2>/dev/null || true; wait $pid 2>/dev/null || true' EXIT

for _ in $(seq 1 180); do
  if ! kill -0 $pid 2>/dev/null; then echo "서버가 기동 중 종료되었습니다"; tail -n 100 "$log"; exit 1; fi
  grep -q "Background initialization complete" "$log" && curl -fs "http://localhost:$port/actuator/health" >/dev/null && break
  sleep 1
done
grep -q "Background initialization complete" "$log" || { echo "초기화가 끝나지 않았습니다"; tail -n 100 "$log"; exit 1; }

# 초기화 작업은 실패를 로그만 남기고 넘어가므로 여기서 잡는다.
if grep -q "Failed during task" "$log"; then grep "Failed during task" "$log"; exit 1; fi

# 19.1 같은 점 버전이 있어 앞자리만 비교한다.
version=$(psql -d "$db" -tAc "SELECT max(split_part(version, '.', 1)::int) FROM flyway_schema_history WHERE success")
failed=$(psql -d "$db" -tAc "SELECT count(*) FROM flyway_schema_history WHERE NOT success")
[ "$version" = "$expected" ] && [ "$failed" = "0" ] || { echo "Flyway 버전 $version (기대 $expected), 실패 $failed건"; exit 1; }

jar_file=$(mktemp)
origin="Origin: $CORS_ALLOWED_ORIGINS"
# 비밀번호가 프로세스 인자에 남지 않도록 표준입력으로 넘긴다.
printf '%s' "$ADMIN_INITIAL_PASSWORD" | curl -fsS -o /dev/null -c "$jar_file" -H "$origin" \
  --data-urlencode username=admin --data-urlencode password@- "http://localhost:$port/api/auth/login"
# 운영 쿠키는 Secure라 http에서는 curl이 다시 보내지 않으므로 직접 붙인다.
cookie=$(awk '$6 == "QMS_SESSION_V2" { print $6 "=" $7 }' "$jar_file")
rm -f "$jar_file"
[ -n "$cookie" ] || { echo "세션 쿠키가 없습니다"; exit 1; }

curl -fsS -b "$cookie" "http://localhost:$port/api/auth/me" \
  | node -e 'const me = JSON.parse(require("fs").readFileSync(0, "utf8")); process.exit(me.data?.roles?.[0]?.allowedMenus?.length > 2 ? 0 : 1)' || { echo "관리자 메뉴 권한이 비어 있습니다"; exit 1; }
curl -fsS -b "$cookie" -o /dev/null "http://localhost:$port/api/dynamic/menus/my-menus"
echo "OK: $db v$version 기동·로그인·메뉴 확인"
