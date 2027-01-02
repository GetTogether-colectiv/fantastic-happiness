import { execFileSync } from 'node:child_process';
import { DATABASE_CONTAINER } from './ports';

export default function removeDatabase(): void {
  execFileSync('docker', ['rm', '-f', DATABASE_CONTAINER], { stdio: 'ignore' });
}
