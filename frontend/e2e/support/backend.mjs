// Starts a fresh seeded database and the backend, pointed at the fake model.
import { execFileSync, execSync, spawn } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { mkdtempSync, readdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../../', import.meta.url));
const backend = join(root, 'backend');
const container = 'gettogether-e2e-db';
const databasePort = 5433;
const startupAttempts = 120;

const docker = (...args) => execFileSync('docker', args, { stdio: 'pipe' });
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

try {
  docker('rm', '-f', container);
} catch {
  // Nothing was left over from an earlier run.
}
docker(
  'run', '-d', '--rm', '--name', container,
  '-p', `${databasePort}:5432`,
  '-e', 'POSTGRES_DB=gettogether',
  '-e', 'POSTGRES_USER=gettogether',
  '-e', 'POSTGRES_PASSWORD=gettogether',
  '-v', `${join(root, 'database')}:/docker-entrypoint-initdb.d:ro`,
  'postgres:16',
);

// While the scripts load, the database does not listen on TCP yet.
for (let attempt = 1; ; attempt++) {
  try {
    docker('exec', container, 'pg_isready', '-h', '127.0.0.1', '-U', 'gettogether');
    break;
  } catch (error) {
    if (attempt === startupAttempts) throw error;
    await pause(1000);
  }
}

const gradle = join(backend, process.platform === 'win32' ? 'gradlew.bat' : 'gradlew');
execSync(`"${gradle}" bootJar -q`, { cwd: backend, stdio: 'inherit' });
const libraries = join(backend, 'build', 'libs');
const jar = readdirSync(libraries).find((name) => name.endsWith('.jar') && !name.endsWith('-plain.jar'));

const server = spawn('java', ['-jar', join(libraries, jar)], {
  cwd: backend,
  stdio: 'inherit',
  env: {
    ...process.env,
    SERVER_PORT: '8180',
    SPRING_DATASOURCE_URL: `jdbc:postgresql://localhost:${databasePort}/gettogether`,
    APP_JWT_SECRET: randomBytes(48).toString('base64'),
    ADMIN_EMAIL: 'e2e-admin@gettogether.test',
    ADMIN_PASSWORD: process.env.E2E_ADMIN_PASSWORD,
    SPRING_APPLICATION_JSON: JSON.stringify({
      'app.ai.gemini.api-key': 'fake-key',
      'app.ai.gemini.base-url': 'http://localhost:8199',
      'app.ai.ollama.enabled': false,
      'app.uploads.dir': mkdtempSync(join(tmpdir(), 'gettogether-e2e-')),
      'gettogether.cors.allowed-origins': 'http://localhost:4300',
    }),
  },
});
server.on('exit', (code) => process.exit(code ?? 0));
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => server.kill());
}
