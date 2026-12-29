// 새 DB(H2 메모리)에서 전체 E2E를 한 번에 실행한다:  node e2e/run-e2e.mjs
//   --only=playwright,track2   일부만 실행
//   --skip-build               기존 jar·dist/e2e 재사용
//   --serve                    서버와 초기 데이터만 띄우고 대기 (실패 재현용, QA_LOCAL_PASSWORD 지정)
// 이 스크립트는 자신이 띄운 프로세스만 종료한다. 포트가 사용 중이면 중단한다.
import { spawn, spawnSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const e2eDir = path.dirname(fileURLToPath(import.meta.url));
const frontendDir = path.resolve(e2eDir, '..');
const repoRoot = path.resolve(frontendDir, '..');
const backendDir = path.join(repoRoot, 'backend');
const reportDir = path.join(repoRoot, 'qa-reports');
const jar = path.join(backendDir, 'target', 'demo-0.0.1-SNAPSHOT.jar');
const viteBin = path.join(frontendDir, 'node_modules', 'vite', 'bin', 'vite.js');
const isWindows = process.platform === 'win32';

const args = process.argv.slice(2);
const only = args.find((a) => a.startsWith('--only='))?.slice(7).split(',');
const skipBuild = args.includes('--skip-build');

const backendPort = Number(process.env.QA_BACKEND_PORT || 18380);
const frontendPort = Number(process.env.QA_FRONTEND_PORT || 14380);
const BACKEND_URL = `http://localhost:${backendPort}`;
const BASE_URL = `http://localhost:${frontendPort}`;

// 비밀번호는 실행마다 새로 만들고 출력하지 않는다.
const randomPassword = () => `Qa1!${crypto.randomBytes(12).toString('hex')}`;
const testEnv = {
  ...process.env,
  QA_BASE_URL: BASE_URL,
  QA_BACKEND_URL: BACKEND_URL,
  QA_LOCAL_USERNAME: 'admin',
  QA_LOCAL_PASSWORD: process.env.QA_LOCAL_PASSWORD || randomPassword(),
  QA_USER_PASSWORD: process.env.QA_USER_PASSWORD || randomPassword(),
};

function run(command, commandArgs, options) {
  const result = spawnSync(command, commandArgs, { stdio: 'inherit', ...options });
  if (result.status !== 0) throw new Error(`실패: ${command} ${commandArgs.join(' ')}`);
}

function assertPortFree(port) {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once('error', () => reject(new Error(`포트 ${port}가 사용 중입니다. QA_BACKEND_PORT/QA_FRONTEND_PORT로 바꾸세요.`)));
    server.listen(port, () => server.close(resolve));
  });
}

function build() {
  if (skipBuild) return;
  run(isWindows ? '.\\mvnw.cmd -q package -DskipTests' : './mvnw', isWindows ? [] : ['-q', 'package', '-DskipTests'], { cwd: backendDir, shell: isWindows });
  run(process.execPath, [viteBin, 'build', '--outDir', 'dist/e2e', '--emptyOutDir'], {
    cwd: frontendDir,
    env: { ...process.env, VITE_API_BASE_URL: BACKEND_URL },
  });
}

function startBackend(workDir) {
  // 운영 DB·메일·스토리지 설정이 셸에 남아 있어도 테스트 서버에 넘기지 않는다.
  const env = Object.fromEntries(
    Object.entries(process.env).filter(([k]) => !/^(SPRING_|RESEND|STORAGE_|SMTP|MAIL_|KOREA_DATA)/i.test(k)),
  );
  Object.assign(env, {
    ADMIN_INITIAL_PASSWORD: testEnv.QA_LOCAL_PASSWORD,
    SEED_TEST_USER_PASSWORD: testEnv.QA_USER_PASSWORD,
    APP_INIT_SEED_DUMMY_DATA: 'true',
    CORS_ALLOWED_ORIGINS: BASE_URL,
    APP_FRONTEND_URL: BASE_URL,
    APP_BACKEND_URL: BACKEND_URL,
    APP_ENCRYPTION_SECRET_KEY: crypto.randomBytes(16).toString('hex'),
    APP_AUDIT_HMAC_KEY: crypto.randomBytes(32).toString('hex'),
    APP_RATELIMIT_LOGINPERMINUTE: '200',
  });
  const log = fs.openSync(path.join(reportDir, 'backend-e2e.log'), 'w');
  return spawn(
    'java',
    [
      // 외부 서비스(식약처·GitHub·메일)로 나가는 HTTP를 닫힌 프록시로 막는다.
      '-Dhttp.proxyHost=127.0.0.1', '-Dhttp.proxyPort=9', '-Dhttps.proxyHost=127.0.0.1', '-Dhttps.proxyPort=9',
      '-Dhttp.nonProxyHosts=localhost|127.0.0.1',
      '-jar', jar,
      '--spring.profiles.active=ci',
      // ci 프로필은 Flyway를 끄므로 엔티티가 아닌 채번 시퀀스를 직접 만든다(없으면 클레임 등록이 500).
      `--spring.datasource.url=jdbc:h2:mem:e2edb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;INIT=${['claim', 'notification', 'announcement']
        .map((n) => `CREATE SEQUENCE IF NOT EXISTS ${n}_number_seq`)
        .join('\\;')}`,
      `--server.port=${backendPort}`,
      // Flyway 가 꺼져 있으므로 역할 시드 SQL 은 스키마 생성 뒤에 직접 실행한다.
      // 운영(application-prod)과 같게 끈다. 켜져 있으면 알림 스트림이 DB 연결을 계속 쥔다.
      '--spring.jpa.open-in-view=false',
      '--spring.sql.init.mode=always',
      '--spring.sql.init.encoding=UTF-8',
      '--spring.jpa.defer-datasource-initialization=true',
      `--spring.sql.init.data-locations=file:${path.join(e2eDir, 'seed-prereq.sql')},${['V180__seed_reference_data', 'V181__grant_quality_module_permissions',
        'V182__grant_responsible_sales_default_menus', 'V183__grant_quality_ncr_capa_permissions',
        'V193__approval_roles_and_line', 'V197__add_permission_action_columns',
        'V198__connect_admin_menu_permissions', 'V199__connect_product_quality_permissions',
        'V200__connect_quality_system_permissions', 'V201__grant_manufacturer_audit_view_edit',
        'V203__grant_approval_submit_permissions', 'V204__grant_screen_cell_permissions']
        .map((n) => `classpath:db/migration/${n}.sql`)
        .join(',')}`,
      '--com.example.ims.util.SystemStartupRunner.enabled=true',
    ],
    { cwd: workDir, env, stdio: ['ignore', log, log] },
  );
}

