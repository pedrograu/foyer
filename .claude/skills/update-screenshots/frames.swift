import AVFoundation
import AppKit
// usage: swift frames.swift <video.mp4> <out-dir> <fps>   (AVFoundation: no ffmpeg needed)
let a = CommandLine.arguments
let asset = AVURLAsset(url: URL(fileURLWithPath: a[1]))
let out = a[2]; let fps = Double(a[3])!
let g = AVAssetImageGenerator(asset: asset)
g.appliesPreferredTrackTransform = true
g.requestedTimeToleranceBefore = .zero; g.requestedTimeToleranceAfter = .zero
let dur = CMTimeGetSeconds(asset.duration)
var i = 0; var t = 0.0
while t < dur {
  if let cg = try? g.copyCGImage(at: CMTime(seconds: t, preferredTimescale: 600), actualTime: nil) {
    let rep = NSBitmapImageRep(cgImage: cg)
    try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: String(format: "%@/f%04d.png", out, i)))
    i += 1
  }
  t += 1.0 / fps
}
print(i, dur)
