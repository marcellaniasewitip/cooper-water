import Foundation

/// Where `avatarUrl` paths (e.g. /api/v1/avatars/<id>?v=…) are loaded from; set by APIClient.
public enum AvatarConfig {
    public static var baseURL: URL?

    public static func url(_ path: String?) -> URL? {
        guard let path, !path.isEmpty else { return nil }
        if path.hasPrefix("http://") || path.hasPrefix("https://") { return URL(string: path) }
        guard let base = baseURL else { return nil }
        return URL(string: path, relativeTo: base)?.absoluteURL
    }
}

public func initials(_ name: String?) -> String {
    let parts = (name ?? "").split(whereSeparator: { $0.isWhitespace }).prefix(2)
    let s = parts.compactMap { $0.first.map { String($0).uppercased() } }.joined()
    return s.isEmpty ? "?" : s
}

#if canImport(UIKit)
import PhotosUI
import SwiftUI
import UIKit

/// Round profile picture; shows the initials (e.g. "MA") while it loads or when there is none.
public struct AvatarView: View {
    let url: String?
    let name: String?
    let size: CGFloat
    let background: Color
    let foreground: Color

    public init(url: String?, name: String?, size: CGFloat = 40, background: Color = .cwBlue, foreground: Color = .white) {
        self.url = url
        self.name = name
        self.size = size
        self.background = background
        self.foreground = foreground
    }

    public var body: some View {
        ZStack {
            Circle().fill(background)
            if let u = AvatarConfig.url(url) {
                AsyncImage(url: u) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else {
                        initialsText
                    }
                }
            } else {
                initialsText
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .accessibilityLabel(name ?? "Profile picture")
    }

    private var initialsText: some View {
        Text(initials(name)).font(.system(size: size * 0.38, weight: .semibold)).foregroundColor(foreground)
    }
}

/// Picker for a profile picture from the photo library; hands back a shrunk JPEG (max 640 px).
public struct ProfilePhotoPicker<Label: View>: View {
    @State private var item: PhotosPickerItem?
    let onPicked: (Data) -> Void
    let label: () -> Label

    public init(onPicked: @escaping (Data) -> Void, @ViewBuilder label: @escaping () -> Label) {
        self.onPicked = onPicked
        self.label = label
    }

    public var body: some View {
        PhotosPicker(selection: $item, matching: .images, photoLibrary: .shared()) { label() }
            .onChange(of: item) { picked in
                guard let picked else { return }
                Task {
                    if let data = try? await picked.loadTransferable(type: Data.self), let jpeg = ProfilePhoto.jpeg(from: data) {
                        await MainActor.run { onPicked(jpeg) }
                    }
                    await MainActor.run { item = nil }
                }
            }
    }
}

public enum ProfilePhoto {
    /// Shrinks any picture to at most `maxSide` px and encodes it as JPEG.
    public static func jpeg(from data: Data, maxSide: CGFloat = 640) -> Data? {
        guard let image = UIImage(data: data) else { return nil }
        let scale = min(1, maxSide / max(image.size.width, image.size.height))
        let size = CGSize(width: max(1, image.size.width * scale), height: max(1, image.size.height * scale))
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        let resized = UIGraphicsImageRenderer(size: size, format: format).image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
        return resized.jpegData(compressionQuality: 0.85)
    }
}
#endif
