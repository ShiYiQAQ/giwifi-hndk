#!/usr/bin/env python3
"""生成 iOS 启动图标（1024x1024，无圆角，由系统遮罩裁切）。

复用 Android 图标的 WiFi 字形绘制，底色改为满版渐变，避免 iOS 二次圆角出现白边。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_icons import write_png, glyph_coverage, TOP, BOTTOM, SS

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                   '..', 'ios', 'GiWiFi', 'Assets.xcassets', 'AppIcon.appiconset',
                   'icon-1024.png')


def render_ios(size=1024):
    pixels = bytearray(size * size * 4)
    inv = 1.0 / size
    for y in range(size):
        for x in range(size):
            r = g = b = 0.0
            for sy in range(SS):
                for sx in range(SS):
                    u = (x + (sx + 0.5) / SS) * inv
                    v = (y + (sy + 0.5) / SS) * inv
                    t = v
                    col = (TOP[0] + (BOTTOM[0] - TOP[0]) * t,
                           TOP[1] + (BOTTOM[1] - TOP[1]) * t,
                           TOP[2] + (BOTTOM[2] - TOP[2]) * t)
                    if glyph_coverage(u, v, 0.58, center_y=0.5):
                        col = (255, 255, 255)
                    r += col[0]
                    g += col[1]
                    b += col[2]
            total = SS * SS
            i = (y * size + x) * 4
            pixels[i] = int(r / total + 0.5)
            pixels[i + 1] = int(g / total + 0.5)
            pixels[i + 2] = int(b / total + 0.5)
            pixels[i + 3] = 255
    return pixels


if __name__ == '__main__':
    write_png(OUT, 1024, render_ios(1024))
    print('ios icon ->', os.path.normpath(OUT))
