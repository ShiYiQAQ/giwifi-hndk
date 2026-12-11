#!/usr/bin/env python3
"""在没有任何图像库的环境里生成 Android 启动图标（PNG）。

圆形/圆角矩形底色 + 白色 WiFi 弧线；同时输出 adaptive icon 的前景层。
用 2x 超采样做抗锯齿，PNG 由 zlib 直接写出。
"""
import math
import os
import struct
import zlib

TOP = (26, 123, 255)
BOTTOM = (6, 79, 216)
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                   '..', 'android', 'app', 'src', 'main', 'res')

DENSITIES = {
    'mipmap-mdpi': 48,
    'mipmap-hdpi': 72,
    'mipmap-xhdpi': 96,
    'mipmap-xxhdpi': 144,
    'mipmap-xxxhdpi': 192,
}
FOREGROUND = {
    'mipmap-mdpi': 108,
    'mipmap-hdpi': 162,
    'mipmap-xhdpi': 216,
    'mipmap-xxhdpi': 324,
    'mipmap-xxxhdpi': 432,
}

SS = 2  # 超采样倍数


def write_png(path, size, pixels):
    raw = bytearray()
    stride = size * 4
    for y in range(size):
        raw.append(0)
        raw.extend(pixels[y * stride:(y + 1) * stride])

    def chunk(tag, data):
        out = struct.pack('>I', len(data)) + tag + data
        return out + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)

    header = struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0)
    png = (b'\x89PNG\r\n\x1a\n'
           + chunk(b'IHDR', header)
           + chunk(b'IDAT', zlib.compress(bytes(raw), 9))
           + chunk(b'IEND', b''))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(png)


def rounded_square(u, v, radius):
    """点 (u,v)（单位坐标）是否落在圆角方块内。"""
    r = radius
    cx = min(max(u, r), 1.0 - r)
    cy = min(max(v, r), 1.0 - r)
    dx = u - cx
    dy = v - cy
    return dx * dx + dy * dy <= r * r + 1e-9


def in_circle(u, v):
    dx = u - 0.5
    dy = v - 0.5
    return dx * dx + dy * dy <= 0.25


def glyph_coverage(u, v, scale, center_y=0.5):
    """白色 WiFi：三段上弧 + 圆点。返回是否被覆盖。"""
    x = (u - 0.5) / scale + 0.5
    y = (v - center_y) / scale + 0.5
    if not (0.0 <= x <= 1.0 and 0.0 <= y <= 1.0):
        return False

    cx, cy = 0.5, 0.74
    dx = x - cx
    dy = y - cy
    dist = math.hypot(dx, dy)

    if dist <= 0.058:  # 圆点
        return True
    for radius in (0.175, 0.335, 0.495):
        if -dy < 0.36 * radius:
            continue
        if abs(dist - radius) <= 0.041:
            return True
    return False


def render(size, shape, glyph_scale=0.0):
    pixels = bytearray(size * size * 4)
    inv = 1.0 / size
    for y in range(size):
        for x in range(size):
            r = g = b = a = 0.0
            for sy in range(SS):
                for sx in range(SS):
                    u = (x + (sx + 0.5) / SS) * inv
                    v = (y + (sy + 0.5) / SS) * inv
                    inside = in_circle(u, v) if shape == 'circle' else rounded_square(u, v, 0.225)
                    if not inside:
                        continue
                    t = v
                    col = (TOP[0] + (BOTTOM[0] - TOP[0]) * t,
                           TOP[1] + (BOTTOM[1] - TOP[1]) * t,
                           TOP[2] + (BOTTOM[2] - TOP[2]) * t)
                    if glyph_scale > 0 and glyph_coverage(u, v, glyph_scale):
                        col = (255, 255, 255)
                    r += col[0]
                    g += col[1]
                    b += col[2]
                    a += 255.0
            total = SS * SS
            alpha = a / total
            if alpha <= 0:
                continue
            weight = a / 255.0
            i = (y * size + x) * 4
            pixels[i] = int(r / weight + 0.5)
            pixels[i + 1] = int(g / weight + 0.5)
            pixels[i + 2] = int(b / weight + 0.5)
            pixels[i + 3] = int(alpha + 0.5)
    return pixels


def render_foreground(size):
    """透明底 + 居中白色字形（避让 adaptive icon 的安全区）。"""
    pixels = bytearray(size * size * 4)
    inv = 1.0 / size
    for y in range(size):
        for x in range(size):
            covered = 0
            for sy in range(SS):
                for sx in range(SS):
                    u = (x + (sx + 0.5) / SS) * inv
                    v = (y + (sy + 0.5) / SS) * inv
                    if glyph_coverage(u, v, 0.62):
                        covered += 1
            if covered == 0:
                continue
            i = (y * size + x) * 4
            pixels[i] = 255
            pixels[i + 1] = 255
            pixels[i + 2] = 255
            pixels[i + 3] = int(255.0 * covered / (SS * SS) + 0.5)
    return pixels


def main():
    for folder, size in DENSITIES.items():
        write_png(os.path.join(RES, folder, 'ic_launcher.png'), size,
                  render(size, 'square', 0.62))
        write_png(os.path.join(RES, folder, 'ic_launcher_round.png'), size,
                  render(size, 'circle', 0.60))
        print(folder, size, 'done')
    for folder, size in FOREGROUND.items():
        write_png(os.path.join(RES, folder, 'ic_launcher_foreground.png'), size,
                  render_foreground(size))
        print(folder, size, 'foreground done')


if __name__ == '__main__':
    main()
