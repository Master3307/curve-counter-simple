// Builds both editions and copies them to dist-apk/ with versioned names:
//   CurveCounterSimple-Dev-vX.Y.Z.apk   free dev edition for GitHub Releases (installs next to the store app)
//   CurveCounterSimple-vX.Y.Z.aab       store edition for the Google Play upload
// Optional argument: "dev" or "store" builds only that one.
import { execSync } from 'node:child_process';
import { copyFileSync, existsSync, mkdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

const root = new URL('..', import.meta.url).pathname;
const { version } = JSON.parse(readFileSync(join(root, 'package.json'), 'utf8'));
const android = join(root, 'android');
const gradlew = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
const only = process.argv[2];

const builds = [
  { edition: 'dev', task: 'assembleDevRelease', out: 'app/build/outputs/apk/dev/release/app-dev-release.apk', name: `CurveCounterSimple-Dev-v${version}.apk`, latest: 'CurveCounterSimple-Dev-latest.apk' },
  { edition: 'store', task: 'bundleStoreRelease', out: 'app/build/outputs/bundle/storeRelease/app-store-release.aab', name: `CurveCounterSimple-v${version}.aab` },
].filter((b) => !only || b.edition === only);

execSync(`${gradlew} ${builds.map((b) => b.task).join(' ')} --no-daemon`, { cwd: android, stdio: 'inherit' });

const outDir = join(root, 'dist-apk');
mkdirSync(outDir, { recursive: true });
for (const b of builds) {
  const file = join(android, b.out);
  if (!existsSync(file)) {
    console.error('Not found:', file);
    process.exit(1);
  }
  copyFileSync(file, join(outDir, b.name));
  if (b.latest) copyFileSync(file, join(outDir, b.latest));
  console.log(`✔ ${b.edition}: dist-apk/${b.name}`);
}
