import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
NATIVES_DIR = ROOT / "src/main/resources/assets/ravex/natives"
MANIFEST_PATH = ROOT / "src/main/java/ravex/utility/nativelib/NativeLoader.java"
BRIDGE_PATH = ROOT / "src/main/java/ravex/loader/NativeBridge.java"
ANCHOR = "NATIVE_MANIFEST = Map.ofEntries("
LOADER_FILES = {
    "LOADER_SHA256_LINUX": "libravex_loader.so",
    "LOADER_SHA256_WINDOWS": "ravex_loader.dll",
}


def sha256_hex(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def collect_hashes():
    files = sorted(f for f in NATIVES_DIR.iterdir() if f.suffix in (".dll", ".so", ".exe"))
    if not files:
        sys.exit("sync_native_manifest: no native files found in " + str(NATIVES_DIR))
    return {f.name: sha256_hex(f) for f in files}


def manifest_span(src):
    start = src.index(ANCHOR)
    block_start = src.index("\n", start) + 1
    block_end = src.index(");", block_start)
    return block_start, block_end


def parse_manifest(src):
    block_start, block_end = manifest_span(src)
    entries = re.findall(
        r'Map\.entry\("([^"]+)", "([0-9a-f]{64})"\)', src[block_start:block_end]
    )
    return dict(entries)


def render_manifest(hashes):
    lines = [
        '        Map.entry("%s", "%s"),' % (name, digest)
        for name, digest in sorted(hashes.items())
    ]
    lines[-1] = lines[-1][:-1]
    return "\n".join(lines)


def write_manifest(hashes):
    src = MANIFEST_PATH.read_text(encoding="utf-8")
    if parse_manifest(src) == hashes:
        return False
    block_start, block_end = manifest_span(src)
    updated = src[:block_start] + render_manifest(hashes) + "\n    " + src[block_end:]
    MANIFEST_PATH.write_text(updated, encoding="utf-8")
    return True


def expected_bridge(hashes):
    return {const: hashes[filename] for const, filename in LOADER_FILES.items()}


def parse_bridge(src):
    result = {}
    for const in LOADER_FILES:
        match = re.search(r'(%s = ")([0-9a-f]+)(")' % const, src)
        if not match:
            sys.exit("sync_native_manifest: constant not found: " + const)
        result[const] = match.group(2)
    return result


def write_bridge(hashes):
    src = BRIDGE_PATH.read_text(encoding="utf-8")
    if parse_bridge(src) == expected_bridge(hashes):
        return False
    for const, filename in LOADER_FILES.items():
        pattern = re.compile(r'(%s = ")[0-9a-f]+(")' % const)
        src = pattern.sub(
            lambda match, digest=hashes[filename]: match.group(1) + digest + match.group(2),
            src,
        )
    BRIDGE_PATH.write_text(src, encoding="utf-8")
    return True


def main():
    check_mode = "--check" in sys.argv
    hashes = collect_hashes()

    manifest = parse_manifest(MANIFEST_PATH.read_text(encoding="utf-8"))
    bridge = parse_bridge(BRIDGE_PATH.read_text(encoding="utf-8"))
    expected = expected_bridge(hashes)

    problems = []
    if manifest != hashes:
        missing = sorted(set(hashes) - set(manifest))
        stale = sorted(set(manifest) - set(hashes))
        changed = sorted(name for name in set(hashes) & set(manifest) if hashes[name] != manifest[name])
        if missing:
            problems.append("missing entries: " + ", ".join(missing))
        if stale:
            problems.append("stale entries: " + ", ".join(stale))
        if changed:
            problems.append("changed hashes: " + ", ".join(changed))
    if bridge != expected:
        problems.append("loader hash constants differ")

    if check_mode:
        if problems:
            print("sync_native_manifest: manifest is stale", file=sys.stderr)
            for problem in problems:
                print("  " + problem, file=sys.stderr)
            sys.exit(1)
        print("sync_native_manifest: %d entries OK" % len(hashes))
        return

    manifest_changed = write_manifest(hashes)
    bridge_changed = write_bridge(hashes)
    if manifest_changed or bridge_changed:
        print("sync_native_manifest: updated %d entries" % len(hashes))
    else:
        print("sync_native_manifest: already up to date (%d entries)" % len(hashes))


if __name__ == "__main__":
    main()