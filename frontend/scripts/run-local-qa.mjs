import { spawn, execSync, execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const frontendDir = path.resolve(__dirname, '..');
const repoRoot = path.resolve(frontendDir, '..');
const backendDir = path.join(repoRoot, 'backend');
const jarPath = path.join(backendDir, 'target', 'demo-0.0.1-SNAPSHOT.jar');
const distIndex = path.join(frontendDir, 'dist', 'index.html');

const BACKEND_URL = process.env.QA_BACKEND_URL || 'http://localhost:8080';
const FRONTEND_URL = process.env.QA_BASE_URL || 'http://localhost:4173';
const isWindows = process.platform === 'win32';

function ensureArtifactsReady() {
  if (!fs.existsSync(jarPath)) {
    console.log('[qa:local] Backend jar not found. Building with mvnw package -DskipTests...');
    const mvnCmd = isWindows ? '.\\mvnw.cmd' : './mvnw';
    execSync(`${mvnCmd} package -DskipTests`, { cwd: backendDir, stdio: 'inherit' });
  }
  if (!fs.existsSync(distIndex)) {
    console.log('[qa:local] Frontend dist not found. Building with npm run build...');
    execSync('npm run build', { cwd: frontendDir, stdio: 'inherit' });
  }
}

async function waitForServers() {
  let lastState = '';
  for (let i = 0; i < 60; i++) {
    try {
      const [b, f] = await Promise.all([
        fetch(`${BACKEND_URL}/actuator/health`).catch((e) => ({ ok: false, err: String(e) })),
        fetch(FRONTEND_URL).catch((e) => ({ ok: false, err: String(e) })),
      ]);
      lastState = `backend=${b?.status || b?.err}, frontend=${f?.status || f?.err}`;
      if (b && b.ok && f && f.ok) {
        // Allow SystemStartupRunner async seed to settle
        await new Promise((r) => setTimeout(r, 4000));
        return;
      }
    } catch (e) {
      lastState = String(e);
    }
    await new Promise((r) => setTimeout(r, 1500));
  }
  throw new Error(`[qa:local] Servers did not become ready in time (${lastState})`);
}

function killProcessTree(proc) {
  if (!proc || proc.killed || proc.exitCode !== null) return;
  try {
    if (isWindows) {
      execSync(`taskkill /PID ${proc.pid} /T /F`, { stdio: 'ignore' });
    } else {
      proc.kill('SIGTERM');
    }
  } catch {
    // Ignore already exited
  }
}

function cleanupPorts() {
  if (!isWindows) return;
  try {
    execSync(
      'powershell -NoProfile -Command "Get-NetTCPConnection -LocalPort 8080,4173 -State Listen -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue }"',
      { stdio: 'ignore' }
    );
  } catch {
    // Ignore
  }
}

async function main() {
  ensureArtifactsReady();
  cleanupPorts();

  console.log('[qa:local] Starting isolated CI backend (:8080) and Vite preview (:4173)...');
  const backendProc = spawn(
    'java',
    [
      '-jar',
      jarPath,
      '--spring.profiles.active=ci',
      '--com.example.ims.util.SystemStartupRunner.enabled=true',
    ],
    { cwd: repoRoot, stdio: 'ignore', detached: false }
  );

  const viteBin = path.join(frontendDir, 'node_modules', 'vite', 'bin', 'vite.js');
  const frontendProc = spawn(
    process.execPath,
    [viteBin, 'preview', '--host', '127.0.0.1', '--port', '4173', '--strictPort'],
    { cwd: frontendDir, stdio: 'ignore', detached: false }
  );

  let exitCode = 1;
  try {
    await waitForServers();
    console.log('[qa:local] Servers ready. Running Playwright local E2E suite...');
    const extraArgs = process.argv.slice(2);
    const pwCmd = isWindows ? 'npx.cmd' : 'npx';
    const pwArgs = ['playwright', 'test', '--project=local', ...extraArgs];
    const pwRes = await new Promise((resolve) => {
      const child = spawn(pwCmd, pwArgs, {
        cwd: frontendDir,
        stdio: 'inherit',
        shell: isWindows,
        env: {
          ...process.env,
          QA_BASE_URL: FRONTEND_URL,
          QA_BACKEND_URL: BACKEND_URL,
        },
      });
      child.on('exit', (code) => resolve(code ?? 1));
    });
    exitCode = pwRes;
  } finally {
    console.log('[qa:local] Cleaning up local CI servers...');
    killProcessTree(frontendProc);
    killProcessTree(backendProc);
    cleanupPorts();

    console.log('[qa:local] Generating Markdown QA report (qa-reports/qa_report_latest.md)...');
    try {
      execFileSync(process.execPath, [path.join(__dirname, 'generate-qa-md-report.mjs')], {
        cwd: frontendDir,
        stdio: 'inherit',
        env: {
          ...process.env,
          QA_TARGET_URL: FRONTEND_URL,
        },
      });
    } catch (reportErr) {
      console.error('[qa:local] Failed to generate Markdown report:', reportErr.message);
    }
  }

  process.exit(exitCode);
}

main().catch((err) => {
  console.error(err);
  cleanupPorts();
  process.exit(1);
});
