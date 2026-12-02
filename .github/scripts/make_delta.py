#!/usr/bin/env python3
"""Makes a Ledgerly delta patch (old APK -> new APK).

bsdiff4 makes a standard BSDIFF40 patch; its three bzip2 blocks are re-packed with zlib so
the app can apply it with the JVM's built-in Inflater (see Ledgerly core/DeltaPatch.kt).

Usage: make_delta.py OLD.apk NEW.apk OUT.delta
"""
import bz2
import struct
import sys
import zlib

import bsdiff4


def offtin(b: bytes) -> int:
    y = b[7] & 0x7F
    for i in range(6, -1, -1):
        y = y * 256 + b[i]
    return -y if b[7] & 0x80 else y


def main() -> None:
    old_path, new_path, out_path = sys.argv[1:4]
    old = open(old_path, "rb").read()
    new = open(new_path, "rb").read()
    p = bsdiff4.diff(old, new)
    assert p[:8] == b"BSDIFF40", "unexpected patch format"
    ctrl_len, diff_len, new_size = offtin(p[8:16]), offtin(p[16:24]), offtin(p[24:32])
    assert new_size == len(new)
    body = p[32:]
    ctrl = bz2.decompress(body[:ctrl_len])
    diff = bz2.decompress(body[ctrl_len:ctrl_len + diff_len])
    extra = bz2.decompress(body[ctrl_len + diff_len:])
    c, d, e = zlib.compress(ctrl, 9), zlib.compress(diff, 9), zlib.compress(extra, 9)
    with open(out_path, "wb") as f:
        f.write(b"LDGRDF01" + struct.pack("<qqq", new_size, len(c), len(d)) + c + d + e)
    print(f"{out_path}: {len(c) + len(d) + len(e) + 32} bytes (full APK {len(new)} bytes)")


if __name__ == "__main__":
    main()
