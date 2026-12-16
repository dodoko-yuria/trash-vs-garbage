"""Package only manifest-listed preview files; no original game resources."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    root = args.directory.resolve()
    manifest = (root / "manifest.json").read_bytes()
    meta = json.loads(manifest)
    if meta.get("kind") != "localization-data-preview" or not meta.get("approved_entries"):
        raise ValueError("Invalid or empty preview")
    files = {"manifest.json": manifest}
    for name, digest in meta["files"].items():
        path = PurePosixPath(name)
        if len(path.parts) != 2 or path.parts[0] != "tables" or path.suffix != ".json" or path.is_absolute():
            raise ValueError(f"Unexpected path: {name}")
        local = root / path
        if not local.resolve().is_relative_to(root) or local.is_symlink():
            raise ValueError(f"Unsafe path: {name}")
        content = local.read_bytes()
        if hashlib.sha256(content).hexdigest() != digest:
            raise ValueError(f"Checksum mismatch: {name}")
        files[name] = content
    with ZipFile(args.archive, "x", compression=ZIP_DEFLATED) as archive:
        for name, content in sorted(files.items()):
            info = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            info.compress_type = ZIP_DEFLATED
            archive.writestr(info, content)

if __name__ == "__main__":
    main()
