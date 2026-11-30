import hashlib
import pathlib
import struct
import zipfile
import zlib

base=pathlib.Path("WeatherLive-0.70.0.apk")
assert hashlib.file_digest(base.open("rb"), "sha256").hexdigest() == "2f112858a7d7758de411c6ca908ca98a2d98994b9c2e69112fc8db684f4f0199"

def update_dex(data):
    dex=bytearray(data)
    def replace(start,end,hex_code=""):
        code=bytes.fromhex(hex_code)
        assert len(code)<=end-start, (hex(start),len(code),end-start)
        dex[start:end]=code.ljust(end-start,b"\0")
    # One row, existing setup and refresh callbacks, plus a single power button.
    replace(0x11D20,0x11FB0,"""
        7020 c003 1000 0c05
        1a06 aa08 7040 9403 6053 0c06 5b06 1d01
        2209 0c01 7020 5603 0900 6e20 3101 9600
        1a07 7408 7040 9403 7052 0c09
        2207 0e01 7020 5a03 0700 6e20 3101 7900
        1a07 1b08 7040 9403 7053 0c05 5b05 1a01
        2207 0901 7020 5003 0700 6e20 3101 7500
        1507 8040 7020 9803 7000 0a07
        6e53 3201 7673 6e53 3201 7973 6e53 3201 7573
        6e20 2c01 7500
        1209 6e20 8401 9500
        1306 0900 1309 0d00 1227 6e57 8001 6529
        130a 1800 1a07 0000
        1305 0b00
    """)
    # v5 must hold text size 11 for the later text() calls, as in 0.70.0.
    # Leaving the OFF button in v5 makes ART reject MainActivity at launch.
    # Reuse the detached frost-temperature callback for the power button.
    replace(0x112B4,0x11300,"""
        7110 2f04 0200 0a00 3800 0d00
        5420 2a01 1a01 d207 1203 7230 5b00 1003 0a00
        3900 0600 7010 9303 0200 0e00
        7110 a004 0200 7010 cc03 0200 0e00
    """)
    # Remove the former settings card, repurposing its code area for the
    # battery controls displayed below the registration / privacy row.
    replace(0x1228A,0x1228E,"2900 3900")
    replace(0x1228E,0x122FC,"""
        7020 c003 9000 0c01
        2206 1401 7020 6603 0600 1204
        1a03 3508 7040 9403 3014 0c02 5b02 1e01
        1a03 2604 6e20 3401 3200 6e20 3101 6200
        1a03 3608 7040 9403 3014 0c02 5b02 1f01
        1a03 4b03 6e20 3401 3200 6e20 3101 6200
        2900 a600
    """)
    replace(0x12424,0x1242E,"2900 35ff")
    method_ids=struct.unpack_from("<I",dex,92)[0]
    click_proto=struct.unpack_from("<H",dex,method_ids+8*0x3AA+2)[0]
    struct.pack_into("<H",dex,method_ids+8*0x3CB+2,click_proto)
    struct.pack_into("<4HI",dex,0x12AF4,6,2,3,0,0)
    replace(0x11848,0x11852,"7020 cb03 1000 0e00")
    replace(0x12B04,0x12BEE,"""
        1f05 7500 6e10 2601 0500 0c01 1f01 a600
        5440 2a01 1213 7230 5b00 1003 0a02 b732
        7210 5900 0000 0c00 7230 5200 1002 0c00
        7210 5000 0000 7010 cc03 0400 0e00
    """)
    # Insert the auto-update countdown inside the current-weather card.
    # Store the registration button itself as the host for its LED.
    replace(0x12338,0x123EA,"""
        0719 7051 c903 70f8 0c02 5b02 3201
        7020 c003 9000 0c01
        7100 4305 0000 0a02 3802 0400 2900 4800
        1a03 7b08 1204 7040 9403 3014 0c02 5b02 2401
        2203 1c01 7020 7603 0300 6e20 3101 3200
        1504 8040 7020 9803 4000 0a04
        6e20 2c01 4200 6e54 3201 4244
    """)
    replace(0x12C22,0x12C26,"3801 3900")
    replace(0x12C62,0x12C80,"""
        1f07 7500 1509 0041 7020 9803 9000 0a09
        6e30 c900 9809 120a 6e5a 2d01 a78a
    """)
    replace(0x12C80,0x12C94,"""
        3801 0500 1a0a 7c08 2803 1a0a 7d08 6e20 2e01 a700
    """)
    replace(0x12C94,0x12CD6,"""
        1a07 d807 1608 0000 1a0e 5602
        5401 2a01 1a0c c205 7240 5e00 c198 0b0c
    """)
    # Render only the countdown from the former upper summary. The
    # current-weather card already has the last receipt and connection.
    replace(0x12D26,0x12D5C,"""
        540b 3201 620c 2600
        1a01 2b08 130d 0d00 130f 1800
        6e30 e801 d10f 0c01 2410 7801 0a00 0c0a
        7130 e001 1c0a 0c01 6e20 8901 1b00 1a03 5e07
    """)
    replace(0x12DC4,0x12E68,"""
        540a 1a01 1f0a 7500
        7020 9903 1000 0c0d 6e20 3501 da00 6e20 2801 1a00
        3801 0500 1a0d b408 2803 1a0d b208 6e20 2e01 da00
        3801 0500 1404 85d9 38ff 7030 bf03 4002 0c0d
        1502 0041 7020 9803 2000 0a02
        6e30 c900 2d02 6e5c 2d01 cadc
    """)
    state_code=""
    for key,field in [("2604","1e01"),("4b03","1f01")]:
        state_code += f"""
            540a {field} 5401 2a01 1a02 {key}
            7230 5b00 2106 0a01 6e20 2801 1a00
            1404 625b ffff 3801 0500 1404 85d9 38ff
            1302 0b00 7030 bf03 4002 0c0d
            1502 0041 7020 9803 2000 0a02
            6e30 c900 2d02 6e5c 2d01 cadc
        """
    replace(0x12E68,0x12F1E,state_code)
    # Keep the location note in the location line only.
    replace(0x1FAFE,0x1FB46)
    old="상단 스위치를 OFF로".encode()
    new="상단 버튼에서 OFF로".encode()
    assert len(old)==len(new) and dex.count(old)==1
    dex=dex.replace(old,new)
    dex[12:32]=hashlib.sha1(dex[32:]).digest()
    struct.pack_into("<I",dex,8,zlib.adler32(dex[12:]))
    return dex

