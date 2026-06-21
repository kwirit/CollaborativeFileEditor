"""
Тест collaboration-service WebSocket с поддержкой версионности (OT).

Использование:
    python test_ws.py <docId> <token> [userName]

Пример:
    python test_ws.py 96bb989f-1d90-4953-9e17-43281960fd6c eyJ... [Alice]
"""

import asyncio
import json
import sys
import websockets


async def test():
    doc_id = sys.argv[1]
    token = sys.argv[2]
    user = sys.argv[3] if len(sys.argv) > 3 else "TestUser"
    uri = f"ws://localhost:8083/ws/document/{doc_id}?token={token}"

    print(f"[{user}] Connecting to {uri}...")
    async with websockets.connect(uri) as ws:
        print(f"[{user}] Connected!")

        version = 0
        content = ""

        async def reader():
            nonlocal version, content
            while True:
                try:
                    msg = json.loads(await ws.recv())
                    t = msg.get("type")
                    if t == "DOC_STATE":
                        content = msg.get("content", "")
                        version = msg.get("version", 0)
                        print(f"\n[{user}] DOC_STATE: v={version}, content={repr(content)}")
                    elif t == "DOC_UPDATE":
                        ops = msg.get("ops", [])
                        content = apply_ops(content, ops)
                        version = msg.get("version", version)
                        print(f"\n[{user}] DOC_UPDATE: v={version}, content={repr(content)}")
                    elif t == "ACK":
                        version = msg.get("version", version)
                        print(f"\n[{user}] ACK: v={version}")
                    elif t == "PONG":
                        print(f"\n[{user}] PONG")
                    elif t == "CURSOR_SYNC":
                        cursors = msg.get("cursors", [])
                        print(f"\n[{user}] CURSORS: {len(cursors)} online: {[c.get('userId','')[:6] for c in cursors]}")
                    else:
                        print(f"\n[{user}] UNKNOWN: {msg}")
                except websockets.exceptions.ConnectionClosed:
                    print(f"\n[{user}] Disconnected")
                    break
                except Exception as e:
                    print(f"\n[{user}] Error: {e}")
                    break
                print(f"\n[{user}] Press Enter for menu...", end="", flush=True)

        async def menu_loop():
            nonlocal version, content
            await asyncio.sleep(0.2)
            while True:
                print(f"\n[{user}] Current: v={version}, content={repr(content)}")
                print("  (e)dit  (c)ursor  (p)ing  (q)uit")
                cmd = (await asyncio.get_event_loop().run_in_executor(None, input, "> ")).strip().lower()

                if cmd in ("q", "quit"):
                    await ws.close()
                    break
                elif cmd in ("p", "ping"):
                    await ws.send(json.dumps({"type": "PING"}))
                elif cmd in ("c", "cursor"):
                    pos = int(await asyncio.get_event_loop().run_in_executor(None, lambda: input("  position: ")))
                    await ws.send(json.dumps({"type": "CURSOR", "position": pos}))
                elif cmd in ("e", "edit"):
                    action = (await asyncio.get_event_loop().run_in_executor(
                        None, lambda: input("  (i)nsert / (d)elete: "))).strip().lower()
                    if action == "i":
                        pos = int(await asyncio.get_event_loop().run_in_executor(None, lambda: input("  position: ")))
                        text = await asyncio.get_event_loop().run_in_executor(None, lambda: input("  text: "))
                        ops = [{"type": "INSERT", "position": pos, "text": text}]
                        await ws.send(json.dumps({"type": "EDIT", "version": version, "ops": ops}))
                        print(f"[{user}] EDIT sent at v={version}")
                    elif action == "d":
                        pos = int(await asyncio.get_event_loop().run_in_executor(None, lambda: input("  position: ")))
                        length = int(await asyncio.get_event_loop().run_in_executor(None, lambda: input("  length: ")))
                        ops = [{"type": "DELETE", "position": pos, "length": length}]
                        await ws.send(json.dumps({"type": "EDIT", "version": version, "ops": ops}))
                        print(f"[{user}] EDIT sent at v={version}")

        await asyncio.gather(reader(), menu_loop())


def apply_ops(source, ops):
    sb = list(source or "")
    if ops:
        for op in ops:
            t = op.get("type")
            if t == "INSERT":
                pos = min(op.get("position", 0), len(sb))
                sb[pos:pos] = list(op.get("text", ""))
            elif t == "DELETE":
                start = min(op.get("position", 0), len(sb))
                end = min(start + op.get("length", 0), len(sb))
                sb[start:end] = []
    return "".join(sb)


if __name__ == "__main__":
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(1)
    asyncio.run(test())
