#!/usr/bin/env python3
"""Add Orbit's UI to the pinned ARM64 Chromium APK without recompiling its resources."""
import argparse
from io import BytesIO
from pathlib import Path
import re
from shutil import copyfileobj
from struct import iter_unpack, pack, pack_into, unpack_from
from zipfile import ZipFile

from PIL import Image

NO_INDEX = 0xffffffff
START = 0x0102
END = 0x0103
STRING = 3
BOOLEAN = 0x12
REFERENCE = 1
ANDROID = "http://schemas.android.com/apk/res/android"
LAUNCHER = "android.intent.category.LAUNCHER"
ORBIT = "io.orbit.browser.OrbitActivity"
APP_NAME = "Orbit Browser"

# Density variants of the three upstream launcher mipmaps.
ICON_FILES = {
    "legacy": ("80", "k1", "gS", "R4", "tT"),
    "foreground": ("Qt", "rp", "PQ", "EF", "im"),
    "background": ("lM", "c5", "6P", "BL", "PC"),
}


def chunks(data, offset):
    while offset < len(data):
        kind, header, size = unpack_from("<HHI", data, offset)
        if not header <= size <= len(data) - offset:
            raise ValueError(f"Invalid Android resource chunk at {offset}")
        yield kind, data[offset:offset + size]
        offset += size


def utf8_length(data, offset):
    value = data[offset]
    if value & 0x80:
        return ((value & 0x7f) << 8) | data[offset + 1], offset + 2
    return value, offset + 1


def encode_utf8_length(length):
    if length < 0x80:
        return bytes((length,))
    return bytes((0x80 | (length >> 8), length & 0xff))


class StringPool:
    """Preserve every original string index and style span while adding or replacing text."""

    def __init__(self, data):
        kind, header, _, count, style_count, self.flags, start, styles = unpack_from("<HH6I", data)
        if kind != 1 or header != 28:
            raise ValueError("Expected standard Android string pool")
        self.offsets = list(unpack_from(f"<{count}I", data, 28))
        self.style_offsets = data[28 + 4 * count:28 + 4 * (count + style_count)]
        self.styles = data[styles:] if styles else b""
        self.blob = bytearray(data[start:styles or len(data)])
        self.utf8 = bool(self.flags & 0x100)

    def get(self, index):
        offset = self.offsets[index]
        if self.utf8:
            _, offset = utf8_length(self.blob, offset)
            count, offset = utf8_length(self.blob, offset)
            return self.blob[offset:offset + count].decode("utf-8", errors="replace")
        count, = unpack_from("<H", self.blob, offset)
        offset += 2
        if count & 0x8000:
            second, = unpack_from("<H", self.blob, offset)
            count = ((count & 0x7fff) << 16) | second
            offset += 2
        return self.blob[offset:offset + count * 2].decode("utf-16-le")

    def add(self, value):
        index = len(self.offsets)
        self.offsets.append(self.encode(value))
        return index

    def encode(self, value):
        offset = len(self.blob)
        utf16 = value.encode("utf-16-le")
        length = len(utf16) // 2
        if self.utf8:
            utf8 = value.encode("utf-8")
            self.blob.extend(encode_utf8_length(length) + encode_utf8_length(len(utf8)) + utf8 + b"\0")
        else:
            self.blob.extend(pack("<H", length) + utf16 + b"\0\0")
        return offset

    def index(self, value):
        for index in range(len(self.offsets)):
            if self.get(index) == value:
                return index
        return self.add(value)

    def dump(self):
        offsets = pack(f"<{len(self.offsets)}I", *self.offsets) + self.style_offsets
        strings = bytes(self.blob) + b"\0" * (-len(self.blob) % 4)
        start = 28 + len(offsets)
        style_start = start + len(strings) if self.styles else 0
        size = start + len(strings) + len(self.styles)
        header = pack("<HH6I", 1, 28, size, len(self.offsets), len(self.style_offsets) // 4,
                      self.flags & ~1, start, style_start)
        return header + offsets + strings + self.styles


def rewrite_container(original, body):
    header_size, = unpack_from("<H", original, 2)
    header = bytearray(original[:header_size])
    pack_into("<I", header, 4, header_size + len(body))
    return bytes(header) + body


