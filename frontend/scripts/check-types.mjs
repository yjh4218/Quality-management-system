// `tsc --noEmit` 결과를 typecheck-baseline.json(파일·오류코드별 건수)과 비교해 늘어난 것만 실패시킨다.
// 목록 갱신: npm run typecheck -- --update
import { spawnSync } from 'child_process';
import fs from 'fs';
import { createRequire } from 'module';

const BASELINE = 'typecheck-baseline.json';
const tsc = createRequire(import.meta.url).resolve('typescript/bin/tsc');
const run = spawnSync(process.execPath, [tsc, '--noEmit', '--pretty', 'false'], {
  encoding: 'utf8',
  maxBuffer: 64 * 1024 * 1024,
});

const current = {};
const lines = {};
for (const line of run.stdout.split(/\r?\n/)) {
  const m = line.match(/^(.+?)\(\d+,\d+\): error (TS\d+):/);
  if (!m) continue;
  const key = `${m[1].replace(/\\/g, '/')} ${m[2]}`;
  current[key] = (current[key] || 0) + 1;
  (lines[key] ||= []).push(line);
}

// 파일 위치가 없는 오류(설정 오류 등)나 tsc 실행 실패는 목록과 비교하지 않고 바로 실패
if (run.status !== 0 && Object.keys(current).length === 0) {
  console.error(run.error || run.stdout || run.stderr);
  process.exit(1);
}

if (process.argv.includes('--update')) {
  const sorted = Object.fromEntries(Object.entries(current).sort(([a], [b]) => (a < b ? -1 : 1)));
  fs.writeFileSync(BASELINE, JSON.stringify(sorted, null, 2) + '\n');
  console.log(`기준 목록 갱신: ${Object.keys(sorted).length}개 항목`);
  process.exit(0);
}

const baseline = JSON.parse(fs.readFileSync(BASELINE, 'utf8'));
const added = Object.keys(current).filter((key) => current[key] > (baseline[key] || 0));
if (added.length > 0) {
  console.error('새 타입 오류가 있습니다 (파일·코드별 건수가 기준보다 많음):');
  for (const key of added) {
    console.error(`\n${key}: ${baseline[key] || 0} -> ${current[key]}`);
    for (const line of lines[key]) console.error('  ' + line);
  }
  process.exit(1);
}
console.log('타입 검사 통과 (새 오류 없음)');
