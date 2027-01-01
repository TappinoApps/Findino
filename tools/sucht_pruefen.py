"""Prüft assets/levels/sucht.json (Spiel «Fips sucht») und zeichnet die Trefferflächen auf die Bilder.

Aufruf: python3 tools/sucht_pruefen.py <Ausgabeordner> [Bild-Ids ...]
"""
import json
import os
import sys

from PIL import Image, ImageDraw, ImageFont

from fund_saetze import clip_id

ASSETS = 'app/src/main/assets/'
out, ids = sys.argv[1], sys.argv[2:]
os.makedirs(out, exist_ok=True)
clips = json.load(open(ASSETS + 'audio/clips.json', encoding='utf-8'))
font = ImageFont.load_default(20)
missing = set()
for p in json.load(open(ASSETS + 'levels/sucht.json', encoding='utf-8')):
    im = Image.open(ASSETS + p['img']).convert('RGB')
    assert im.size == (p['w'], p['h']), (p['id'], im.size)
    assert len(p['things']) >= 5, p['id']
    assert len({t['q'] for t in p['things']}) == len(p['things']), p['id']
    d = ImageDraw.Draw(im)
    for t in p['things']:
        if clip_id(t['q']) not in clips:
            missing.add(t['q'])
        for x0, y0, x1, y1 in t['at']:
            assert 0 <= x0 < x1 <= p['w'] and 0 <= y0 < y1 <= p['h'], (p['id'], t)
            d.rectangle((x0, y0, x1, y1), outline=(255, 0, 255), width=4)
            d.text((x0 + 4, y0 + 2), t['q'][4:-1], fill=(255, 255, 0), font=font, stroke_width=3, stroke_fill=(0, 0, 0))
    if not ids or p['id'] in ids:
        im.save(f"{out}/{p['id']}.jpg", quality=85)
print(len(missing), 'Sätze ohne Aufnahme')
for q in sorted(missing):
    print(' ', clip_id(q), q)
