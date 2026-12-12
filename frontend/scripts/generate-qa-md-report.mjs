import fs from 'node:fs';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const frontendDir = path.resolve(__dirname, '..');
const repoRoot = path.resolve(frontendDir, '..');
const reportsDir = path.join(repoRoot, 'qa-reports');
const resultsPath = path.join(reportsDir, 'results.json');
const mdOutputPath = path.join(reportsDir, 'qa_report_latest.md');

function stripAnsi(str = '') {
  return String(str).replace(/\u001b\[[0-9;]*m/g, '');
}

function getCommitHash() {
  try {
    return execSync('git rev-parse --short HEAD', { cwd: repoRoot, encoding: 'utf8' }).trim();
  } catch {
    return 'unknown';
  }
}

function collectTests(suite, parentTitles = [], out = []) {
  const titles = suite.title ? [...parentTitles, suite.title] : parentTitles;

  for (const spec of suite.specs || []) {
    for (const testRun of spec.tests || []) {
      const results = testRun.results || [];
      const lastResult = results[results.length - 1] || {};
      const status = testRun.status || lastResult.status || 'unknown';
      const durationMs = results.reduce((sum, r) => sum + (r.duration || 0), 0);

      let diagnostics = null;
      const screenshots = [];
      for (const att of lastResult.attachments || []) {
        if (att.name === 'screenshot' && att.path) {
          screenshots.push(att.path);
        }
        if (att.name === 'qa-diagnostics' && att.body) {
          try {
            const decoded = Buffer.from(att.body, 'base64').toString('utf8');
            diagnostics = JSON.parse(decoded);
          } catch {
            // ignore malformed attachment
          }
        }
      }

      out.push({
        file: spec.file || suite.file || 'unknown',
        title: [...titles, spec.title].filter(Boolean).join(' › '),
        status,
        durationMs,
        errorMessage: stripAnsi(lastResult.error?.message || lastResult.error?.value || ''),
        diagnostics,
        screenshots,
      });
    }
  }

  for (const child of suite.suites || []) {
    collectTests(child, titles, out);
  }
  return out;
}

function main() {
  fs.mkdirSync(reportsDir, { recursive: true });

  if (!fs.existsSync(resultsPath)) {
    const emptyMd = [
      '# QMS/IMS 자동 E2E QA 리포트',
      '',
      '- **상태**: `qa-reports/results.json` 파일을 찾을 수 없어 리포트를 생성하지 못했습니다.',
      `- **생성 시각**: ${new Date().toISOString()}`,
    ].join('\n');
    fs.writeFileSync(mdOutputPath, emptyMd, 'utf8');
    console.warn('[qa:report] results.json not found.');
    return;
  }

  const raw = JSON.parse(fs.readFileSync(resultsPath, 'utf8'));
  const allTests = [];
  for (const s of raw.suites || []) {
    collectTests(s, [], allTests);
  }

  const passedTests = allTests.filter((t) => t.status === 'expected' || t.status === 'passed');
  const failedTests = allTests.filter((t) => t.status === 'unexpected' || t.status === 'failed' || t.status === 'timedOut');
  const skippedTests = allTests.filter((t) => t.status === 'skipped');
  const totalDurationMs = raw.stats?.duration ?? allTests.reduce((s, t) => s + t.durationMs, 0);

  const targetUrl = process.env.QA_TARGET_URL || process.env.QA_BASE_URL || 'http://localhost:4173';
  const commitHash = getCommitHash();
  const runAt = raw.stats?.startTime || new Date().toISOString();

  const lines = [];
  lines.push('# QMS/IMS 자동 E2E QA 리포트');
  lines.push('');
  lines.push('## 1. 실행 요약표');
  lines.push('');
  lines.push('| 항목 | 값 |');
  lines.push('| :--- | :--- |');
  lines.push(`| **실행 일시** | ${runAt} |`);
  lines.push(`| **대상 URL** | ${targetUrl} |`);
  lines.push(`| **커밋 해시** | \`${commitHash}\` |`);
  lines.push(`| **총 테스트 수** | ${allTests.length}건 |`);
  lines.push(`| **PASS / FAIL / SKIP** | ${passedTests.length} PASS / ${failedTests.length} FAIL / ${skippedTests.length} SKIP |`);
  lines.push(`| **총 소요 시간** | ${(totalDurationMs / 1000).toFixed(2)}s |`);
  lines.push('');
  lines.push('---');
  lines.push('');
  lines.push('## 2. 발견된 오류 상세 (FAIL 항목 전용)');
  lines.push('');

  if (failedTests.length === 0) {
    lines.push('**모든 자동 QA 항목 통과 (오류 0건)**');
    lines.push('');
  } else {
    failedTests.forEach((t, idx) => {
      lines.push(`### ❌ 오류 #${idx + 1}: ${t.title}`);
      lines.push(`- **테스트 파일**: \`${t.file}\``);
      lines.push(`- **실패 원인 (Assertion / Error)**:`);
      lines.push('```text');
      lines.push((t.errorMessage || '상세 오류 메시지 없음').slice(0, 2000));
      lines.push('```');
      if (t.diagnostics) {
        const ce = t.diagnostics.consoleErrors || [];
        const pe = t.diagnostics.pageErrors || [];
        const rf = t.diagnostics.failedRequests || [];
        const br = t.diagnostics.badResponses || [];
        lines.push(`- **브라우저 console.error / pageerror**: console ${ce.length}건, pageerror ${pe.length}건`);
        if (ce.length > 0 || pe.length > 0) {
          lines.push('```text');
          [...ce, ...pe].slice(0, 10).forEach((e) => lines.push(e));
          lines.push('```');
        }
        lines.push(`- **CORS / 네트워크 차단 (requestfailed)**: ${rf.length}건`);
        if (rf.length > 0) {
          rf.slice(0, 10).forEach((r) => lines.push(`  - \`${r.method || 'GET'} ${r.url}\` — ${r.reason || 'failed'}`));
        }
        lines.push(`- **실패 HTTP 요청 (4xx / 5xx)**: ${br.length}건`);
        if (br.length > 0) {
          br.slice(0, 15).forEach((r) => lines.push(`  - \`${r.method || 'GET'} ${r.url}\` → **${r.status}** ${r.summary ? `(${r.summary})` : ''}`));
        }
      }
      if (t.screenshots.length > 0) {
        lines.push(`- **실패 스크린샷 경로**:`);
        t.screenshots.forEach((sp) => lines.push(`  - \`${sp}\``));
      }
      lines.push('');
    });
  }

  lines.push('---');
  lines.push('');
  lines.push('## 3. 정상 통과(PASS) 항목 목록');
  lines.push('');
  if (passedTests.length === 0) {
    lines.push('- 통과한 항목이 없습니다.');
  } else {
    passedTests.forEach((t) => {
      lines.push(`- [x] \`${t.file}\` — ${t.title} (${(t.durationMs / 1000).toFixed(2)}s)`);
    });
  }
  lines.push('');

  fs.writeFileSync(mdOutputPath, lines.join('\n'), 'utf8');
  console.log(`[qa:report] Generated ${mdOutputPath} (${passedTests.length} PASS, ${failedTests.length} FAIL)`);
}

main();