def update_manifest(data):
    old="0.70.0".encode("utf-16le")
    new="0.71.0".encode("utf-16le")
    if data.count(old)!=1:
        old,new=b"0.70.0",b"0.71.0"
    assert data.count(old)==1
    manifest=bytearray(data.replace(old,new))
    version_attr=None
    offset=8
    while offset<len(manifest):
        kind,header,size=struct.unpack_from("<HHI",manifest,offset)
        if kind==0x0180:
            ids=[res for res, in struct.iter_unpack("<I",manifest[offset+header:offset+size])]
            version_attr=ids.index(0x0101021b)
        if kind==0x0102:
            start,width,count=struct.unpack_from("<3H",manifest,offset+header+8)
            for i in range(count):
                attr=offset+header+start+i*width
                if struct.unpack_from("<I",manifest,attr+4)[0]==version_attr:
                    assert manifest[attr+15]==0x10 and struct.unpack_from("<I",manifest,attr+16)[0]==70
                    struct.pack_into("<I",manifest,attr+16,71)
                    return manifest
            break
        offset+=size
    raise ValueError("Missing version code")

with zipfile.ZipFile(base) as source, zipfile.ZipFile("weather-toolbar/unsigned.apk","w") as out:
    for entry in source.infolist():
        if entry.filename.startswith("META-INF/") and entry.filename.endswith((".SF",".RSA",".MF")):
            continue
        data=source.read(entry)
        if entry.filename=="classes.dex":
            data=update_dex(data)
        elif entry.filename=="AndroidManifest.xml":
            data=update_manifest(data)
        out.writestr(entry,data)