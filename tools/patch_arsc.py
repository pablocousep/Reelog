"""Añade android:windowTranslucentStatus=true al estilo AppTheme de resources.arsc.

La app se dibuja entonces también bajo la barra de estado (pantalla completa por arriba).
Uso: python3 patch_arsc.py ENTRADA SALIDA
"""
import struct
import sys

ATTR_TRANSLUCENT_STATUS = 0x010103EF   # android:windowTranslucentStatus
TYPE_INT_BOOLEAN, TRUE = 0x12, 0xFFFFFFFF

src, dst = sys.argv[1], sys.argv[2]
b = bytearray(open(src, "rb").read())


def chunk(off):
    t, hs, size = struct.unpack_from("<HHI", b, off)
    return t, hs, size


# Tabla -> paquete -> tipo "style"
t, hs, table_size = chunk(0)
assert t == 0x0002
off = hs
pkg_off = None
while off < len(b):
    t, chs, size = chunk(off)
    if t == 0x0200:
        pkg_off = off
        break
    off += size
assert pkg_off is not None
_, pkg_hs, pkg_size = chunk(pkg_off)

off = pkg_off + pkg_hs
type_off = None
while off < pkg_off + pkg_size:
    t, chs, size = chunk(off)
    if t == 0x0201 and b[off + 8] == 0x02:          # ResTable_type con id 2 (style)
        type_off = off
        break
    off += size
assert type_off is not None, "tipo style no encontrado"
_, type_hs, type_size = chunk(type_off)
entry_count, entries_start = struct.unpack_from("<II", b, type_off + 12)
assert entry_count == 1, entry_count
entry_rel = struct.unpack_from("<I", b, type_off + type_hs)[0]
entry_off = type_off + entries_start + entry_rel

esize, eflags, key, parent, count = struct.unpack_from("<HHIII", b, entry_off)
assert esize == 16 and eflags & 1, "no es una entrada compleja (estilo)"
maps_off = entry_off + 16
names = [struct.unpack_from("<I", b, maps_off + i * 12)[0] for i in range(count)]
assert ATTR_TRANSLUCENT_STATUS not in names, "ya estaba añadido"
assert names == sorted(names)

# Insertar manteniendo el orden por id de atributo
pos = sum(1 for n in names if n < ATTR_TRANSLUCENT_STATUS)
ins = maps_off + pos * 12
new_map = struct.pack("<IHBBI", ATTR_TRANSLUCENT_STATUS, 8, 0, TYPE_INT_BOOLEAN, TRUE)
b[ins:ins] = new_map

# Actualizar el recuento y los tamaños de los bloques que contienen la entrada
struct.pack_into("<I", b, entry_off + 12, count + 1)
for chunk_off in (type_off, pkg_off, 0):
    struct.pack_into("<I", b, chunk_off + 4, struct.unpack_from("<I", b, chunk_off + 4)[0] + 12)

open(dst, "wb").write(b)
print(f"resources.arsc: {len(b) - 12} -> {len(b)} bytes; atributos del tema: {count} -> {count + 1}")
