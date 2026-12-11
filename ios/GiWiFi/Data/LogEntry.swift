import Foundation

/// 一条认证记录。
struct LogEntry: Codable, Identifiable, Equatable {
    var time: TimeInterval
    var device: String
    var success: Bool
    var message: String

    var id: TimeInterval { time }

    init(time: TimeInterval, device: String, success: Bool, message: String) {
        self.time = time
        self.device = device
        self.success = success
        self.message = message
    }

    var date: Date { Date(timeIntervalSince1970: time / 1000) }
}
