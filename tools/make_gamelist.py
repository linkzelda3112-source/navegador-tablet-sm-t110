#!/usr/bin/env python3
"""Genera app/src/main/assets/neogeo.tsv desde d_neogeo.cpp de FinalBurn Neo (nombres y CRC, sin datos de juegos)."""
import re, sys

src = open(sys.argv[1], errors='replace').read()
out = sys.argv[2]
src = re.sub(r'(?m)^\s*//.*$', '', src)
descs = {}
for name, body in re.findall(r'BurnRomInfo\s+(\w+)RomDesc\[\]\s*=\s*\{(.*?)\n\};', src, re.S):
    crcs = []
    for _, size, crc, flags in re.findall(r'\{\s*"([^"]*)",\s*(0x\w+|\d+),\s*(0x\w+),([^}]*)\}', body):
        if 'BRF_OPT' not in flags and 'BRF_NODUMP' not in flags and int(crc, 16):
            crcs.append('%08x' % int(crc, 16))
    descs[name] = crcs
alias = {}
for pick, desc in re.findall(r'STDROMPICKEXT\(\s*(\w+)\s*,\s*(\w+)\s*,', src):
    alias[pick] = desc
for pick in re.findall(r'STD_ROM_PICK\(\s*(\w+)\s*\)', src):
    alias.setdefault(pick, pick)
rows = {}
for body in re.findall(r'struct BurnDriverD?\s+BurnDrv\w+\s*=\s*\{(.*?)\n\};', src, re.S):
    head = re.search(r'^\s*"(\w+)",\s*(?:"(\w+)"|NULL),\s*(?:"(\w+)"|NULL),[^\n]*\n\s*"((?:[^"\\]|\\.)*?)\\0', body)
    info = re.search(r'(\w+)RomInfo\b', body)
    if not head or not info or 'BDF_BOARDROM' in body or 'BDF_GAME_WORKING' not in body:
        continue
    gid, parent, board, title = head.groups()
    crcs = descs.get(alias.get(info.group(1), info.group(1)))
    if board != 'neogeo' or not crcs or gid == 'neogeo' or gid.startswith('ng_'):
        continue
    title = title.replace('\\"', '"').replace("\\'", "'")
    rows[gid] = (gid, parent or '', title, ','.join(crcs))
with open(out, 'w') as f:
    for gid in sorted(rows):
        f.write('\t'.join(rows[gid]) + '\n')
print(len(rows), 'juegos')
