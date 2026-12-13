# Remove MethodParameters attributes (JDK 21 javac emits nameless entries that old d8 rejects).
import struct, sys
def strip(path):
    d = open(path, 'rb').read(); i = 10
    n = struct.unpack('>H', d[8:10])[0]; cp = [None]*n; k = 1
    while k < n:
        t = d[i]
        if t == 1:
            l = struct.unpack('>H', d[i+1:i+3])[0]; cp[k] = d[i+3:i+3+l]; i += 3+l
        elif t in (3,4): i += 5
        elif t in (5,6): i += 9; k += 1
        elif t in (7,8,16,19,20): i += 3
        elif t in (9,10,11,12,17,18): i += 5
        elif t == 15: i += 4
        else: raise ValueError(t)
        k += 1
    out = bytearray(d[:i]); i += 6; out += d[i-6:i]  # access, this, super
    ic = struct.unpack('>H', d[i:i+2])[0]; out += d[i:i+2+2*ic]; i += 2+2*ic
    def members(i, drop):
        nonlocal out
        c = struct.unpack('>H', d[i:i+2])[0]; out += d[i:i+2]; i += 2
        for _ in range(c):
            out += d[i:i+6]; i += 6
            i = attrs(i, drop)
        return i
    def attrs(i, drop):
        nonlocal out
        c = struct.unpack('>H', d[i:i+2])[0]; i += 2; keep = []
        for _ in range(c):
            ni, l = struct.unpack('>HI', d[i:i+6])
            if not (drop and cp[ni] == b'MethodParameters'): keep.append(d[i:i+6+l])
            i += 6+l
        out += struct.pack('>H', len(keep)) + b''.join(keep)
        return i
    i = members(i, False); i = members(i, True); i = attrs(i, False)
    assert i == len(d)
    open(path, 'wb').write(bytes(out))
for p in sys.argv[1:]: strip(p)
