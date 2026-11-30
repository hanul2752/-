"""Align an unsigned APK and sign it with APK Signature Scheme v2.

WeatherLive has minSdk 26, so a v2 signature alone is enough.

Usage:
  python3 sign_apk.py unsigned.apk key.p12 out.apk
The PKCS#12 password is read from the APK_KEY_PASSWORD environment variable.
Requires the 'cryptography' package.
"""
import hashlib
import os
import struct
import sys
import zipfile

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.serialization import pkcs12

ALIGN = 4
CHUNK = 1024 * 1024
V2_ID = 0x7109871A
RSA_PKCS1_SHA256 = 0x0103


def align(src, dst):
    """Rewrite the zip so stored entries start on 4-byte boundaries."""
    with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            if info.filename.startswith("META-INF/") and info.filename.endswith((".SF", ".RSA", ".DSA", ".EC", ".MF")):
                continue
            data = zin.read(info)
            out = zipfile.ZipInfo(info.filename, info.date_time)
            out.compress_type = info.compress_type
            out.external_attr = info.external_attr
            out.create_system = info.create_system
            if out.compress_type == zipfile.ZIP_STORED:
                header = 30 + len(out.filename.encode("utf-8"))
                pad = (-(zout.fp.tell() + header)) % ALIGN
                out.extra = b"\0" * pad
            zout.writestr(out, data)


def lp(data):
    return struct.pack("<I", len(data)) + data


def digest_sections(sections):
    chunks = []
    for section in sections:
        for i in range(0, len(section), CHUNK):
            part = section[i:i + CHUNK]
            chunks.append(hashlib.sha256(b"\xa5" + struct.pack("<I", len(part)) + part).digest())
    return hashlib.sha256(b"\x5a" + struct.pack("<I", len(chunks)) + b"".join(chunks)).digest()


def sign(path, key, cert, out):
    apk = open(path, "rb").read()
    eocd = apk.rfind(b"PK\x05\x06")
    cd_size, cd_off = struct.unpack_from("<II", apk, eocd + 12)
    entries, central, end = apk[:cd_off], apk[cd_off:cd_off + cd_size], apk[eocd:]
    digest = digest_sections([entries, central, end])

    cert_der = cert.public_bytes(serialization.Encoding.DER)
    signed_data = (
        lp(lp(struct.pack("<I", RSA_PKCS1_SHA256) + lp(digest)))
        + lp(lp(cert_der))
        + lp(b"")
    )
    signature = key.sign(signed_data, padding.PKCS1v15(), hashes.SHA256())
    public_key = key.public_key().public_bytes(
        serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    signer = lp(signed_data) + lp(lp(struct.pack("<I", RSA_PKCS1_SHA256) + lp(signature))) + lp(public_key)
    value = lp(lp(signer))

    pair = struct.pack("<QI", len(value) + 4, V2_ID) + value
    size = len(pair) + 8 + 16
    block = struct.pack("<Q", size) + pair + struct.pack("<Q", size) + b"APK Sig Block 42"

    end = bytearray(end)
    struct.pack_into("<I", end, 16, cd_off + len(block))
    with open(out, "wb") as f:
        f.write(entries + block + central + bytes(end))


def main():
    unsigned, keyfile, out = sys.argv[1:4]
    password = os.environ.get("APK_KEY_PASSWORD", "").encode() or None
    key, cert, _ = pkcs12.load_key_and_certificates(open(keyfile, "rb").read(), password)
    aligned = out + ".aligned.tmp"
    align(unsigned, aligned)
    sign(aligned, key, cert, out)
    os.remove(aligned)
    print("signed", out, "cert sha256", hashlib.sha256(
        cert.public_bytes(serialization.Encoding.DER)).hexdigest())


if __name__ == "__main__":
    main()
