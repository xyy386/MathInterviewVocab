import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { verifyUpdateIndex } from '../src/main/update-routes';

// 三端共享签名更新索引向量，见 docs/UPDATE-INDEX.md：只接受本平台且签名有效的索引。
const fixture = JSON.parse(readFileSync(new URL('../../Tests/Fixtures/update-index-vectors.json', import.meta.url), 'utf8')) as {
    version: string; publicKey: { pem: string };
    vectors: { name: string; platform: string; expect: 'valid' | 'invalid'; index: string; signature: string }[];
};

for (const vector of fixture.vectors) {
    const accept = vector.platform === 'windows-x64' && vector.expect === 'valid';
    test(`update-index vector: ${vector.name} → ${accept ? 'accept' : 'reject'}`, () => {
        const verify = () => verifyUpdateIndex(Buffer.from(vector.index, 'base64'), Buffer.from(vector.signature), fixture.publicKey.pem);
        if (accept) assert.equal(verify().index.version, fixture.version);
        else assert.throws(verify);
    });
}
