import SwiftUI

/// Animated particle ring around the power button, matching the Android
/// home screen: particles orbit slowly when idle and faster/brighter
/// while connecting or connected.
struct ParticleRing: View {
    var active: Bool
    var connecting: Bool
    var color: Color

    private let particleCount = 90

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
            Canvas { context, size in
                let center = CGPoint(x: size.width / 2, y: size.height / 2)
                let baseRadius = min(size.width, size.height) / 2 - 14
                let time = timeline.date.timeIntervalSinceReferenceDate
                let speed = connecting ? 0.55 : (active ? 0.30 : 0.08)
                for i in 0..<particleCount {
                    let fraction = Double(i) / Double(particleCount)
                    // Deterministic pseudo-random spread per particle.
                    let seed = Double((i * 2654435761) % 1000) / 1000.0
                    let angle = fraction * 2 * .pi + time * speed * (0.7 + seed * 0.6)
                    let wobble = sin(time * (0.8 + seed) + seed * 6.28) * (4 + seed * 7)
                    let radius = baseRadius + wobble
                    let point = CGPoint(
                        x: center.x + cos(angle) * radius,
                        y: center.y + sin(angle) * radius)
                    let dotSize = 1.5 + seed * (active || connecting ? 3.2 : 2.0)
                    let opacity = (active || connecting ? 0.45 : 0.22) + seed * 0.5
                    let rect = CGRect(x: point.x - dotSize / 2, y: point.y - dotSize / 2,
                                      width: dotSize, height: dotSize)
                    context.fill(Path(ellipseIn: rect),
                                 with: .color(color.opacity(opacity)))
                }
            }
        }
        .allowsHitTesting(false)
    }
}
