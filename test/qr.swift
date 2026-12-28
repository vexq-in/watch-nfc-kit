// Reads every NNN.png in a folder with macOS's own QR reader and compares it with NNN.txt.
import Foundation
import Vision
let dir = CommandLine.arguments[1]; var good = 0, bad = 0
for f in try! FileManager.default.contentsOfDirectory(atPath: dir).sorted() where f.hasSuffix(".png") {
    let want = try! String(contentsOfFile: dir + "/" + f.replacingOccurrences(of: ".png", with: ".txt"), encoding: .utf8)
    let ask = VNDetectBarcodesRequest(); ask.symbologies = [.qr]
    try! VNImageRequestHandler(url: URL(fileURLWithPath: dir + "/" + f)).perform([ask])
    let got = ask.results?.first?.payloadStringValue
    if got == want { good += 1 } else { bad += 1; print("MISMATCH \(f): wanted \(want.prefix(50)) got \(String(describing: got).prefix(60))") }
}
print("QR codes read back correctly: \(good), wrong: \(bad)")
