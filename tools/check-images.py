import mimetypes
import os
from pathlib import PurePosixPath
import subprocess
import sys


def is_image(path, data):
    expected = mimetypes.guess_type(str(path))[0] or ""
    if expected.startswith("image/") or path.suffix.lower() == ".webp":
        return True
    if path.suffix == ".kt" and data.startswith(b"package ") and b"\0" not in data:
        return False
    mime = subprocess.check_output(["file", "-b", "--mime-type", "-"], input=data)
    return mime.startswith(b"image/")


def valid_webp(data):
    return (
        len(data) >= 20
        and data[:4] == b"RIFF"
        and data[8:12] == b"WEBP"
        and data[12:16] in {b"VP8 ", b"VP8L", b"VP8X"}
        and int.from_bytes(data[4:8], "little") == len(data) - 8
        and 0 < int.from_bytes(data[16:20], "little") <= len(data) - 20
    )


def check_images(revision):
    tree = subprocess.check_output(["git", "ls-tree", "-r", "-z", revision])
    errors = []
    with subprocess.Popen(["git", "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE) as blobs:
        for entry in tree.split(b"\0"):
            if not entry:
                continue
            metadata, raw_path = entry.split(b"\t", 1)
            mode, kind, object_id = metadata.split()
            if kind != b"blob":
                continue
            blobs.stdin.write(object_id + b"\n")
            blobs.stdin.flush()
            _, _, size = blobs.stdout.readline().split()
            data = blobs.stdout.read(int(size))
            if blobs.stdout.read(1) != b"\n":
                raise RuntimeError("Incomplete Git blob")
            path = PurePosixPath(os.fsdecode(raw_path))
            if is_image(path, data) and (mode == b"120000" or path.suffix != ".webp" or not valid_webp(data)):
                errors.append(f"{path}: store images as WebP files with a .webp extension")
        blobs.stdin.close()
        if blobs.wait():
            raise RuntimeError("Could not read the Git tree")
    return errors


if __name__ == "__main__":
    errors = check_images(sys.argv[1] if len(sys.argv) > 1 else "HEAD")
    for error in errors:
        print(error, file=sys.stderr)
    sys.exit(bool(errors))
