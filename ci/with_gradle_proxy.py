"""Run the candidate build and its Java subprocesses through the CI dependency proxy."""

import os
from pathlib import Path
import socket
import subprocess
import sys
from tempfile import TemporaryDirectory
from urllib.parse import urlsplit


def select_proxy(env):
    checked = set()
    for name in ("YOICHAT_CI_PROXY", "https_proxy", "HTTPS_PROXY", "http_proxy", "HTTP_PROXY"):
        proxy = env.get(name)
        if not proxy or proxy in checked:
            continue
        checked.add(proxy)
        url = urlsplit(proxy)
        if url.scheme != "http" or not url.hostname or url.username or url.password:
            raise ValueError(f"{name} requires an HTTP proxy without embedded credentials")
        try:
            with socket.create_connection((url.hostname, url.port or 80), timeout=5):
                print(f"Using the dependency proxy from {name}", flush=True)
                return proxy
        except OSError:
            print(f"The dependency proxy supplied by {name} is unreachable from this runner", flush=True)
    if checked:
        raise SystemExit("No configured dependency proxy is reachable from the job container")
    return None


def run(command):
    env = os.environ.copy()
    proxy = select_proxy(env)
    env.pop("YOICHAT_CI_PROXY", None)
    if not proxy:
        return subprocess.call(command, env=env)
    url = urlsplit(proxy)

    bypass = env.get("no_proxy") or env.get("NO_PROXY", "")
    hosts = ["localhost", "127.*", "[::1]"]
    for item in bypass.split(","):
        item = item.strip()
        if item and "/" not in item:
            hosts.extend([item[1:], "*" + item] if item.startswith(".") else [item])
    properties = [f"-Dhttp.nonProxyHosts={'|'.join(hosts)}"]
    for scheme in ("http", "https"):
        env[scheme + "_proxy"] = env[scheme.upper() + "_PROXY"] = proxy
        properties.extend([f"-D{scheme}.proxyHost={url.hostname}", f"-D{scheme}.proxyPort={url.port or 80}"])

    with TemporaryDirectory() as directory:
        args = Path(directory) / "proxy.args"
        args.write_text("\n".join(properties) + "\n", encoding="utf-8")
        env["JDK_JAVA_OPTIONS"] = (env.get("JDK_JAVA_OPTIONS", "") + f' @"{args}"').strip()
        return subprocess.call(command, env=env)


if __name__ == "__main__":
    sys.exit(run(sys.argv[1:]))
