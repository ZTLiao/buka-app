"""Run Frida ClientHello capture against an installed Android package."""
import argparse
import json
import subprocess
import sys
import threading
import time
from pathlib import Path

import frida


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--package", default="com.copymanga.app")
    ap.add_argument("--script", default="tools/re/capture_client_hello.js")
    ap.add_argument("--out", default="docs/research/clienthello_original.json")
    ap.add_argument("--seconds", type=int, default=25)
    ap.add_argument("--attach", action="store_true", help="attach to a running process instead of spawn")
    ap.add_argument("--pid", type=int, default=0, help="explicit PID when using --attach")
    ap.add_argument("--tap", action="store_true", help="tap UI to trigger network requests")
    args = ap.parse_args()

    device = frida.get_usb_device(timeout=15)
    print(f"[+] device: {device}", flush=True)
    script_src = Path(args.script).read_text(encoding="utf-8")
    if args.attach:
        session = device.attach(args.pid if args.pid else args.package)
        pid = None
    else:
        pid = device.spawn([args.package])
        session = device.attach(pid)
    script = session.create_script(script_src)
    captured = []

    def on_message(message, data):
        if message.get("type") == "send":
            payload = message.get("payload", {})
            if payload.get("type") == "clienthello":
                captured.append(payload)
                print(f"[+] ClientHello #{len(captured)} len={payload['len']} api={payload['api']}", flush=True)
            elif payload.get("type") == "debug":
                print(f"[d] {payload['api']} len={payload['len']} head={payload['head']}", flush=True)
            else:
                print(f"[+] {payload}", flush=True)
        elif message.get("type") == "error":
            print(f"[!] frida error: {message.get('description')}", flush=True)

    script.on("message", on_message)
    script.load()
    if pid is not None:
        device.resume(pid)

    if args.attach and args.tap:
        def trigger():
            time.sleep(1.0)
            for x, y in [(580, 540), (350, 540), (40, 70), (540, 1030), (60, 1230), (180, 1230)]:
                subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                time.sleep(1.2)
        threading.Thread(target=trigger, daemon=True).start()

    deadline = time.time() + args.seconds
    while time.time() < deadline and len(captured) < 4:
        time.sleep(0.5)
    session.detach()
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(captured, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"[+] wrote {len(captured)} captures to {out}", flush=True)
    return 0 if captured else 1


if __name__ == "__main__":
    sys.exit(main())
