// swift-tools-version: 6.0
// Kern der iOS-App Slipper (früher QR-Zahlteil): Prüfung nach SIX, Erkennung, Zahlteil-PDF, Datenformat. Ohne UIKit, darum auf macOS testbar.
import PackageDescription

let package = Package(
    name: "QRZahlteilKern",
    defaultLocalization: "de",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "QRZahlteilKern", targets: ["QRZahlteilKern"])],
    targets: [
        .target(name: "QRZahlteilKern"),
        .testTarget(name: "QRZahlteilKernTests", dependencies: ["QRZahlteilKern"]),
    ]
)
