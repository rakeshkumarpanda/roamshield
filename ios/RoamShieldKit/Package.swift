// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "RoamShieldKit",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "RoamShieldKit", targets: ["RoamShieldKit"]),
    ],
    targets: [
        .target(name: "RoamShieldKit"),
        .testTarget(name: "RoamShieldKitTests", dependencies: ["RoamShieldKit"]),
    ]
)
