"""Reempaqueta el APK de Cinevault con un index.html nuevo y lo firma (APK Signature Scheme v2).

Uso: python3 repack.py APK_BASE INDEX_HTML KEYSTORE PASSWORD SALIDA [ruta/en/apk=archivo ...]
"""
import hashlib
import io
import struct
import subprocess
import sys
import zipfile

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.serialization import pkcs12

base, index_html, keystore, password, out = sys.argv[1:6]
extra = dict(a.split("=", 1) for a in sys.argv[6:])   # otros archivos a sustituir, p. ej. resources.arsc=...
CHUNK = 1 << 20
ALGO_RSA_PKCS1_SHA256 = 0x0103
V2_BLOCK_ID = 0x7109871A


def lp(b: bytes) -> bytes:
    return struct.pack("<I", len(b)) + b


# 1) ZIP sin firmar: mismas entradas y orden, con el index.html nuevo
new_index = open(index_html, "rb").read()
buf = io.BytesIO()
with zipfile.ZipFile(base) as zin, zipfile.ZipFile(buf, "w") as zout:
    for info in zin.infolist():
        if info.filename == "assets/index.html":
            data = new_index
        elif info.filename in extra:
            data = open(extra[info.filename], "rb").read()
        else:
            data = zin.read(info.filename)
        zi = zipfile.ZipInfo(info.filename, date_time=info.date_time)
        zi.compress_type = info.compress_type
        zi.external_attr = info.external_attr
        zi.create_system = info.create_system
        zout.writestr(zi, data)
unsigned = out + ".unsigned.apk"
aligned = out + ".aligned.apk"
open(unsigned, "wb").write(buf.getvalue())

# 2) zipalign (entradas sin comprimir alineadas a 4 bytes, p. ej. resources.arsc)
subprocess.run(["repro-apk", "zipalign", unsigned, aligned], check=True)
apk = open(aligned, "rb").read()

# 3) Localizar directorio central y EOCD
eocd_off = apk.rfind(b"PK\x05\x06")
assert eocd_off > 0, "EOCD no encontrado"
cd_size, cd_off = struct.unpack("<II", apk[eocd_off + 12:eocd_off + 20])
entries, cd, eocd = apk[:cd_off], apk[cd_off:cd_off + cd_size], apk[eocd_off:]
assert cd_off + cd_size == eocd_off


# 4) Resumen por bloques de 1 MiB (secciones 1, 3 y 4)
def chunks(b):
    return [b[i:i + CHUNK] for i in range(0, len(b), CHUNK)] or []


chunk_digests = []
for section in (entries, cd, eocd):
    for c in chunks(section):
        chunk_digests.append(hashlib.sha256(b"\xa5" + struct.pack("<I", len(c)) + c).digest())
top = hashlib.sha256(b"\x5a" + struct.pack("<I", len(chunk_digests)) + b"".join(chunk_digests)).digest()

# 5) Bloque de firma v2
key, cert, _ = pkcs12.load_key_and_certificates(open(keystore, "rb").read(), password.encode())
cert_der = cert.public_bytes(serialization.Encoding.DER)
pub_der = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)

digests = lp(lp(struct.pack("<I", ALGO_RSA_PKCS1_SHA256) + lp(top)))
certs = lp(lp(cert_der))
attrs = lp(b"")
signed_data = digests + certs + attrs
sig = key.sign(signed_data, padding.PKCS1v15(), hashes.SHA256())
signatures = lp(lp(struct.pack("<I", ALGO_RSA_PKCS1_SHA256) + lp(sig)))
signer = lp(lp(signed_data) + signatures + lp(pub_der))
v2_value = lp(signer)

pair = struct.pack("<Q", 4 + len(v2_value)) + struct.pack("<I", V2_BLOCK_ID) + v2_value
block_size = len(pair) + 8 + 16
block = struct.pack("<Q", block_size) + pair + struct.pack("<Q", block_size) + b"APK Sig Block 42"

# 6) Ensamblar: entradas + bloque de firma + directorio central + EOCD (con el offset corregido)
new_eocd = bytearray(eocd)
struct.pack_into("<I", new_eocd, 16, cd_off + len(block))
open(out, "wb").write(entries + block + cd + bytes(new_eocd))
print("APK firmado:", out, len(entries) + len(block) + len(cd) + len(new_eocd), "bytes")
