import Foundation
import Testing
@testable import MathInterviewVocab

/// 三端共享签名更新索引向量，见 docs/UPDATE-INDEX.md：只接受本平台且签名有效的索引。
struct UpdateIndexVectorTests {
    private struct Fixture: Decodable {
        struct PublicKey: Decodable { let raw: String }
        struct Vector: Decodable {
            let name: String
            let platform: String
            let expect: String
            let index: String
            let signature: String
        }
        let version: String
        let publicKey: PublicKey
        let vectors: [Vector]
    }

    @Test func sharedVectorsAcceptOnlyValidMacIndexes() throws {
        let directory = try #require(Bundle(for: UpdateIndexVectorBundleMarker.self).resourceURL)
        let fixture = try JSONDecoder().decode(
            Fixture.self,
            from: Data(contentsOf: directory.appendingPathComponent("update-index-vectors.json"))
        )
        #expect(fixture.vectors.count >= 30)
        for vector in fixture.vectors {
            let data = try #require(Data(base64Encoded: vector.index))
            let signature = Data(vector.signature.utf8)
            if vector.platform == "macos-universal" && vector.expect == "valid" {
                let signed = try DesktopUpdatePolicy.verify(data, signature: signature, publicKey: fixture.publicKey.raw)
                #expect(signed.index.version == fixture.version, "\(vector.name)")
            } else {
                #expect(throws: (any Error).self, "\(vector.name)") {
                    try DesktopUpdatePolicy.verify(data, signature: signature, publicKey: fixture.publicKey.raw)
                }
            }
        }
    }
}

private final class UpdateIndexVectorBundleMarker: NSObject {}
