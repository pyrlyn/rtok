"""Downloads the pinned zstd release (zstd.json) into build/vendor and verifies its sha256."""
import hashlib
import io
import json
import tarfile
import urllib.request

with open("zstd.json", encoding="utf-8") as f:
    pin = json.load(f)
data = urllib.request.urlopen(pin["url"]).read()
got = hashlib.sha256(data).hexdigest()
assert got == pin["sha256"], "zstd tarball sha256 " + got
out = "build/vendor"
with tarfile.open(fileobj=io.BytesIO(data)) as t:
    for m in t.getmembers():
        parts = m.name.split("/", 1)
        if len(parts) == 2 and parts[1].startswith("lib/") and m.isfile():
            m.name = parts[1]
            t.extract(m, out, filter="data")
