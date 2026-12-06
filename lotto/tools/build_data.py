#!/usr/bin/env python3
"""로또명당 앱 데이터 만들기.

사용법:
  python3 build_data.py <내려받은폴더> <출력 data.js>

<내려받은폴더> 안에는
  all.json           : 1회~최근회 추첨결과 (smok95/lotto results/all.json)
  ws/<회차>.json      : 회차별 1등 배출점 (smok95/lotto winning-stores/<회차>.json)
이 있어야 한다. 출처: https://github.com/smok95/lotto
"""
import collections, glob, json, os, sys

src, out = sys.argv[1], sys.argv[2]

draws = json.load(open(os.path.join(src, 'all.json'), encoding='utf-8'))
draws.sort(key=lambda d: d['draw_no'])
# [회차, 날짜, n1..n6, 보너스, 1등 1인당 당첨금, 1등 인원]
D = []
for d in draws:
    div = (d.get('divisions') or [{}])[0]
    D.append([d['draw_no'], d['date'][:10], *sorted(d['numbers']), d['bonus_no'],
              div.get('prize', 0), div.get('winners', 0)])

REGION_FIX = {'전남광주': '광주'}
stores = {}
ws_max = 0
for f in glob.glob(os.path.join(src, 'ws', '*.json')):
    no = int(os.path.basename(f).split('.')[0])
    try:
        rows = json.load(open(f, encoding='utf-8'))
    except Exception:
        continue
    ws_max = max(ws_max, no)
    for s in rows:
        addr = ' '.join((s.get('address') or '').split())
        if not addr or 'dhlottery' in addr:
            continue  # 인터넷 판매는 매장이 아님
        st = stores.setdefault(addr, {'names': collections.Counter(), 'last': 0, 'name': '',
                                      'auto': 0, 'manual': 0, 'semi': 0, 'rounds': [],
                                      'lat': None, 'lng': None})
        st['names'][s['name'].strip()] += 1
        if no >= st['last']:
            st['last'] = no
            st['name'] = s['name'].strip()
        c = s.get('combination')
        st['auto' if c == '자동' else 'manual' if c == '수동' else 'semi'] += 1
        st['rounds'].append(no)
        if s.get('lat'):
            st['lat'], st['lng'] = round(s['lat'], 5), round(s['lng'], 5)

# 같은 가게인데 주소 표기만 바뀐 경우(지번→도로명 등) 합치기:
# 이름이 같고 좌표가 150m 안이면 한 가게로 본다.
import math
def norm_name(n):
    return ''.join(n.split()).replace('(주)', '')
def near(a, b):
    if a['lat'] is None or b['lat'] is None:
        return False
    dy = (a['lat'] - b['lat']) * 111000
    dx = (a['lng'] - b['lng']) * 111000 * math.cos(math.radians(a['lat']))
    return math.hypot(dx, dy) < 150
addrs = list(stores)
parent = {a: a for a in addrs}
def find(a):
    while parent[a] != a:
        parent[a] = parent[parent[a]]
        a = parent[a]
    return a
byname = collections.defaultdict(list)
for a in addrs:
    for nm in stores[a]['names']:
        byname[norm_name(nm)].append(a)
for nm, lst in byname.items():
    for i in range(len(lst)):
        for j in range(i + 1, len(lst)):
            if near(stores[lst[i]], stores[lst[j]]):
                parent[find(lst[i])] = find(lst[j])
groups = collections.defaultdict(list)
for a in addrs:
    groups[find(a)].append(a)

S = []
merged = 0
for members in groups.values():
    rounds = sorted(set(r for a in members for r in stores[a]['rounds']))
    wins = sum(len(stores[a]['rounds']) for a in members)  # 같은 회차 여러 장도 1등 건수로 셈
    if wins < 2:
        continue
    merged += len(members) > 1
    # 가장 최근에 1등 나온 주소/이름을 대표로
    rep = max(members, key=lambda a: stores[a]['last'])
    st = stores[rep]
    region = rep.split()[0]
    region = REGION_FIX.get(region, region)
    tot = lambda k: sum(stores[a][k] for a in members)
    lat = next((stores[a]['lat'] for a in [rep] + members if stores[a]['lat']), None)
    lng = next((stores[a]['lng'] for a in [rep] + members if stores[a]['lat']), None)
    S.append([st['name'], rep, region, wins, tot('auto'), tot('manual'), tot('semi'),
              lat, lng, rounds])
S.sort(key=lambda r: (-r[3], -max(r[9])))
print('merged groups', merged)

data = {'source': 'github.com/smok95/lotto (동행복권 공개 자료)',
        'drawsUpTo': D[-1][0], 'storesUpTo': ws_max, 'draws': D, 'stores': S}
with open(out, 'w', encoding='utf-8') as fp:
    fp.write('/* 자동 생성 파일: tools/build_data.py */\n')
    fp.write('window.LOTTO_DATA=')
    json.dump(data, fp, ensure_ascii=False, separators=(',', ':'))
    fp.write(';\n')
print('draws', len(D), 'stores(2회+)', len(S), 'stores up to', ws_max)
