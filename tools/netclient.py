"""Pemain kedua untuk uji perang di CI: gabung ke room di emulator, siap, lalu menembak sampai selesai."""
import socket
import subprocess
import time


def shot(name):
    with open(f"shots/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, check=True).stdout)


s = socket.create_connection(("127.0.0.1", 47820), timeout=10)
s.sendall(b"JOIN|1|4|0|2\n")
s.settimeout(0.2)
buf = b""
start = time.time()
go = None
hits = 0
shown = False
ready = False
while time.time() - start < 150:
    try:
        data = s.recv(4096)
        if not data:
            raise SystemExit("UJI-PERANG GAGAL: koneksi ditutup host")
        buf += data
    except socket.timeout:
        pass
    while b"\n" in buf:
        line, buf = buf.split(b"\n", 1)
        f = line.decode().split("|")
        if f[0] == "WELCOME" and not ready:
            ready = True
            print("gabung room: ok")
            s.sendall(b"READY|1\n")
        elif f[0] == "PING":
            s.sendall(f"PONG|{f[1]}\n".encode())
        elif f[0] == "GO":
            go = time.time()
            print("perang mulai: ok")
        elif f[0] == "EV" and f[1] == "HIT":
            hits += 1
        elif f[0] == "END":
            print(f"perang selesai: ok, {hits} kena, skor {f[1]}")
            time.sleep(2)
            shot("online-hasil")
            raise SystemExit(0)
    if go and time.time() - go > 8:
        s.sendall(b"SHOT|4|0|0\n")
        if hits >= 2 and not shown:
            shown = True
            shot("online-perang")
raise SystemExit(f"UJI-PERANG GAGAL: waktu habis, {hits} kena")
