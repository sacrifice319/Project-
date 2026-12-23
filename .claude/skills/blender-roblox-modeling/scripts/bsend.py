"""Run a Python file in the open Blender: python bsend.py script.py  (no file: connection test)"""
import json
import os
import socket
import sys

PORT = int(os.environ.get("BLACKMOOR_BRIDGE_PORT", "9876"))
sys.stdout.reconfigure(encoding="utf-8")

if len(sys.argv) > 1:
    with open(sys.argv[1], encoding="utf-8-sig") as f:
        code = f.read()
else:
    code = "print('bridge ok, Blender', bpy.app.version_string)"

try:
    s = socket.create_connection(("127.0.0.1", PORT), timeout=5)
except OSError as e:
    sys.exit("No Blender bridge on port %d (%s). Is Blender open with the add-on ticked?" % (PORT, e))
with s:
    s.settimeout(None)  # builds and renders may take minutes
    s.sendall(json.dumps({"code": code}).encode("utf-8") + b"\n\x00")
    data = b"".join(iter(lambda: s.recv(65536), b""))
if not data:
    sys.exit("Blender closed the connection without answering")
res = json.loads(data)
print(res["output"], end="")
sys.exit(0 if res["ok"] else 1)
