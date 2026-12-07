#!/usr/bin/env python3
"""List or extract entries of a remote ZIP with HTTP range requests (no full download).

usage:
  zipdir.py <url> list [pattern]
  zipdir.py <url> get <entry-name-substring> <out-dir> [max-entries]
  zipdir.py <url> info <entry-name-substring>
"""
import os
import struct
import sys
import urllib.request
import zlib

UA = {"User-Agent": "Mozilla/5.0"}


def fetch(url, start, end):
    """Bytes start..end inclusive."""
    req = urllib.request.Request(url, headers=dict(UA, Range="bytes=%d-%d" % (start, end)))
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


def size_of(url):
    req = urllib.request.Request(url, headers=dict(UA, Range="bytes=0-0"))
    with urllib.request.urlopen(req, timeout=60) as r:
        cr = r.headers.get("Content-Range", "")
    return int(cr.split("/")[-1])


def central_directory(url, cache=None):
    if cache and os.path.isfile(cache):
        return open(cache, "rb").read()
    total = size_of(url)
    tail_len = min(total, 16 * 1024 * 1024)
    tail = fetch(url, total - tail_len, total - 1)
    i = tail.rfind(b"PK\x05\x06")
    if i < 0:
        raise SystemExit("no end-of-central-directory record")
    eocd = tail[i:i + 22]
    _, _, _, _, total_entries, cd_size, cd_offset, _ = struct.unpack("<IHHHHIIH", eocd)
    # ZIP64
    j = tail.rfind(b"PK\x06\x07", 0, i)
    if j >= 0 and (cd_offset == 0xFFFFFFFF or cd_size == 0xFFFFFFFF or total_entries == 0xFFFF):
        _, _, z64_off, _ = struct.unpack("<IIQI", tail[j:j + 20])
        z = z64_off - (total - tail_len)
        rec = tail[z:z + 56]
        _, _, _, _, _, _, _, total_entries, cd_size, cd_offset = struct.unpack("<IQHHIIQQQQ", rec)
    data = fetch(url, cd_offset, cd_offset + cd_size - 1)
    if cache:
        open(cache, "wb").write(data)
    return data


def parse(cd):
    out = []
    p = 0
    n = len(cd)
    while p + 46 <= n and cd[p:p + 4] == b"PK\x01\x02":
        (_, _, _, flags, method, _, _, crc, csize, usize, nlen, elen, clen,
         _, _, _, lhoff) = struct.unpack("<IHHHHHHIIIHHHHHII", cd[p:p + 46])
        name = cd[p + 46:p + 46 + nlen].decode("utf-8", "replace")
        extra = cd[p + 46 + nlen:p + 46 + nlen + elen]
        # ZIP64 extra field
        q = 0
        while q + 4 <= len(extra):
            hid, hsz = struct.unpack("<HH", extra[q:q + 4])
            body = extra[q + 4:q + 4 + hsz]
            if hid == 1:
                k = 0
                if usize == 0xFFFFFFFF:
                    usize = struct.unpack("<Q", body[k:k + 8])[0]; k += 8
                if csize == 0xFFFFFFFF:
                    csize = struct.unpack("<Q", body[k:k + 8])[0]; k += 8
                if lhoff == 0xFFFFFFFF:
                    lhoff = struct.unpack("<Q", body[k:k + 8])[0]; k += 8
            q += 4 + hsz
        out.append(dict(name=name, method=method, csize=csize, usize=usize, off=lhoff, crc=crc))
        p += 46 + nlen + elen + clen
    return out


def read_entry(url, e):
    head = fetch(url, e["off"], e["off"] + 29)
    if head[:4] != b"PK\x03\x04":
        raise RuntimeError("bad local header for " + e["name"])
    nlen, elen = struct.unpack("<HH", head[26:30])
    start = e["off"] + 30 + nlen + elen
    raw = fetch(url, start, start + e["csize"] - 1) if e["csize"] else b""
    if e["method"] == 0:
        data = raw
    elif e["method"] == 8:
        data = zlib.decompress(raw, -15)
    else:
        raise RuntimeError("unsupported method %d for %s" % (e["method"], e["name"]))
    if len(data) != e["usize"]:
        raise RuntimeError("size mismatch for " + e["name"])
    return data


def main():
    url = sys.argv[1]
    cmd = sys.argv[2]
    cache = os.environ.get("ZIPDIR_CACHE")
    cd = central_directory(url, cache)
    entries = parse(cd)
    if cmd == "list":
        pat = sys.argv[3].lower() if len(sys.argv) > 3 else ""
        sel = [e for e in entries if pat in e["name"].lower()]
        print("entries: %d, matching: %d" % (len(entries), len(sel)))
        for e in sel[:400]:
            print("%10d %10d m%d %s" % (e["usize"], e["csize"], e["method"], e["name"]))
    elif cmd == "info":
        pat = sys.argv[3].lower()
        sel = [e for e in entries if pat in e["name"].lower()]
        print("matching: %d" % len(sel))
        print("uncompressed total: %d" % sum(e["usize"] for e in sel))
        methods = {}
        for e in sel:
            methods[e["method"]] = methods.get(e["method"], 0) + 1
        print("methods: %r" % methods)
        for e in sel[:40]:
            print("%10d %10d m%d %s" % (e["usize"], e["csize"], e["method"], e["name"]))
    elif cmd == "getall":
        import concurrent.futures as cf
        pat = sys.argv[3].lower()
        out = sys.argv[4]
        os.makedirs(out, exist_ok=True)
        sel = [e for e in entries if pat in e["name"].lower() and not e["name"].endswith("/")]
        done = [0]

        def one(e):
            dst = os.path.join(out, os.path.basename(e["name"]))
            if os.path.isfile(dst) and os.path.getsize(dst) == e["usize"]:
                return True
            for attempt in range(4):
                try:
                    data = read_entry(url, e)
                    with open(dst + ".part", "wb") as f:
                        f.write(data)
                    os.replace(dst + ".part", dst)
                    return True
                except Exception as ex:  # noqa
                    err = ex
            print("FAILED %s: %s" % (e["name"], err), file=sys.stderr)
            return False

        ok = 0
        with cf.ThreadPoolExecutor(8) as pool:
            for r in pool.map(one, sel):
                ok += 1 if r else 0
                done[0] += 1
                if done[0] % 200 == 0:
                    print("... %d / %d" % (done[0], len(sel)), flush=True)
        print("downloaded %d of %d into %s" % (ok, len(sel), out))
    elif cmd == "get":
        pat = sys.argv[3].lower()
        out = sys.argv[4]
        limit = int(sys.argv[5]) if len(sys.argv) > 5 else 10
        os.makedirs(out, exist_ok=True)
        sel = [e for e in entries if pat in e["name"].lower()][:limit]
        for e in sel:
            data = read_entry(url, e)
            dst = os.path.join(out, os.path.basename(e["name"]))
            open(dst, "wb").write(data)
            print("%s %d bytes" % (dst, len(data)))


if __name__ == "__main__":
    main()
