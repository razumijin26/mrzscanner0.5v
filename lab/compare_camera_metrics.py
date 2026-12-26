#!/usr/bin/env python3
"""Summarize one v0.4 session pair. No document payload or dependencies."""
import argparse,csv,statistics
from collections import defaultdict,Counter
p=argparse.ArgumentParser(description=__doc__)
p.add_argument('scanner_csv');p.add_argument('quality_csv');a=p.parse_args()
def read(path):
    with open(path,newline='',encoding='utf-8-sig') as f:
        d=csv.DictReader(f)
        if not {'camera','frame_id','frame_elapsed_ms'}.issubset(d.fieldnames or []):
            raise SystemExit('Expected v0.4 telemetry with frame IDs.')
        return list(d)
def key(r):return (r['camera'],r['frame_id'],r['frame_elapsed_ms'])
s,q=read(a.scanner_csv),read(a.quality_csv)
quality={key(r):r for r in q}
groups=defaultdict(list)
for r in s:groups[(r['camera'],r['engine'])].append(r)
print('Per-frame candidate telemetry (NOT exact-document accuracy)')
print('camera | engine | attempts | candidate frames | median [ms] | matched quality frames | median matched sharpness')
for (lens,engine),rows in sorted(groups.items()):
    hits=sum(r['candidate_found'].lower()=='true' for r in rows)
    match=[quality[key(r)] for r in rows if key(r) in quality]
    sharp=statistics.median(float(r['sharpness']) for r in match) if match else None
    print(f'{lens} | {engine} | {len(rows)} | {hits} | {statistics.median(float(r["elapsed_ms"]) for r in rows):.1f} | {len(match)} | '+(f'{sharp:.1f}' if sharp is not None else 'n/a'))
print('\nQuality samples by camera and focus mode:')
for (lens,focus),n in sorted(Counter((r['camera'],r['focus_mode']) for r in q).items()):
    print(f'{lens} | {focus} | {n}')
print('\nFrame IDs reset at activity restart; only join the two exports from the same session.')
