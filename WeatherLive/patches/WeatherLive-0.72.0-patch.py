"""Make WeatherLive 0.72.0 from the unsigned 0.71.0 APK.

The input is the unsigned APK produced by WeatherLive-0.71.0-patch.py
(with the launch crash fix). 0.72.0 changes only the version, so it can be
installed over the broken 0.71.0 build.

Usage: python3 WeatherLive-0.72.0-patch.py unsigned-0.71.0.apk unsigned-0.72.0.apk
The output is unsigned. Align and sign it with WeatherLive/tools/sign_apk.py.
"""
import argparse
import hashlib
from pathlib import Path
import struct
from zipfile import ZipFile

BASE_SHA256 = "5c4c12e6f16badfdeda7c1c27bc57701d333ed5cc88c459e1adc515f5f1661f8"


def patch_manifest(data):
    old = "0.71.0".encode("utf-16le")
    new = "0.72.0".encode("utf-16le")
    if data.count(old) != 1:
        old, new = b"0.71.0", b"0.72.0"
    if data.count(old) != 1:
        raise ValueError("Could not locate the manifest version name")
    manifest = bytearray(data.replace(old, new))
    version_attr = None
    offset = 8
    while offset < len(manifest):
        kind, header, size = struct.unpack_from("<HHI", manifest, offset)
        if kind == 0x0180:
            ids = [res for res, in struct.iter_unpack("<I", manifest[offset + header:offset + size])]
            version_attr = ids.index(0x0101021b)
        if kind == 0x0102:
            start, width, count = struct.unpack_from("<3H", manifest, offset + header + 8)
            for i in range(count):
                attr = offset + header + start + i * width
                if struct.unpack_from("<I", manifest, attr + 4)[0] == version_attr:
                    if manifest[attr + 15] != 0x10 or struct.unpack_from("<I", manifest, attr + 16)[0] != 71:
                        raise ValueError("Unexpected manifest version code")
                    struct.pack_into("<I", manifest, attr + 16, 72)
                    return manifest
            break
        offset += size
    raise ValueError("Could not locate the manifest version code")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("unsigned_output", type=Path)
    args = parser.parse_args()
    if args.original.resolve() == args.unsigned_output.resolve():
        parser.error("Specify a separate output path")
    with args.original.open("rb") as original:
        if hashlib.file_digest(original, "sha256").hexdigest() != BASE_SHA256:
            parser.error("The input must be the unsigned WeatherLive 0.71.0 APK")
    with ZipFile(args.original) as source, ZipFile(args.unsigned_output, "w") as output:
        for entry in source.infolist():
            data = source.read(entry)
            if entry.filename == "AndroidManifest.xml":
                data = patch_manifest(data)
            output.writestr(entry, data)


if __name__ == "__main__":
    main()
