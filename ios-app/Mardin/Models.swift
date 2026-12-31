import Foundation

struct ServerEntry: Identifiable, Hashable {
    let countryCode: String
    let countryLabel: String
    let `protocol`: String
    let host: String
    let port: Int
    let raw: String
    let premium: Bool
    var id: String { raw }
}

struct CountryGroup: Identifiable, Hashable {
    let code: String
    let label: String
    let servers: [ServerEntry]
    var id: String { code }
    var premium: Bool { servers.contains { $0.premium } }
    var flag: String { flagEmoji(code) }
}

func flagEmoji(_ code: String) -> String {
    guard code.count == 2 else { return "" }
    var result = ""
    for scalar in code.uppercased().unicodeScalars {
        guard ("A"..."Z").contains(Character(scalar)) else { return "" }
        result.unicodeScalars.append(UnicodeScalar(0x1F1E6 + scalar.value - 65)!)
    }
    return result
}

/// Extract ISO code from a flag emoji in text, or nil.
func codeFromFlag(_ text: String) -> String? {
    let scalars = Array(text.unicodeScalars)
    guard scalars.count > 1 else { return nil }
    for i in 0..<(scalars.count - 1) {
        let a = scalars[i].value, b = scalars[i + 1].value
        if (0x1F1E6...0x1F1FF).contains(a), (0x1F1E6...0x1F1FF).contains(b) {
            return String(UnicodeScalar(65 + a - 0x1F1E6)!) + String(UnicodeScalar(65 + b - 0x1F1E6)!)
        }
    }
    return nil
}

func codeFromName(_ text: String) -> String? {
    let lower = text.lowercased()
    for (code, names) in countryNames {
        if lower.contains(names.fa.lowercased())
            || lower.contains(names.en.lowercased())
            || lower.contains(names.ru.lowercased()) {
            return code
        }
    }
    return nil
}

func countryName(_ code: String, lang: Lang, fallback: String = "") -> String {
    guard let names = countryNames[code.uppercased()] else {
        return fallback.isEmpty ? code : fallback
    }
    switch lang {
    case .fa: return names.fa
    case .en: return names.en
    case .ru: return names.ru
    }
}
