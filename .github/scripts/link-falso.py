#!/usr/bin/env python3
"""StradaOS Link simulado para las pruebas automáticas (regresión en el emulador).

Se conecta a StradaOS Prueba (por «adb forward tcp:47322 tcp:47322»), firma con la llave de las pruebas
(link-prueba.key: la versión normal de StradaOS NO la acepta, solo StradaOS Prueba) y manda video H.264 de los
archivos link-vertical.h264 / link-horizontal.h264 a 30 cuadros por segundo, como la app real.

Uso: link-falso.py HOST PUERTO ARCHIVO_DE_CONTROL [ARCHIVO_DEL_TOQUE]
El archivo de control dice qué mandar: «v» (celular vertical), «h» (horizontal), «pausa» o «bye» (desconecta y sale).
2.45: anuncia el control táctil (como Link 1.1) y manda su estado (CTRL) según ARCHIVO_DEL_TOQUE: «1» listo (sin
archivo, también), «0» sin activar, «2» el celular no puede. Anota cada toque (TOUCH) y botón (KEY) que recibe.
"""
import os
import socket
import struct
import subprocess
import sys
import tempfile
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
CHALLENGE, AUTH, WELCOME, REJECT = 0x01, 0x02, 0x03, 0x04
CONFIG, FRAME, KEYFRAME, VIEW, DEC_FAIL, FPS = 0x10, 0x11, 0x12, 0x13, 0x14, 0x15
CTRL, TOUCH, KEY, ROTATE, ORIENT = 0x16, 0x17, 0x18, 0x19, 0x1A
PING, PONG, BYE = 0x20, 0x21, 0x30
CAP_TOUCH, CAP_ROTATE = 1, 2
ACTIONS = {0: "abajo", 1: "mover", 2: "arriba", 3: "cancelar"}
KEYS = {1: "atrás", 2: "inicio", 3: "recientes"}


def nals(data):
    """Separa un archivo Annex B en unidades NAL (con su código de inicio)."""
    out, i, n = [], 0, len(data)
    starts = []
    while i + 3 < n:
        if data[i] == 0 and data[i + 1] == 0 and (data[i + 2] == 1 or (data[i + 2] == 0 and data[i + 3] == 1)):
            starts.append(i)
            i += 3 if data[i + 2] == 1 else 4
        else:
            i += 1
    for j, a in enumerate(starts):
        b = starts[j + 1] if j + 1 < len(starts) else n
        hdr = 3 if data[a + 2] == 1 else 4
        out.append((data[a + hdr] & 0x1F, data[a:b]))
    return out


def load(path):
    """Devuelve (sps+pps, [(es_clave, cuadro)]) con un cuadro por NAL de video (un slice por cuadro)."""
    cfg, frames, pend = b"", [], b""
    sps = pps = None
    for t, nal in nals(open(path, "rb").read()):
        if t == 7 and sps is None:
            sps = nal
        elif t == 8 and pps is None:
            pps = nal
        elif t in (7, 8):
            continue
        elif t in (1, 5):
            frames.append((t == 5, pend + nal))
            pend = b""
        else:
            pend += nal            # SEI y demás van con el cuadro siguiente
    return sps + pps, frames


def send(sock, lock, typ, data=b""):
    with lock:
        sock.sendall(struct.pack(">BI", typ, len(data)) + data)


def recv_exact(sock, n):
    b = b""
    while len(b) < n:
        c = sock.recv(n - len(b))
        if not c:
            raise EOFError
        b += c
    return b


def read_msg(sock):
    t, n = struct.unpack(">BI", recv_exact(sock, 5))
    return t, recv_exact(sock, n) if n else b""


