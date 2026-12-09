#!/usr/bin/env node
// 生成三端共享的签名更新索引测试向量：Tests/Fixtures/update-index-vectors.json。
// 使用由固定字符串派生的“测试专用”Ed25519 密钥，结果可逐字节复现；该密钥绝不用于正式发布。
// 用法：node Scripts/generate_update_index_vectors.mjs [--check]
import { createHash, createPrivateKey, createPublicKey, sign } from 'node:crypto';
import { readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';

const root = path.resolve(import.meta.dirname, '..');
const output = path.join(root, 'Tests/Fixtures/update-index-vectors.json');

function testKey(label) {
    const seed = createHash('sha256').update(`MathInterviewVocab update-index TEST-ONLY key: ${label}`).digest();
    const privateKey = createPrivateKey({ key: Buffer.concat([Buffer.from('302e020100300506032b657004220420', 'hex'), seed]), format: 'der', type: 'pkcs8' });
    const publicKey = createPublicKey(privateKey);
    return {
        privateKey,
        raw: publicKey.export({ type: 'spki', format: 'der' }).subarray(-32).toString('base64'),
        pem: publicKey.export({ type: 'spki', format: 'pem' }).toString().trim(),
    };
}

const key = testKey('primary');
const otherKey = testKey('attacker');
const sha = character => character.repeat(64);
const version = '9.8.7';
const platforms = {
    'macos-universal': {
        build: '42',
        assets: [
            { name: `MathInterviewVocab-macOS-universal-v${version}.zip`, bytes: 52_000_000, sha256: sha('a') },
            { name: 'appcast.xml', bytes: 1636, sha256: sha('b') },
        ],
    },
    'windows-x64': {
        build: `${version}.42`,
        assets: [
            { name: `MathInterviewVocab-Windows-x64-Setup-v${version}.exe`, bytes: 155_000_000, sha256: sha('c') },
            { name: 'Windows-update.json', bytes: 236, sha256: sha('d') },
            { name: 'Windows-update.json.sig', bytes: 89, sha256: sha('e') },
        ],
    },
    'android-universal': {
        build: '42',
        assets: [
            { name: `MathInterviewVocab-Android-universal-v${version}.apk`, bytes: 101_000_000, sha256: sha('f') },
            { name: 'SHA256SUMS-Android.txt', bytes: 98, sha256: sha('0') },
        ],
    },
};

const encode = index => Buffer.from(JSON.stringify(index, null, 2) + '\n');
const signed = (bytes, signer = key) => sign(null, bytes, signer.privateKey).toString('base64');
const vectors = [];
for (const [platform, shape] of Object.entries(platforms)) {
    const index = { schema: 1, platform, version, build: shape.build, notes: '# 测试向量\n\n仅用于自动化测试。', assets: shape.assets };
    const add = (name, expect, bytes, signature = signed(bytes)) =>
        vectors.push({ name: `${platform}: ${name}`, platform, expect, index: bytes.toString('base64'), signature });

    const valid = encode(index);
    add('valid signed index', 'valid', valid);
    const tampered = Buffer.from(valid);
    tampered[tampered.indexOf('测'.charAt(0)) - 1] ^= 0x01; // 签名之后改动一个字节
    add('one byte changed after signing', 'invalid', tampered, signed(valid));
    add('signed by an unknown key', 'invalid', valid, signed(valid, otherKey));
    add('extra top-level field', 'invalid', encode({ ...index, url: 'https://example.com/evil.bin' }));
    add('asset name outside the allow-list', 'invalid',
        encode({ ...index, assets: [{ ...shape.assets[0], name: 'evil.bin' }, ...shape.assets.slice(1)] }));
    add('extra field on an asset', 'invalid',
        encode({ ...index, assets: [{ ...shape.assets[0], url: 'https://example.com/evil.bin' }, ...shape.assets.slice(1)] }));
    add('missing asset', 'invalid', encode({ ...index, assets: shape.assets.slice(1) }));
    add('uppercase SHA-256', 'invalid',
        encode({ ...index, assets: [{ ...shape.assets[0], sha256: shape.assets[0].sha256.toUpperCase().replace(/./, 'A') }, ...shape.assets.slice(1)] }));
    add('non-numeric version', 'invalid', encode({ ...index, version: '9.8.7-beta' }));
    add('schema 2', 'invalid', encode({ ...index, schema: 2 }));
}

const fixture = {
    schema: 1,
    about: '三端共享的签名更新索引测试向量，见 docs/UPDATE-INDEX.md。由 Scripts/generate_update_index_vectors.mjs 生成，测试专用密钥，绝不用于正式发布。每端只接受本平台 platform 且 expect 为 valid 的向量，其余（含其他平台的有效索引）一律拒绝。',
    version,
    publicKey: { raw: key.raw, pem: key.pem },
    vectors,
};
const text = JSON.stringify(fixture, null, 2) + '\n';
if (process.argv.includes('--check')) {
    if ((await readFile(output, 'utf8')) !== text) throw new Error('update-index-vectors.json is stale; rerun the generator.');
    console.log('update-index vectors are up to date');
} else {
    await writeFile(output, text);
    console.log(`wrote ${vectors.length} vectors to ${path.relative(root, output)}`);
}
