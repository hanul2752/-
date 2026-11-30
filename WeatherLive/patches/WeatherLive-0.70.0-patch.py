"""Apply the WeatherLive settings changes to the exact 0.69.0 APK.

Run with the original APK and an .apk output path. The output is unsigned.
Align it with Android zipalign, then sign with the original WeatherLive key
(certificate SHA-256 a3046e2b9769dacaad2a9d83db7dbd44bf2210b736a376eab21bcbbc04e2a6ba).
"""
import argparse
import hashlib
from pathlib import Path
import struct
from zipfile import ZipFile
import zlib

BASE_SHA256 = "ea9ec41f4aaba167c89bdd9b5e320825616a28169ef2672fdce5651d430d3f59"
ON_CREATE_INSNS = 0x11A5C



def patch_forecast_status(dex):
    # Reuse a status string that the forecast-mode change made obsolete.
    # Keep the DEX string item the same byte size and ordered between its
    # existing neighbors, so no string indices or section offsets change.
    string_ids = struct.unpack_from("<I", dex, 60)[0]
    string_index = 0x000B
    string_offset = struct.unpack_from("<I", dex, string_ids + 4 * string_index)[0]
    old_text = " · 하늘 상태는 가까운 예보 참고"
    new_text = " · 초단기예보 적용 · 예보 시각 "
    old_item = bytes([len(old_text)]) + old_text.encode() + bytes(1)
    new_item = bytes([len(new_text)]) + new_text.encode() + bytes(1)
    if len(old_item) != len(new_item) or dex[string_offset:string_offset + len(old_item)] != old_item:
        raise ValueError("Unexpected forecast status string")
    dex[string_offset:string_offset + len(new_item)] = new_item

    # Assemble the status in the existing weather fetch completion block.
    # v8 is forecast validity, v10 is the formatted source label, v19 the
    # error detail and v35 the existing location note.
    code = bytearray()
    labels = {}
    branches = []

    def emit(instructions):
        code.extend(bytes.fromhex(instructions))

    def label(name):
        labels[name] = len(code)

    def branch(instruction, target):
        branches.append((len(code), target))
        emit(instruction + " 0000")

    emit("2202 a700")       # v2 = new StringBuilder
    emit("1a04 0708")       # "기상청 연결됨"
    emit("7020 eb01 4200")  # v2.<init>(v4)
    branch("3808", "forecast_failed")
    emit("1a04 0b00")       # " · 초단기예보 적용 · 예보 시각 "
    emit("6e20 ee01 4200")  # v2.append(v4)
    emit("1266")            # Length of "초단기예보 " in sourceLabel
    emit("6e20 e701 6a00")  # v10.substring(v6)
    emit("0c04")            # v4 = formatted time
    emit("6e20 ee01 4200")  # v2.append(v4)
    branch("2900", "location_note")

    label("forecast_failed")
    emit("1a04 0a00")       # " · 초단기예보 연결 실패"
    emit("6e20 ee01 4200")  # v2.append(v4)
    emit("0804 1300")       # v4 = error detail
    branch("3804", "location_note")
    emit("6e10 e201 0400")  # v4.isEmpty()
    emit("0a06")
    branch("3906", "location_note")
    emit("1a06 0500")       # " · "
    emit("6e20 ee01 6200")  # v2.append(v6)
    emit("6e20 ee01 4200")  # v2.append(v4)

    label("location_note")
    emit("0804 2300")       # v4 = location note
    emit("6e10 e201 0400")  # v4.isEmpty()
    emit("0a06")
    branch("3906", "finish")
    emit("1a06 0500")       # " · "
    emit("6e20 ee01 6200")  # v2.append(v6)
    emit("6e20 ee01 4200")  # v2.append(v4)
    label("finish")

    for offset, target in branches:
        struct.pack_into("<h", code, offset + 2, (labels[target] - offset) // 2)
    start, end = 0x1FAA0, 0x1FB46
    if len(code) > end - start:
        raise ValueError("Forecast status instructions exceed original block")
    dex[start:end] = code.ljust(end - start, bytes(1))


def patch_dex(data):
    dex = bytearray(data)

    def replace(start, end, instructions=b""):
        begin = ON_CREATE_INSNS + 2 * start
        finish = ON_CREATE_INSNS + 2 * end
        dex[begin:finish] = instructions.ljust(finish - begin, b"\0")

    # Remove the frost settings controls and note. The renderer still uses
    # the existing frost policy and any previously saved frost setting.
    replace(0x441, 0x450)
    # Build a horizontal row before checking connection mode. In direct
    # mode its first children are the existing status LED and key button.
    replace(0x46E, 0x47D, bytes.fromhex(
        "7020 c003 1000 0c01"     # v1 = row(v1)
        "7100 4305 0000 0a02"     # v2 = usesRelay()
        "3902 5100"               # if relay, jump to 0x4c7
        "1303 1000"               # v3 = Gravity.CENTER_VERTICAL
        "6e20 5d01 3100"          # v1.setGravity(v3)
    ))
    replace(0x49E, 0x4A1, bytes.fromhex("6e30 5701 4103"))  # row.addView(LED, params)
    replace(0x4A4, 0x4A7, bytes.fromhex("7040 9403 3014"))  # button(label, false, row)
    # The two remaining buttons already use v1 as their parent.
    replace(0x4B0, 0x4C7, bytes.fromhex("2817"))  # Skip forecast switch and help text.
    replace(0x4E4, 0x4E9)  # Remove the app version and data provider footer.

    # Use forecast mode for fresh installs and existing installs alike.
    # This replaces the old preference lookup. Forecast validity checks,
    # the observation fallback, and the separately stored observed
    # temperature used for frost all remain in their original code.
    dex[0x1F4BA:0x1F4C8] = bytes.fromhex("1219") + bytes(12)

    patch_forecast_status(dex)

    dex[12:32] = hashlib.sha1(dex[32:]).digest()
    struct.pack_into("<I", dex, 8, zlib.adler32(dex[12:]))
    return dex


def patch_manifest(data):
    manifest = bytearray(data)
    old_name = "0.69.0".encode("utf-16le")
    if manifest.count(old_name) == 1:
        manifest = manifest.replace(old_name, "0.70.0".encode("utf-16le"))
    elif manifest.count(b"0.69.0") == 1:
        manifest = manifest.replace(b"0.69.0", b"0.70.0")
    else:
        raise ValueError("Could not locate the manifest version name")

    # The XML resource map associates attribute names with Android IDs.
    version_attr = None
    offset = 8
    while offset < len(manifest):
        kind, header, size = struct.unpack_from("<HHI", manifest, offset)
        if kind == 0x0180:
            resources = struct.iter_unpack("<I", manifest[offset + header:offset + size])
            version_attr = [resource for resource, in resources].index(0x0101021b)
        if kind == 0x0102:
            start, width, count = struct.unpack_from("<3H", manifest, offset + header + 8)
            for i in range(count):
                attr = offset + header + start + i * width
                attr_name = struct.unpack_from("<I", manifest, attr + 4)[0]
                if attr_name == version_attr:
                    if manifest[attr + 15] != 0x10 or struct.unpack_from("<I", manifest, attr + 16)[0] != 69:
                        raise ValueError("Unexpected manifest version code")
                    struct.pack_into("<I", manifest, attr + 16, 70)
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
            parser.error("The input must be the original WeatherLive 0.69.0 APK")
    with ZipFile(args.original) as original, ZipFile(args.unsigned_output, "w") as output:
        for entry in original.infolist():
            if entry.filename in ("META-INF/ANDROIDD.SF", "META-INF/ANDROIDD.RSA", "META-INF/MANIFEST.MF"):
                continue
            data = original.read(entry)
            if entry.filename == "classes.dex":
                data = patch_dex(data)
            if entry.filename == "AndroidManifest.xml":
                data = patch_manifest(data)
            output.writestr(entry, data)


if __name__ == "__main__":
    main()