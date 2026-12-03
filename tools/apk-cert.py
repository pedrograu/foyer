#!/usr/bin/env python3
"""Prints the SHA-256 of the certificate that signed an APK (v2 or v3 signature scheme).

Needs only the Python standard library, so users don't need the Android SDK or a JDK. It reads
the certificate without checking the signature: Android checks that when it installs the APK.

    python3 -I tools/apk-cert.py foyer.apk
"""
import hashlib
import struct
import sys

V2_ID = 0x7109871A
V3_ID = 0xF05368C0
MAGIC = b"APK Sig Block 42"


class NotSigned(Exception):
    pass


def length_prefixed(data, offset):
    (size,) = struct.unpack_from("<I", data, offset)
    start = offset + 4
    if start + size > len(data):
        raise NotSigned("truncated signing block")
    return data[start:start + size], start + size


def sequence(data):
    items, offset = [], 0
    while offset < len(data):
        item, offset = length_prefixed(data, offset)
        items.append(item)
    return items


def signing_blocks(apk):
    eocd = apk.rfind(b"PK\x05\x06", max(0, len(apk) - 65557))
    if eocd < 0:
        raise NotSigned("not a zip file")
    (central_dir,) = struct.unpack_from("<I", apk, eocd + 16)
    if central_dir < 32 or apk[central_dir - 16:central_dir] != MAGIC:
        raise NotSigned("no APK signing block")
    (size,) = struct.unpack_from("<Q", apk, central_dir - 24)
    start = central_dir - size - 8
    if start < 0:
        raise NotSigned("bad signing block size")
    pairs, offset, end = {}, start + 8, central_dir - 24
    while offset < end:
        (pair_len,) = struct.unpack_from("<Q", apk, offset)
        (pair_id,) = struct.unpack_from("<I", apk, offset + 8)
        pairs[pair_id] = apk[offset + 12:offset + 8 + pair_len]
        offset += 8 + pair_len
    return pairs


def certificate_digests(apk):
    pairs = signing_blocks(apk)
    block = pairs.get(V3_ID) or pairs.get(V2_ID)
    if block is None:
        raise NotSigned("no v2 or v3 signature")
    signers, _ = length_prefixed(block, 0)
    digests = []
    for signer in sequence(signers):
        signed_data, _ = length_prefixed(signer, 0)
        _, after_digests = length_prefixed(signed_data, 0)
        certificates, _ = length_prefixed(signed_data, after_digests)
        first = sequence(certificates)[0]
        digests.append(hashlib.sha256(first).hexdigest())
    return digests


def main():
    if len(sys.argv) != 2:
        sys.exit("usage: apk-cert.py <apk>")
    with open(sys.argv[1], "rb") as f:
        apk = f.read()
    try:
        digests = certificate_digests(apk)
    except (NotSigned, struct.error, IndexError) as e:
        sys.exit(f"apk-cert.py: {e}")
    if len(digests) != 1:
        sys.exit(f"apk-cert.py: expected one signer, found {len(digests)}")
    print(digests[0])


if __name__ == "__main__":
    main()