def manifest(original):
    parts = list(chunks(original, 8))
    pool = StringPool(parts[0][1])
    resource_ids = dict(
        (resource_id, index)
        for index, (resource_id,) in enumerate(
            iter_unpack("<I", next(data[8:] for kind, data in parts if kind == 0x180))
        )
        if resource_id
    )
    ns = pool.index(ANDROID)
    name = resource_ids[0x01010003]

    def attr(resource_id, value_type, value):
        return (ns, resource_ids[resource_id], value if value_type == STRING else NO_INDEX,
                8, 0, value_type, value)

    def node(kind, tag, attributes=()):
        index = pool.index(tag)
        if kind == START:
            tail = pack("<II6H", NO_INDEX, index, 20, 20, len(attributes), 0, 0, 0)
            tail += b"".join(pack("<IIIHBBI", *item) for item in attributes)
        else:
            tail = pack("<II", NO_INDEX, index)
        return pack("<HHIII", kind, 16, 16 + len(tail), 0, NO_INDEX) + tail

    orbit_activity = b"".join((
        node(START, "activity", (
            attr(0x01010000, REFERENCE, 0x0103022e),  # Theme.Material.NoActionBar
            attr(0x01010003, STRING, pool.index(ORBIT)),
            attr(0x01010010, BOOLEAN, NO_INDEX),
            attr(0x0101001d, 0x10, 2),  # singleTask
            attr(0x0101022b, 0x10, 0x13),  # adjustResize | stateAlwaysHidden
        )),
        node(START, "intent-filter"),
        node(START, "action", (attr(0x01010003, STRING, pool.index("android.intent.action.MAIN")),)),
        node(END, "action"),
        node(START, "category", (attr(0x01010003, STRING, pool.index(LAUNCHER)),)),
        node(END, "category"),
        node(END, "intent-filter"),
        node(END, "activity"),
    ))

    body = []
    removed = 0
    omit_next = False
    for kind, data in parts[1:]:
        tag = pool.get(unpack_from("<I", data, 20)[0]) if kind in (START, END) else None
        if omit_next:
            if (kind, tag) != (END, "category"):
                raise ValueError("Unexpected launcher category structure")
            omit_next = False
            continue
        if (kind, tag) == (START, "category"):
            offset, stride, count = unpack_from("<HHH", data, 24)
            for index in range(count):
                _, key, _, _, _, value_type, value = unpack_from(
                    "<IIIHBBI", data, 16 + offset + stride * index
                )
                if key == name and value_type == STRING and pool.get(value) == LAUNCHER:
                    omit_next = True
                    removed += 1
                    break
            if omit_next:
                continue
        if (kind, tag) == (END, "application"):
            body.append(orbit_activity)
        body.append(data)
    if removed != 1:
        raise ValueError(f"Expected one upstream launcher, found {removed}")
    return rewrite_container(original, pool.dump() + b"".join(body))


def rebrand_resources(original):
    parts = list(chunks(original, 12))
    pool = StringPool(parts[0][1])
    replacements = 0
    for index in range(len(pool.offsets)):
        if pool.get(index) in ("Gemnium", "Gemnium Browser"):
            pool.offsets[index] = pool.encode(APP_NAME)
            replacements += 1
    if replacements == 0:
        raise ValueError("Pinned upstream branding resource not found")
    return rewrite_container(original, pool.dump() + b"".join(data for _, data in parts[1:]))


def adaptive_icon(original):
    parts = list(chunks(original, 8))
    pool = StringPool(parts[0][1])
    body = []
    changed = False
    for kind, data in parts:
        if kind == START and pool.get(unpack_from("<I", data, 20)[0]) == "monochrome":
            start, _, count = unpack_from("<HHH", data, 24)
            if count != 1:
                raise ValueError("Unexpected monochrome icon structure")
            data = bytearray(data)
            pack_into("<I", data, 16 + start + 16, 0x7f110001)
            changed = True
        body.append(data)
    if not changed:
        raise ValueError("Monochrome icon layer missing")
    return rewrite_container(original, b"".join(body))


def image_bytes(image, size):
    output = BytesIO()
    image.resize(size, Image.Resampling.LANCZOS).save(output, format="WEBP", lossless=True)
    return output.getvalue()


def launcher_images(base, path):
    with Image.open(path) as source:
        legacy = source.convert("RGB")
    background = Image.new("RGB", legacy.size, (16, 20, 30))
    foreground = legacy.convert("RGBA")
    # Separate the bright orbital mark from the graphite canvas for Android's adaptive mask.
    alpha = legacy.convert("L").point(lambda luminance: max(0, min(255, (luminance - 36) * 9)))
    foreground.putalpha(alpha)
    inset = Image.new("RGBA", foreground.size)
    span = round(foreground.width * 0.84)
    offset = (foreground.width - span) // 2
    inset.paste(foreground.resize((span, span), Image.Resampling.LANCZOS), (offset, offset))
    images = {"legacy": legacy, "foreground": inset, "background": background}
    assets = {}
    for layer, names in ICON_FILES.items():
        for name in names:
            apk_path = f"res/{name}"
            with Image.open(BytesIO(base.read(apk_path))) as old:
                assets[apk_path] = image_bytes(images[layer], old.size)
    return assets


def compose(upstream, ui, output, project):
    with ZipFile(upstream) as base, ZipFile(ui) as ui_apk, ZipFile(output, "w", allowZip64=False) as result:
        assets = launcher_images(base, project / "design/app-icon.png")
        dex_names = sorted(name for name in base.namelist() if re.fullmatch(r"classes[0-9]*\.dex", name))
        if dex_names != ["classes.dex", "classes2.dex"]:
            raise ValueError("Unexpected Chromium multidex layout")

        for info in base.infolist():
            name = info.filename
            if re.fullmatch(r"META-INF/(MANIFEST\.MF|.+\.(SF|RSA|DSA|EC))", name, re.IGNORECASE):
                continue
            if name == "AndroidManifest.xml":
                result.writestr(info, manifest(base.read(name)))
            elif name == "resources.arsc":
                result.writestr(info, rebrand_resources(base.read(name)))
            elif name in assets:
                result.writestr(info, assets[name])
            elif name in ("res/r21.xml", "res/BJ.xml"):
                result.writestr(info, adaptive_icon(base.read(name)))
            else:
                with base.open(info) as source, result.open(info, "w") as destination:
                    copyfileobj(source, destination, length=1024 * 1024)

        result.writestr("classes3.dex", ui_apk.read("classes.dex"))
        for name in ui_apk.namelist():
            if name.startswith("assets/orbit/") and not name.endswith("/"):
                result.writestr(name, ui_apk.read(name))
        for license_file in sorted((project / "licenses").glob("*.txt")):
            result.write(license_file, f"assets/orbit/licenses/{license_file.name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("upstream", "ui", "output"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    compose(args.upstream, args.ui, args.output, Path(__file__).resolve().parents[1])
