#!/usr/bin/env python3
"""주식 지수 위젯 앱 아이콘 생성 (레거시 PNG + 어댑티브 아이콘 전경 PNG)."""
import os
from PIL import Image, ImageDraw

BASE = os.path.join(os.path.dirname(__file__), "app", "src", "main", "res")
BG = (19, 26, 36, 255)          # #131A24
UP = (248, 113, 113, 255)       # #F87171
DOWN = (96, 165, 250, 255)      # #60A5FA
LIGHT = (226, 232, 240, 255)

LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FORE = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def draw_glyph(img, box):
    """box: (x0, y0, size) 안에 상승 꺾은선 + 점 3개를 그린다."""
    S = 8  # supersample
    size = box[2]
    layer = Image.new("RGBA", (size * S, size * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    w = max(1, int(size * S * 0.075))  # 선 두께

    def p(fx, fy):
        return (int(fx * size * S), int(fy * size * S))

    pts = [p(0.18, 0.70), p(0.40, 0.50), p(0.60, 0.60), p(0.82, 0.30)]
    d.line(pts[:3], fill=LIGHT, width=w, joint="curve")
    d.line(pts[2:], fill=UP, width=w, joint="curve")
    r = w * 1.15
    for i, (x, y) in enumerate(pts):
        fill = UP if i == len(pts) - 1 else LIGHT
        d.ellipse([x - r, y - r, x + r, y + r], fill=fill)
    # 하단 짧은 기준선
    d.line([p(0.18, 0.82), p(0.82, 0.82)], fill=DOWN, width=int(w * 0.55))

    layer = layer.resize((size, size), Image.LANCZOS)
    img.alpha_composite(layer, (box[0], box[1]))


def rounded_bg(size, radius_ratio=0.22):
    S = 8
    big = Image.new("RGBA", (size * S, size * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    d.rounded_rectangle([0, 0, size * S - 1, size * S - 1],
                        radius=int(size * S * radius_ratio), fill=BG)
    return big.resize((size, size), Image.LANCZOS)


def main():
    for bucket, px in LEGACY.items():
        img = rounded_bg(px)
        inner = int(px * 0.86)
        off = (px - inner) // 2
        draw_glyph(img, (off, off, inner))
        out_dir = os.path.join(BASE, f"mipmap-{bucket}")
        os.makedirs(out_dir, exist_ok=True)
        img.save(os.path.join(out_dir, "ic_launcher.png"))

    for bucket, px in FORE.items():
        img = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        # 어댑티브 아이콘 안전 영역(중앙 66/108)에 맞춰 축소
        inner = int(px * 0.58)
        off = (px - inner) // 2
        draw_glyph(img, (off, off, inner))
        out_dir = os.path.join(BASE, f"mipmap-{bucket}")
        os.makedirs(out_dir, exist_ok=True)
        img.save(os.path.join(out_dir, "ic_launcher_foreground.png"))

    print("아이콘 생성 완료")


if __name__ == "__main__":
    main()
