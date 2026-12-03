#!/usr/bin/env python3
"""Writes a minimal APK whose v2 signing block holds the given certificate bytes."""
import io
import struct
import sys
import zipfile


def lp(data):
    return struct.pack("<I", len(data)) + data


out, cert = sys.argv[1], sys.argv[2].encode()
buf = io.BytesIO()
with zipfile.ZipFile(buf, "w") as z:
    z.writestr("AndroidManifest.xml", "fake")
apk = buf.getvalue()
eocd = apk.rfind(b"PK\x05\x06")
(central_dir,) = struct.unpack_from("<I", apk, eocd + 16)

signed_data = lp(b"") + lp(lp(cert)) + lp(b"")
signer = lp(signed_data) + lp(b"") + lp(b"")
value = lp(lp(signer))
pair = struct.pack("<QI", len(value) + 4, 0x7109871A) + value
size = len(pair) + 8 + 16
block = struct.pack("<Q", size) + pair + struct.pack("<Q", size) + b"APK Sig Block 42"

apk = apk[:central_dir] + block + apk[central_dir:]
eocd += len(block)
apk = apk[:eocd + 16] + struct.pack("<I", central_dir + len(block)) + apk[eocd + 20:]
with open(out, "wb") as f:
    f.write(apk)
