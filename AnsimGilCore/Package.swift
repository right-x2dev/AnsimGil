// swift-tools-version: 5.9
import PackageDescription

// 안심길의 화면과 무관한 계산·규칙 모음. Mac에서 `swift test`로 바로 시험한다.
let package = Package(
    name: "AnsimGilCore",
    defaultLocalization: "ko",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "AnsimGilCore", targets: ["AnsimGilCore"]),
    ],
    targets: [
        .target(name: "AnsimGilCore"),
        .testTarget(name: "AnsimGilCoreTests", dependencies: ["AnsimGilCore"]),
    ]
)
