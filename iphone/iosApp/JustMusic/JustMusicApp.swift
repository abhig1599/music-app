import SwiftUI
import Shared

/// All screens and the sound live in ../shared (Kotlin). This only opens them.
@main
struct JustMusicApp: App {
    @Environment(\.scenePhase) private var phase

    init() {
        #if DEBUG
        if let kind = ProcessInfo.processInfo.environment["JM_CHECK"] { Check.run(own: kind == "own") }
        #endif
    }

    var body: some Scene {
        WindowGroup { Screen().ignoresSafeArea() }
            .onChange(of: phase) { _, now in if now == .active { JustMusic.shared.back() } }
    }
}

private struct Screen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { JustMusic.shared.screen() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

#if DEBUG
/// For the test on GitHub: plays by itself and writes down, every second, where the song is and whether the app is on screen.
private enum Check {
    static func run(own: Bool) {
        let file = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("check.txt")
        try? "".write(to: file, atomically: true, encoding: .utf8)
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) { own ? JustMusic.shared.checkOwn() : JustMusic.shared.check() }
        Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in
            let place = UIApplication.shared.applicationState == .background ? "background" : "screen"
            if let h = try? FileHandle(forWritingTo: file) { h.seekToEndOfFile(); h.write("\(place) \(JustMusic.shared.report())\n".data(using: .utf8)!); try? h.close() }
        }
    }
}
#endif
