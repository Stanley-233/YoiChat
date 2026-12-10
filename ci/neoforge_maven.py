"""Select NeoForge's own Maven endpoint for the disposable Linux build container."""

import http.client
import ipaddress
import json
from pathlib import Path
import socket
import ssl
import urllib.request


ORIGIN = "maven.neoforged.net"


def reachable(host, address):
    try:
        with socket.create_connection((address, 443), timeout=5) as sock:
            with ssl.create_default_context().wrap_socket(sock, server_hostname=host) as tls:
                tls.sendall(f"HEAD /releases/ HTTP/1.1\r\nHost: {host}\r\nConnection: close\r\n\r\n".encode())
                response = http.client.HTTPResponse(tls)
                response.begin()
                return 200 <= response.status < 400
    except (OSError, http.client.HTTPException):
        return False


def select_host():
    if reachable(ORIGIN, ORIGIN):
        return ORIGIN
    for resolver in ("https://cloudflare-dns.com/dns-query", "https://dns.google/resolve"):
        try:
            request = urllib.request.Request(f"{resolver}?name={ORIGIN}&type=A",
                                             headers={"Accept": "application/dns-json"})
            with urllib.request.urlopen(request, timeout=8) as response:
                answers = json.load(response).get("Answer", [])
        except (OSError, ValueError):
            continue
        for record in answers:
            if record["type"] != 5 or record["name"].rstrip(".") != ORIGIN:
                continue
            host = record["data"].rstrip(".")
            if not host.endswith(".rsc.cdn77.org"):
                continue
            if reachable(host, host):
                return host
            for answer in answers:
                if answer["type"] != 1 or answer["name"].rstrip(".") != host:
                    continue
                address = ipaddress.IPv4Address(answer["data"])
                if address.is_global and reachable(host, str(address)):
                    # This job container is discarded after Gradle exits. Keep TLS hostname verification.
                    with Path("/etc/hosts").open("a") as hosts:
                        hosts.write(f"\n{address} {host}\n")
                    return host
    raise RuntimeError("Neither the NeoForge Maven origin nor its advertised CDN endpoint is reachable")


if __name__ == "__main__":
    print("YOICHAT_NEOFORGE_MAVEN=https://" + select_host())
