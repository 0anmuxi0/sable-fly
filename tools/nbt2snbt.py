import gzip, struct, os, io, json

# 26.x stores gametest structures as "packed" SNBT:
#   palette: [ "minecraft:stone", "minecraft:lever{face:ceiling,facing:north,powered:false}" ]
#   data:    [ { pos: [x,y,z], state: "minecraft:stone" } ]
# NbtUtils.snbtToStructure() unpacks this before StructureTemplate.load(); feeding it the old
# { palette: [{Name:...}], blocks: [{pos,state:int}] } form silently yields an all-air template.
TARGET_DATA_VERSION = int(os.environ.get('TARGET_DATA_VERSION', '4790'))

def read_tag(f, t):
    if t == 1: return struct.unpack('>b', f.read(1))[0]
    if t == 2: return struct.unpack('>h', f.read(2))[0]
    if t == 3: return struct.unpack('>i', f.read(4))[0]
    if t == 4: return struct.unpack('>q', f.read(8))[0]
    if t == 5: return struct.unpack('>f', f.read(4))[0]
    if t == 6: return struct.unpack('>d', f.read(8))[0]
    if t == 7:
        n = struct.unpack('>i', f.read(4))[0]; return ('BA', list(f.read(n)))
    if t == 8:
        n = struct.unpack('>H', f.read(2))[0]; return f.read(n).decode('utf-8', 'replace')
    if t == 9:
        it = f.read(1)[0]; n = struct.unpack('>i', f.read(4))[0]
        return ('L', it, [read_tag(f, it) for _ in range(n)])
    if t == 10:
        out = {}
        while True:
            tt = f.read(1)[0]
            if tt == 0: break
            n = struct.unpack('>H', f.read(2))[0]; name = f.read(n).decode('utf-8', 'replace')
            out[name] = read_tag(f, tt)
        return out
    if t == 11:
        n = struct.unpack('>i', f.read(4))[0]; return ('IA', list(struct.unpack('>%di' % n, f.read(4*n))))
    if t == 12:
        n = struct.unpack('>i', f.read(4))[0]; return ('LA', list(struct.unpack('>%dq' % n, f.read(8*n))))
    raise ValueError('tag %d' % t)

def load(path):
    data = open(path, 'rb').read()
    if data[:2] == b'\x1f\x8b': data = gzip.decompress(data)
    f = io.BytesIO(data)
    t = f.read(1)[0]
    n = struct.unpack('>H', f.read(2))[0]; f.read(n)
    return read_tag(f, t)

def block_state_string(compound):
    name = compound['Name']
    props = compound.get('Properties')
    if not props:
        return name
    parts = ','.join(f'{k}:{props[k]}' for k in sorted(props))
    return f'{name}{{{parts}}}'

def snbt(v):
    if isinstance(v, str):
        return '"' + v.replace('\\', '\\\\').replace('"', '\\"') + '"'
    if isinstance(v, int): return str(v)
    if isinstance(v, float):
        if v == int(v) and abs(v) < 1e15: return str(int(v)) + '.0d'
        return repr(v) + 'd'
    if isinstance(v, dict):
        if not v: return '{}'
        return '{' + ','.join(k + ':' + snbt(x) for k, x in v.items()) + '}'
    if isinstance(v, tuple):
        kind = v[0]
        if kind == 'L':
            it, items = v[1], v[2]
            return '[' + ','.join(snbt(x) for x in items) + ']'
        if kind == 'BA': return '[B;' + ','.join(str(x) + 'b' for x in v[1]) + ']'
        if kind == 'IA': return '[I;' + ','.join(str(x) for x in v[1]) + ']'
        if kind == 'LA': return '[L;' + ','.join(str(x) + 'L' for x in v[1]) + ']'
    raise ValueError(repr(v)[:80])

src_dir = r'C:\Users\_anmuxi_\Desktop\Sable-Fly\reference\sable\common\src\main\resources\data\sable\structure'
dst_dir = r'C:\Users\_anmuxi_\Desktop\Sable-Fly\src\gametest\resources\data\sable-gametest\gametest\structure'
os.makedirs(dst_dir, exist_ok=True)

for fn in sorted(os.listdir(src_dir)):
    if not fn.endswith('.nbt'): continue
    root = load(os.path.join(src_dir, fn))
    name = fn[len('assemblytest.'):-4] if fn.startswith('assemblytest.') else fn[len('physicstest.'):-4] if fn.startswith('physicstest.') else fn[:-4]

    palette_compounds = root['palette'][2]
    palette_strings = [block_state_string(c) for c in palette_compounds]
    data = []
    for b in root.get('blocks', ('L', 10, []))[2]:
        idx = b['state']
        data.append({'pos': b['pos'], 'state': palette_strings[idx]})
    out = {
        'DataVersion': TARGET_DATA_VERSION,
        'size': root['size'],
        'palette': ('L', 8, palette_strings),
        'data': ('L', 10, data),
        'entities': root.get('entities', ('L', 10, [])),
    }
    with open(os.path.join(dst_dir, name + '.snbt'), 'w', encoding='utf-8') as fh:
        fh.write(snbt(out))
    print('wrote', name + '.snbt', len(data), 'blocks')
