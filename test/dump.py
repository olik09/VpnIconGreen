"""Sends the module's own requests to the kernel and stores the answers: dump.py REQUESTS DIRECTORY"""
import os, socket, struct, sys

for line in open(sys.argv[1]):
    name, request = line.split()
    with socket.socket(socket.AF_NETLINK, socket.SOCK_RAW, 0) as s:
        s.settimeout(2)
        os.write(s.fileno(), bytes.fromhex(request))  # unconnected, as the module does
        i, done = 0, False
        while not done:
            data = s.recv(65536)
            open(f"{sys.argv[2]}/{name}{i}", "wb").write(data)
            i += 1
            at = 0
            while at < len(data):
                size, kind = struct.unpack_from("=IH", data, at)
                done |= kind in (2, 3)
                at += (size + 3) & ~3
