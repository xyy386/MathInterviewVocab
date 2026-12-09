#!/usr/bin/env node
// 生成并签名 Android 更新索引 updates/android/latest.json{,.sig}（格式见 docs/UPDATE-INDEX.md）。
// 用法：
//   ANDROID_UPDATE_SIGNING_KEY=/private/android-ed25519.private.pem \
//     node Scripts/sign_android_index.mjs APK SHA256SUMS-Android.txt RELEASE-NOTES.md NEW_OUTPUT_DIRECTORY
// 私钥只按路径读取，不打印、不复制；签名后立即用应用内固定公钥回验。
import { createHash, createPrivateKey, createPublicKey, sign, verify } from 'node:crypto';
import { mkdir, readFile, stat, writeFile } from 'node:fs/promises';
import path from 'node:path';

const root = path.resolve(import.meta.dirname, '..');
const [apkPath, checksumPath, notesPath, outputDirectory] = process.argv.slice(2);
if (!apkPath || !checksumPath || !notesPath || !outputDirectory || !process.env.ANDROID_UPDATE_SIGNING_KEY) {
    throw new Error('Usage: ANDROID_UPDATE_SIGNING_KEY=/private/key.pem node Scripts/sign_android_index.mjs APK SHA256SUMS-Android.txt NOTES.md NEW_OUTPUT_DIRECTORY');
}

const apkName = path.basename(apkPath);
const version = /^MathInterviewVocab-Android-universal-v(\d+\.\d+\.\d+)\.apk$/.exec(apkName)?.[1];
if (!version) throw new Error(`Unexpected APK name: ${apkName}`);
if (path.basename(checksumPath) !== 'SHA256SUMS-Android.txt') throw new Error('Checksum file must be named SHA256SUMS-Android.txt');

const gradle = await readFile(path.join(root, 'Android/app/build.gradle.kts'), 'utf8');
const versionName = /versionName = "([^"]+)"/.exec(gradle)?.[1];
const versionCode = /versionCode = (\d+)/.exec(gradle)?.[1];
if (versionName !== version || !versionCode) throw new Error(`build.gradle.kts versionName ${versionName} does not match ${version}`);

const describe = async file => {
    const bytes = await readFile(file);
    return { name: path.basename(file), bytes: bytes.length, sha256: createHash('sha256').update(bytes).digest('hex'), content: bytes };
};
const apk = await describe(apkPath);
const checksums = await describe(checksumPath);
const listed = new Map(checksums.content.toString('utf8').split('\n').filter(Boolean)
    .map(line => /^([0-9a-f]{64}) [ *](\S+)$/.exec(line.replace(/\r$/, '')) ?? (() => { throw new Error(`Bad checksum line: ${line}`); })())
    .map(match => [match[2], match[1]]));
if (listed.get(apkName) !== apk.sha256) throw new Error('SHA256SUMS-Android.txt does not match the APK.');

const notes = (await readFile(notesPath, 'utf8')).trim() + '\n';
if (notes.length > 8000) throw new Error('Release notes exceed the 8000-character index limit.');

const index = {
    schema: 1,
    platform: 'android-universal',
    version,
    build: versionCode,
    notes,
    assets: [apk, checksums].map(({ name, bytes, sha256 }) => ({ name, bytes, sha256 })),
};
const bytes = Buffer.from(JSON.stringify(index, null, 2) + '\n');

const privateKey = createPrivateKey(await readFile(process.env.ANDROID_UPDATE_SIGNING_KEY));
const pinned = /PUBLIC_KEY = "([A-Za-z0-9+/=]{44})"/.exec(await readFile(
    path.join(root, 'Android/app/src/main/java/com/xingyiyao/mathinterviewvocab/updates/UpdateIndex.kt'), 'utf8'))?.[1];
const derived = createPublicKey(privateKey).export({ type: 'spki', format: 'der' }).subarray(-32).toString('base64');
if (!pinned || derived !== pinned) throw new Error('Android signing key does not match the public key pinned in UpdateIndex.kt.');

const signature = sign(null, bytes, privateKey).toString('base64') + '\n';
const pinnedKey = createPublicKey({ key: Buffer.concat([Buffer.from('302a300506032b6570032100', 'hex'), Buffer.from(pinned, 'base64')]), format: 'der', type: 'spki' });
if (!verify(null, bytes, pinnedKey, Buffer.from(signature.trim(), 'base64'))) throw new Error('Signature self-check failed.');

if (await stat(outputDirectory).then(() => true, () => false)) throw new Error(`Refusing to overwrite ${outputDirectory}`);
await mkdir(outputDirectory, { recursive: true });
await writeFile(path.join(outputDirectory, 'latest.json'), bytes, { flag: 'wx' });
await writeFile(path.join(outputDirectory, 'latest.json.sig'), signature, { flag: 'wx' });
console.log(`Signed Android ${version} (build ${versionCode}) index: ${index.assets.map(a => `${a.name} ${a.bytes}B`).join(', ')}. Private key was not copied.`);
