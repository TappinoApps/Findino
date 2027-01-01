"""Schreibt tools/fund_saetze.json: alle Unterschied-Texte der gemalten Suchbilder und alle Fragen von «Fips sucht» mit ihrer Aufnahme-Id.

Die Id ist "d_" + FNV-1a-Hash (32 Bit, hex) des Texts, genau wie Rules.diffClip in der App.
Die Aufnahmen liegen als app/src/main/assets/audio/d/<hash>.mp3 und stehen in clips.json.
"""
import json

def clip_id(text):
    h = 0x811c9dc5
    for b in text.encode('utf-8'):
        h ^= b
        h = (h * 0x01000193) & 0xffffffff
    return 'd_%08x' % h

def main():
    out = {}
    for lv in json.load(open('app/src/main/assets/levels/levels.json', encoding='utf-8')):
        for d in lv['diffs']:
            t = d.get('text')
            if t:
                out[clip_id(t)] = t
    # Die Fragen des Spiels «Fips sucht».
    for p in json.load(open('app/src/main/assets/levels/sucht.json', encoding='utf-8')):
        for t in p['things']:
            out[clip_id(t['q'])] = t['q']
    json.dump(out, open('tools/fund_saetze.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(len(out), 'Sätze')

if __name__ == '__main__':
    main()
