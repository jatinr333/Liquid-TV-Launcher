#!/usr/bin/env python3
"""Minimal zipalign look-alike for environments without the Android SDK's
native zipalign binary (e.g. Termux/aarch64, where build-tools binaries are
x86_64-only).

Mirrors AOSP zipalign behaviour for our purposes:
  * every entry's (compressed) data starts at adequate alignment boundary,
  * alignment is achieved by appending zero padding to the *local* header
    extra field (the central-directory extra field is left untouched),
  * raw compressed payloads are copied byte-for-byte (no re-compression),
  * data descriptors (flag bit 3) are dropped and sizes written in-header.

Usage: zipalign.py <alignment> <in.apk> <out.apk>
"""
import struct
import sys
import zipfile

LOCAL_SIG = 0x04034B50


def dos_datetime(dt):
    year, month, day, hour, minute, second = dt
    dos_date = ((max(year, 1980) - 1980) << 9) | (month << 5) | day
    dos_time = (hour << 11) | (minute << 5) | (second // 2)
    return dos_time, dos_date


def main(argv):
    if len(argv) != 4:
        print(__doc__, file=sys.stderr)
        return 2
    alignment = int(argv[1])
    src_path, dst_path = argv[2], argv[3]
    data = open(src_path, "rb").read()

    zin = zipfile.ZipFile(src_path)
    out = bytearray()
    central = []

    for info in zin.infolist():
        # Locate raw compressed payload via the local header.
        off = info.header_offset
        if data[off:off + 4] != b"PK\x03\x04":
            raise SystemExit(f"bad local header for {info.filename} at {off}")
        (nlen, elen) = struct.unpack_from("<HH", data, off + 26)
        data_start = off + 30 + nlen + elen
        raw = data[data_start:data_start + info.compress_size]
        if len(raw) != info.compress_size:
            raise SystemExit(f"truncated payload for {info.filename}")
        local_extra = data[off + 30 + nlen:data_start]
        name = info.filename.encode("utf-8")

        # Zero-pad the local extra field so payload starts aligned.
        pad = (-(len(out) + 30 + len(name) + len(local_extra))) % alignment
        local_extra_new = local_extra + b"\x00" * pad

        flags = info.flag_bits & ~0x08  # drop data descriptor
        dos_time, dos_date = dos_datetime(info.date_time)
        new_offset = len(out)
        out += struct.pack(
            "<IHHHHHIIIHH",
            LOCAL_SIG, 20, flags, info.compress_type, dos_time, dos_date,
            info.CRC, info.compress_size, info.file_size,
            len(name), len(local_extra_new),
        )
        out += name + local_extra_new + raw

        central.append((info, name, flags, dos_time, dos_date, new_offset))

    cd_start = len(out)
    for info, name, flags, dos_time, dos_date, new_offset in central:
        out += struct.pack(
            "<IHHHHHHIIIHHHHHII",
            0x02014B50, 20, 20, flags, info.compress_type, dos_time, dos_date,
            info.CRC, info.compress_size, info.file_size,
            len(name), len(info.extra), len(info.comment),
            0, info.internal_attr, info.external_attr, new_offset,
        )
        out += name + info.extra + info.comment

    cd_size = len(out) - cd_start
    out += struct.pack(
        "<IHHHHIIH",
        0x06054B50, 0, 0, len(central), len(central), cd_size, cd_start,
        len(zin.comment),
    )
    out += zin.comment
    open(dst_path, "wb").write(out)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
