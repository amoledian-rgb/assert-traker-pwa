#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""써니투자 v104 — 새 봄꽃 써니(`ㅅ`) 아이콘 세트를 원본 한 장에서 만든다.

  원본: ../../downloads/sunny-invest-icon-base.png (1024x1024)
  산출: icon-512.png · icon-192.png · icon-180.png · apple-touch-icon.png · favicon.png
        · icon-maskable-512.png (가운데 안전영역 80% 원 안에 그림이 들어가게 여백 구성)
        · tools/app_icon_data.uri (HTML/CSS 안에 넣는 작은 아이콘 webp data URI — 384px q82)

  python3 tools/make_icons_v104.py
"""
import base64
import io
import os

from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
DST = os.path.dirname(HERE)
ROOT = os.path.abspath(os.path.join(DST, '..', '..'))
SRC = os.path.join(ROOT, 'downloads', 'sunny-invest-icon-base.png')

BASE = Image.open(SRC).convert('RGB')


def save_png(im, name, size):
    im.resize((size, size), Image.LANCZOS).save(os.path.join(DST, name), optimize=True)
    print('wrote', name, size)


def make_maskable(size=512):
    """가운데 80% 원(반지름 0.4*size) 안에 `ㅅ` 캐릭터가 들어오도록 원본을 92%로 줄여 중앙에 두고,
    남는 가장자리는 원본을 흐리게 확장한 같은 파스텔 배경으로 채운다. 네 모서리 꽃은 가장자리 장식으로 남는다."""
    # 바탕: 원본을 size 로 키워 크게 흐리게 → 매끈한 파스텔 그라데이션
    bg = BASE.resize((size, size), Image.LANCZOS).filter(ImageFilter.GaussianBlur(radius=size * 0.055))
    fg_s = int(round(size * 0.92))
    fg = BASE.resize((fg_s, fg_s), Image.LANCZOS)
    # 페더 알파: 둥근 사각형 안쪽은 255, 가장자리로 갈수록 0
    mask = Image.new('L', (fg_s, fg_s), 0)
    d = ImageDraw.Draw(mask)
    inset = int(fg_s * 0.055)
    d.rounded_rectangle([inset, inset, fg_s - inset, fg_s - inset], radius=int(fg_s * 0.20), fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(radius=fg_s * 0.05))
    off = (size - fg_s) // 2
    out = bg.copy()
    out.paste(fg, (off, off), mask)
    return out


def main():
    # 일반 아이콘 (정사각 가득 채움) — iOS apple-touch-icon 도 같은 그림
    save_png(BASE, 'icon-512.png', 512)
    save_png(BASE, 'icon-192.png', 192)
    save_png(BASE, 'icon-180.png', 180)
    save_png(BASE, 'apple-touch-icon.png', 180)
    save_png(BASE, 'favicon.png', 64)

    mk = make_maskable(512)
    mk.save(os.path.join(DST, 'icon-maskable-512.png'), optimize=True)
    print('wrote', 'icon-maskable-512.png', 512)

    # HTML/CSS 안에 넣는 작은 아이콘(스플래시·PC 사이드바·스플래시 이름 칩) — 384px webp
    buf = io.BytesIO()
    BASE.resize((384, 384), Image.LANCZOS).save(buf, 'WEBP', quality=82, method=6)
    uri = 'data:image/webp;base64,' + base64.b64encode(buf.getvalue()).decode('ascii')
    with open(os.path.join(HERE, 'app_icon_data.uri'), 'w', encoding='utf-8') as f:
        f.write(uri)
    print('wrote tools/app_icon_data.uri', len(uri), 'chars')


if __name__ == '__main__':
    main()
