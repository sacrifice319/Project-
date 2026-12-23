# Blackmoor Blender bridge: runs Python sent by Claude inside Blender's main thread.
# Listens on 127.0.0.1 only. Install once as an add-on (it then starts with Blender):
#   Edit > Preferences > Add-ons > (arrow, top right) > Install from Disk... > this file > tick it
# Or, for one session only, open it in the Scripting tab and press Run Script.
#
# Protocol: client sends JSON {"code": "..."} + "\n\0", gets JSON {"ok": bool, "output": str}.
bl_info = {
    "name": "Blackmoor Bridge",
    "author": "Blackmoor Hotel",
    "version": (2, 0, 0),
    "blender": (4, 2, 0),
    "location": "Starts automatically, 127.0.0.1:9876",
    "description": "Lets Claude run modelling scripts in this Blender",
    "category": "Development",
}

import contextlib
import io
import json
import os
import queue
import socket
import threading
import traceback

import bpy

HOST = "127.0.0.1"
PORT = int(os.environ.get("BLACKMOOR_BRIDGE_PORT", "9876"))
END = b"\n\x00"


class Bridge:
    def __init__(self):
        self.jobs = queue.Queue()
        # Bind here rather than in the thread, so a busy port is reported to the user.
        self.srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        # On Windows SO_REUSEADDR would let two programs share the port; ask for it exclusively.
        if hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
            self.srv.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        else:
            self.srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            self.srv.bind((HOST, PORT))
            self.srv.listen(4)
            # A finite timeout lets the thread notice stop() on every platform.
            self.srv.settimeout(0.5)
        except OSError:
            self.srv.close()
            raise
        self.running = True
        self.thread = threading.Thread(target=self._serve, daemon=True)
        self.thread.start()
        # Timers are matched by object identity and self.run_jobs is a new object each time.
        self.timer = self.run_jobs
        bpy.app.timers.register(self.timer, persistent=True)

    def stop(self):
        self.running = False
        self.thread.join(2)
        self.srv.close()
        if bpy.app.timers.is_registered(self.timer):
            bpy.app.timers.unregister(self.timer)
        while not self.jobs.empty():
            self.jobs.get()[1].put({"ok": False, "output": "bridge stopped"})

    # Main thread: bpy may only be used here.
    def run_jobs(self):
        while not self.jobs.empty():
            code, reply = self.jobs.get()
            out = io.StringIO()
            ok = True
            try:
                with contextlib.redirect_stdout(out):
                    exec(compile(code, "<bridge>", "exec"), {"bpy": bpy, "__name__": "__bridge__"})
            except BaseException:  # incl. SystemExit, which must not close Blender
                ok = False
                out.write(traceback.format_exc())
            reply.put({"ok": ok, "output": out.getvalue()})
        return 0.05

    def _serve(self):
        while self.running:
            try:
                conn, _ = self.srv.accept()
            except TimeoutError:
                continue
            except OSError:
                return
            conn.settimeout(None)
            threading.Thread(target=self._handle, args=(conn,), daemon=True).start()

    def _handle(self, conn):
        with conn, contextlib.suppress(OSError):
            data = bytearray()
            while not data.endswith(END):
                chunk = conn.recv(65536)
                if not chunk:
                    break
                data += chunk
            try:
                code = json.loads(data.rstrip(END).decode("utf-8"))["code"]
            except Exception as e:
                answer = {"ok": False, "output": "bad request: %s" % e}
            else:
                reply = queue.Queue()
                self.jobs.put((code, reply))
                answer = reply.get()
            conn.sendall(json.dumps(answer).encode("utf-8"))


def register():
    unregister()  # running the file again restarts the bridge
    try:
        bpy._blackmoor_bridge2 = Bridge()
    except OSError as e:
        print("Blackmoor bridge could NOT start, port %d is in use "
              "(another Blender window or another Blender MCP add-on?): %s" % (PORT, e))
    else:
        print("Blackmoor bridge listening on %s:%d" % (HOST, PORT))


def unregister():
    old = getattr(bpy, "_blackmoor_bridge2", None)
    if old:
        old.stop()
        bpy._blackmoor_bridge2 = None


# Run Script / exec(open(...).read()); as an add-on Blender calls register() itself.
if __name__ == "__main__":
    register()