def utf(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def sign(msg):
    der = __import__("base64").b64decode(open(os.path.join(HERE, "link-prueba.key")).read())
    with tempfile.TemporaryDirectory() as d:
        k, m, s = os.path.join(d, "k.der"), os.path.join(d, "m.bin"), os.path.join(d, "s.bin")
        open(k, "wb").write(der)
        open(m, "wb").write(msg)
        subprocess.check_call(["openssl", "pkey", "-inform", "DER", "-in", k, "-out", k + ".pem"])
        subprocess.check_call(["openssl", "dgst", "-sha256", "-sign", k + ".pem", "-out", s, m])
        return open(s, "rb").read()


def main():
    host, port, ctl = sys.argv[1], int(sys.argv[2]), sys.argv[3]
    touch_file = sys.argv[4] if len(sys.argv) > 4 else None
    rot_file = sys.argv[5] if len(sys.argv) > 5 else None     # r2: «1» puede girar (o sin archivo), «0» sin permiso

    def rot_can():
        try:
            return (open(rot_file).read().strip() or "1") != "0" if rot_file else True
        except OSError:
            return True

    def ctrl_state():
        try:
            return int(open(touch_file).read().strip() or "1") if touch_file else 1
        except (OSError, ValueError):
            return 1
    videos = {"v": load(os.path.join(HERE, "link-vertical.h264")), "h": load(os.path.join(HERE, "link-horizontal.h264"))}
    sizes = {"v": (352, 768), "h": (768, 352)}
    sock = None
    for _ in range(30):
        try:
            sock = socket.create_connection((host, port), timeout=5)
            break
        except OSError:
            time.sleep(2)
    if sock is None:
        print("link-falso: no se pudo conectar")
        return 1
    sock.settimeout(None)
    sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
    lock = threading.Lock()
    t, d = read_msg(sock)
    if t != CHALLENGE:
        print("link-falso: se esperaba CHALLENGE, llegó", t)
        return 1
    nonce = d[1:33]
    w, h = struct.unpack(">HH", d[33:37])
    name_len = struct.unpack(">H", d[37:39])[0]
    end = 39 + name_len
    caps = struct.unpack(">I", d[end:end + 4])[0] if len(d) >= end + 4 else 0
    print("link-falso: pantalla", d[39:end].decode("utf-8"), w, "x", h, "capacidades", caps)
    device = "Celular de prueba"
    sig = sign(b"SOSL1" + nonce + device.encode("utf-8"))
    send(sock, lock, AUTH, bytes([1]) + utf("prueba") + utf(device) + struct.pack(">H", len(sig)) + sig + struct.pack(">I", CAP_TOUCH | CAP_ROTATE))
    t, d = read_msg(sock)
    if t != WELCOME:
        print("link-falso: rechazado", t, d)
        return 1
    print("link-falso: conectado")
    ctrl = None
    if caps & CAP_TOUCH:
        ctrl = ctrl_state()
        send(sock, lock, CTRL, bytes([ctrl]))
        print("link-falso: control táctil", ctrl)
    land = False

    def orient_state():
        return (1 if rot_can() else 0) | (2 if land else 0)
    orient = None
    if caps & CAP_ROTATE:
        orient = orient_state()
        send(sock, lock, ORIENT, bytes([orient]))
        print("link-falso: giro", orient)

    state = {"view": False, "key": True, "alive": True, "fps": 30}

    def reader():
        try:
            while state["alive"]:
                t, d = read_msg(sock)
                if t == PING:
                    send(sock, lock, PONG, d)
                elif t == VIEW:
                    state["view"] = d[:1] == b"\x01"
                    print("link-falso: panel", "a la vista" if state["view"] else "escondido")
                elif t == KEYFRAME:
                    state["key"] = True
                elif t == FPS:
                    state["fps"] = max(5, min(30, d[0])) if d else 30
                    print("link-falso: la pantalla pide", state["fps"], "cuadros por segundo")
                elif t == DEC_FAIL:
                    print("link-falso: la pantalla no pudo decodificar", struct.unpack(">HH", d))
                elif t == TOUCH and len(d) >= 9:
                    a, x, y, vw, vh = struct.unpack(">BHHHH", d[:9])
                    print("link-falso: toque %s %.3f %.3f (%dx%d) t=%d" % (ACTIONS.get(a, a), x / 65535, y / 65535, vw, vh, int(time.time() * 1000)), flush=True)
                elif t == KEY and d:
                    print("link-falso: tecla", KEYS.get(d[0], d[0]), flush=True)
                elif t == ROTATE and d:
                    state["land"] = d[0] == 1
                    print("link-falso: girar", "horizontal" if d[0] == 1 else "normal", flush=True)
                elif t == BYE:
                    state["alive"] = False
        except Exception as e:
            print("link-falso: lectura terminada", e)
            state["alive"] = False

    threading.Thread(target=reader, daemon=True).start()
    mode, idx, sent_cfg, pts, t0 = None, 0, None, 0, time.time()
    last_ping = 0
    while state["alive"]:
        try:
            want = open(ctl).read().strip() or "v"
        except OSError:
            want = "v"
        if want == "bye":
            send(sock, lock, BYE)
            break
        if want in videos and want != mode:
            mode, idx = want, 0
            sent_cfg = None
        if want in videos:
            cfg, frames = videos[mode]
            if sent_cfg != mode:
                send(sock, lock, CONFIG, struct.pack(">HH", *sizes[mode]) + cfg)
                sent_cfg = mode
                state["key"] = True
            if state["view"]:
                key, fr = frames[idx]
                if state["key"] and not key:          # se salta hasta el próximo cuadro clave
                    while not frames[idx][0]:
                        idx = (idx + 1) % len(frames)
                    key, fr = frames[idx]
                state["key"] = False
                send(sock, lock, FRAME, bytes([1 if key else 0]) + struct.pack(">Q", pts) + fr)
                idx = (idx + 1) % len(frames)
                pts += 1000000 // state["fps"]
        if orient is not None:
            land = state.get("land", False) and rot_can()
            if orient_state() != orient:
                orient = orient_state()
                send(sock, lock, ORIENT, bytes([orient]))
                print("link-falso: giro", orient, flush=True)
        if ctrl is not None and ctrl_state() != ctrl:
            ctrl = ctrl_state()
            send(sock, lock, CTRL, bytes([ctrl]))
            print("link-falso: control táctil", ctrl, flush=True)
        if time.time() - last_ping > 2:
            last_ping = time.time()
            send(sock, lock, PING, struct.pack(">Q", 0))
        time.sleep(1 / state["fps"])
    state["alive"] = False
    sock.close()
    print("link-falso: fin")
    return 0


if __name__ == "__main__":
    sys.exit(main())
