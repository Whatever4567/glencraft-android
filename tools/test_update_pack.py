#!/usr/bin/env python3
"""Automated test: zip unpack + zip-slip guard + pack.json override parsing."""
import json, os, zipfile, shutil, struct, zlib

ROOT = "/tmp/glencraft-android/tools/_test_upd"
shutil.rmtree(ROOT, ignore_errors=True)
os.makedirs(ROOT, exist_ok=True)

pack_dir = os.path.join(ROOT, "packsrc")
os.makedirs(os.path.join(pack_dir, "textures"), exist_ok=True)
pack_json = {
    "version": "highland-dusk-1",
    "skyTop": [0.2, 0.35, 0.7],
    "skyBottom": [0.95, 0.55, 0.35],
    "fogColor": [0.85, 0.65, 0.5],
    "moveSpeed": 6.5,
    "jumpPower": 8.0,
    "gravity": 20.0,
    "cloudHeight": 48.0,
    "tintGrass": "#66AA33",
    "tintCrystal": "#FF55EE"
}
with open(os.path.join(pack_dir, "pack.json"), "w") as f:
    json.dump(pack_json, f)

def write_png(path, w, h, rgb=(40, 180, 70)):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)
    raw = b"".join(b"\x00" + bytes([rgb[0], rgb[1], rgb[2]]) * w for _ in range(h))
    ihdr = struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    open(path, "wb").write(png)

write_png(os.path.join(pack_dir, "textures", "grass_top.png"))
write_png(os.path.join(pack_dir, "textures", "crystal.png"), rgb=(180, 40, 220))

zip_path = os.path.join(ROOT, "update.zip")
with zipfile.ZipFile(zip_path, "w") as z:
    z.write(os.path.join(pack_dir, "pack.json"), "pack.json")
    z.write(os.path.join(pack_dir, "textures", "grass_top.png"), "textures/grass_top.png")
    z.write(os.path.join(pack_dir, "textures", "crystal.png"), "textures/crystal.png")
    z.writestr("../evil.txt", "nope")
    z.writestr("textures/../../outside.txt", "nope")

dest = os.path.join(ROOT, "active")
os.makedirs(dest, exist_ok=True)
dest_canon = os.path.realpath(dest)
with zipfile.ZipFile(zip_path, "r") as z:
    for info in z.infolist():
        name = info.filename.replace("\\", "/")
        while name.startswith("/"):
            name = name[1:]
        if ".." in name:
            print("SKIP zip-slip:", info.filename)
            continue
        out = os.path.realpath(os.path.join(dest, name))
        if not (out == dest_canon or out.startswith(dest_canon + os.sep)):
            print("SKIP escape:", info.filename)
            continue
        if info.is_dir():
            os.makedirs(out, exist_ok=True)
        else:
            os.makedirs(os.path.dirname(out), exist_ok=True)
            with z.open(info) as src, open(out, "wb") as dst:
                dst.write(src.read())

assert os.path.isfile(os.path.join(dest, "pack.json"))
assert os.path.isfile(os.path.join(dest, "textures", "grass_top.png"))
assert not os.path.exists(os.path.join(ROOT, "evil.txt"))
assert not os.path.exists(os.path.join(ROOT, "outside.txt"))
cfg = json.load(open(os.path.join(dest, "pack.json")))
assert cfg["version"] == "highland-dusk-1"
assert cfg["moveSpeed"] == 6.5
assert abs(cfg["skyTop"][2] - 0.7) < 1e-6
assert cfg["tintCrystal"] == "#FF55EE"
print("UPDATE_PACK_TEST_OK")
print("version=", cfg["version"], "moveSpeed=", cfg["moveSpeed"])
print("textures=", os.listdir(os.path.join(dest, "textures")))