async function waitFor(label, check, procs) {
  for (let i = 0; i < 180; i++) {
    if (procs.some((p) => p.exitCode !== null)) throw new Error(`${label}: 서버 프로세스가 종료되었습니다 (qa-reports 로그 확인).`);
    if (await check().catch(() => false)) return;
    await new Promise((r) => setTimeout(r, 1000));
  }
  throw new Error(`${label}: 180초 안에 준비되지 않았습니다.`);
}

function stop(proc) {
  if (!proc || proc.exitCode !== null) return;
  if (isWindows) spawnSync('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { stdio: 'ignore' });
  else proc.kill('SIGTERM');
}

function runSuite(name, commandArgs) {
  console.log(`\n===== ${name} =====`);
  const started = Date.now();
  const result = spawnSync(process.execPath, commandArgs, {
    cwd: frontendDir,
    env: testEnv,
    encoding: 'utf8',
    maxBuffer: 64 * 1024 * 1024,
    timeout: 20 * 60_000,
  });
  const output = `${result.stdout || ''}${result.stderr || ''}`;
  fs.writeFileSync(path.join(reportDir, `${name}.log`), output);
  process.stdout.write(output);
  return { name, ok: result.status === 0, seconds: Math.round((Date.now() - started) / 1000) };
}

async function main() {
  await assertPortFree(backendPort);
  await assertPortFree(frontendPort);
  fs.mkdirSync(reportDir, { recursive: true });
  build();

  const workDir = fs.mkdtempSync(path.join(os.tmpdir(), 'qms-e2e-'));
  const backend = startBackend(workDir);
  const frontend = spawn(
    process.execPath,
    [viteBin, 'preview', '--outDir', 'dist/e2e', '--port', String(frontendPort), '--strictPort'],
    { cwd: frontendDir, stdio: 'ignore' },
  );
  const results = [];
  try {
    const servers = [backend, frontend];
    await waitFor('백엔드', async () => (await fetch(`${BACKEND_URL}/actuator/health`)).ok, servers);
    await waitFor('초기 데이터', async () =>
      fs.readFileSync(path.join(reportDir, 'backend-e2e.log'), 'utf8').includes('Background initialization complete'), servers);
    await waitFor('프론트', async () => (await fetch(BASE_URL)).ok, servers);

    run(process.execPath, [path.join(e2eDir, 'setup-data.mjs')], { cwd: frontendDir, env: testEnv });

    if (args.includes('--serve')) {
      console.log(`대기 중: ${BASE_URL} (Ctrl+C 또는 작업 중지로 종료)`);
      await new Promise((resolve) => process.once('SIGINT', resolve));
      return;
    }

    const playwrightCli = path.join(frontendDir, 'node_modules', '@playwright', 'test', 'cli.js');
    const suites = [
      ['playwright', [playwrightCli, 'test', '--project=local']],
      ...[1, 2, 3, 4, 5].map((n) => [`track${n}`, [path.join(e2eDir, `qa-track-${n}.mjs`)]]),
      ['roles', [path.join(e2eDir, 'qa-roles-approval.mjs')]],
    ];
    for (const [name, commandArgs] of suites) {
      if (!only || only.includes(name)) results.push(runSuite(name, commandArgs));
    }
  } finally {
    stop(frontend);
    stop(backend);
    // Windows는 프로세스가 완전히 끝나야 작업 폴더를 지울 수 있다. 임시 폴더 삭제 실패로 결과를 바꾸지 않는다.
    if (backend.exitCode === null && backend.signalCode === null) await new Promise((resolve) => backend.once('exit', resolve));
    try {
      fs.rmSync(workDir, { recursive: true, force: true, maxRetries: 10, retryDelay: 500 });
    } catch (error) {
      console.warn(`임시 폴더를 지우지 못했습니다: ${workDir} (${error.code})`);
    }
  }

  const summary = [
    '# E2E 실행 요약',
    '',
    `- 실행 일시: ${new Date().toISOString()}`,
    `- 대상: ${BASE_URL} (새 H2 메모리 DB)`,
    '',
    '| 묶음 | 결과 | 시간(초) | 로그 |',
    '|---|---|---|---|',
    ...results.map((r) => `| ${r.name} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.seconds} | ${r.name}.log |`),
    '',
  ].join('\n');
  fs.writeFileSync(path.join(reportDir, 'e2e_summary.md'), summary);
  if (results.some((r) => r.name === 'playwright')) {
    spawnSync(process.execPath, [path.join(frontendDir, 'scripts', 'generate-qa-md-report.mjs')], {
      cwd: frontendDir, env: { ...testEnv, QA_TARGET_URL: BASE_URL }, stdio: 'inherit',
    });
  }
  console.log(`\n${summary}`);
  process.exit(results.length && results.every((r) => r.ok) ? 0 : 1);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
