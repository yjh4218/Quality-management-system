// 배포 의존성(package-lock.json 의 dev 가 아닌 것)에 GPL·AGPL·LGPL 또는 라이선스 미확인이 있으면 실패한다.
import fs from 'fs';
import path from 'path';

// 예외 목록: 패키지 이름 → 사유. 듀얼 라이선스는 선택한 라이선스를 적는다.
const EXCEPTIONS = {};

const lock = JSON.parse(fs.readFileSync(path.resolve(process.cwd(), 'package-lock.json'), 'utf8'));
const violations = [];
let checked = 0;

for (const [location, info] of Object.entries(lock.packages)) {
  if (!location || info.dev || info.link) continue;
  const name = location.split('node_modules/').pop();
  checked++;
  if (EXCEPTIONS[name]) continue;
  if (!info.license) violations.push(`${name}@${info.version} → 라이선스 정보 없음`);
  else if (/GPL/i.test(info.license)) violations.push(`${name}@${info.version} → ${info.license}`);
}

if (violations.length > 0) {
  console.error(`❌ GPL 계열·미확인 라이선스 ${violations.length}건:`);
  for (const v of violations) console.error('  ', v);
  process.exit(1);
}
console.log(`✅ license check passed (${checked} production packages, 0 violations).`);
