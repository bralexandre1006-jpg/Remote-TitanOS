#!/usr/bin/env python3
"""
Remote-TitanOS - script de preuve.

Teste ce que ta TV Philips Titan OS autorise sur le reseau, et jette les bases
de l'appli telecommande/lanceur.

Usage :
    pip install requests paho-mqtt
    python3 probe.py 192.168.1.4            # diagnostic complet + pairing guide
    python3 probe.py 192.168.1.4 --apps     # liste les apps installees (apres pairing)
    python3 probe.py 192.168.1.4 --launch netflix
    python3 probe.py 192.168.1.4 --key Standby   # eteindre (veille)
    python3 probe.py 192.168.1.4 --on            # allumer (Wake-on-LAN)

Les identifiants de pairing sont enregistres dans ~/.remote-titanos/
"""

from __future__ import annotations

import base64
import hashlib
import hmac
import json
import socket
import ssl
import struct
import sys
import tempfile
import threading
import time
import uuid
from pathlib import Path

CONFIG_DIR = Path.home() / ".remote-titanos"
JS_CRED = CONFIG_DIR / "jointspace.json"
MQTT_CRED = CONFIG_DIR / "titan_mqtt.json"

# Cle partagee JointSpace v6 (publique, celle qui marche sur Titan OS - via ha-philipsjs)
JS_SHARED_KEY = base64.b64decode(
    "ZmVay1EQVFOaZhwQ4Kv81ypLAZNczV9sG4KkseXWn1NEk6cXmPKO/MCa9sryslvLCFMnNe4Z4CPXzToowvhHvA=="
)

# CA racine Titanos (certificat du serveur MQTT :8883)
TITAN_CA = """-----BEGIN CERTIFICATE-----
MIIFszCCA5ugAwIBAgIUKKf5oPbMLyZOQKygD5UL0iixNVowDQYJKoZIhvcNAQEL
BQAwYTELMAkGA1UEBhMCRVMxEjAQBgNVBAgMCUJhcmNlbG9uYTESMBAGA1UEBwwJ
QmFyY2Vsb25hMRAwDgYDVQQKDAdUaXRhbk9TMRgwFgYDVQQDDA9UaXRhbm9zIFJv
b3QgQ0EwHhcNMjQxMTE4MDg0MjM3WhcNNDYxMDE0MDg0MjM3WjBhMQswCQYDVQQG
EwJFUzESMBAGA1UECAwJQmFyY2Vsb25hMRIwEAYDVQQHDAlCYXJjZWxvbmExEDAO
BgNVBAoMB1RpdGFuT1MxGDAWBgNVBAMMD1RpdGFub3MgUm9vdCBDQTCCAiIwDQYJ
KoZIhvcNAQEBBQADggIPADCCAgoCggIBALUdzSkFl/+utLPy1TcOWo951L+ACx5J
fRu+kpso3RBu59YGFeWsj+N2VQ633qWeNB1HwawbwLmtrt5dLHQQzC8UsAf6XJnG
3ritoJV0bIA3GFYhgQ2sLYZv1Y1lWsSSxMGDbJU/y8+iWTUhvKVCN9flUSYnpoZw
VCvKBpLh7rBm53zTP2TvUCCakZmey7C2zIRXmWj/gLbHbxXqKB44xjKp1Y9Gy5Qt
vKOHxY61W+hhKOuaaSTbV+I/EitILzjm3bh8RytPP+HZsXgEdPj7izwLkzoSXKGW
b0v1qnNtu8SP7t9/tSpbAMOUmcR9hTVJ2Fl57CnT/4otFVjXirMd6RvsxRvBpdBL
qawO4h1nG+GIQdkqKaI7q8hrXqZa5pwnqttzei16T8LzUw6BxM9eJziykahfKork
kCm27u9+b1ABrTMjrPtyRXuzaN7c8Id/3ILetn+ErGzyNd2P1Ey8yTyc5sPsVFdJ
dRQ1MLN4igoDr8iVc6ODkzJq8y9pM3q2QLAwkY7rXx/UWt9CIhFBwL2aedEUBAQ1
04aJIYjo5E6QzGUu6ATKg3K8Rhnw55N9YINPOnWJS7OXIy0We4EwYHBKI0yzxSzw
QrAl7hYOxfe3RbjBDnjx8kUVUmJXVihtOXLcxvA53ZChP2HSLCieBlibxiKcFKff
zdeTwsBZWgClAgMBAAGjYzBhMB0GA1UdDgQWBBQu2FmLX8AfqTYuaCvnZEOemgSs
MjAfBgNVHSMEGDAWgBQu2FmLX8AfqTYuaCvnZEOemgSsMjAPBgNVHRMBAf8EBTAD
AQH/MA4GA1UdDwEB/wQEAwIBBjANBgkqhkiG9w0BAQsFAAOCAgEATvARxcgSy/i3
/sX0IL1sIwkvP/Orv3Hofj0rBuW/zwB/xu+g+i5n121GsTXDefgpspfUCIjcfMWg
jj4MYQKs0xwSaiWdIeHvWe6z4SWz/2r/Tly2tRsdfs71g3V62OZFlldYHAglqAS+
AmGevi2CPPqXHWoKZgvH4iuPKuwaTyHYh6BizcJlJaXsFn7FUwU7uQn8B7mZJACm
EDhtBEO/7RvqJy8uTe8q6LYkT36mfySYx3JUBjEVMRcir+YNILomqfBVxBUYLakY
9ES95o1/aUMGLekwDnBiNNCfXEyrLeZrq0RNm6Uua9h+VOTuL118DuK6QQZceeQM
oDoOCH6h52n9A2l/67VpfsEbV5AcaSxpA9xpMwd3iNy7E4XmsEyPheZnVf8gHDMi
VsAhOPGYuJD1yEsOl6LnDvtUdpHnSC/KBzYajToaWt2d4p6SRGNT0gP1qk39A3mv
t5X7NUEc1/TiZN3owYAdV35YzqhDYnJKsjSVw2Uh3UzYzY99cDdqsOUNOOKJWSWX
0b7XRSEh94j9a2zRi08pS1WJWve1VdgUuxXZLpjBb9oXIseMiLQIcdYcemUP+KCt
9AUaeZ36gOXeK5kFHEONPS01gt4+I1JPL/grmry54AyHK/CrqxsM7Tzp0UNe1NdI
MEEK6k/nerFuPlrcS37OXQVgLqKTAdY=
-----END CERTIFICATE-----
"""

KEYCODES = {
    "Confirm": 352, "Back": 158, "Home": 102,
    "CursorUp": 103, "CursorDown": 108, "CursorLeft": 105, "CursorRight": 106,
    "VolumeUp": 115, "VolumeDown": 114, "Mute": 113, "Standby": 116,
    "Play": 207, "Pause": 119, "PlayPause": 164, "Stop": 128,
    "Options": 357, "QuickMenu": 139, "Source": 394, "TvGuide": 365,
    "ChannelStepUp": 402, "ChannelStepDown": 403,
    "Next": 163, "Previous": 165, "FastForward": 208, "Rewind": 168, "Info": 358,
    "WatchTV": 377,
}


def _save(path, data):
    CONFIG_DIR.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2))
    path.chmod(0o600)


# ----------------------------------------------------------------- port scan
def port_open(host, port, timeout=2.0):
    try:
        with socket.create_connection((host, port), timeout):
            return True
    except OSError:
        return False


# ----------------------------------------------------------------- JointSpace
def js_system(host):
    import requests
    import urllib3
    urllib3.disable_warnings(urllib3.exceptions.InsecureRequestWarning)
    r = requests.get(f"https://{host}:1926/6/system", verify=False, timeout=6)
    r.raise_for_status()
    return r.json()


def js_pair(host):
    import requests
    import urllib3
    from requests.auth import HTTPDigestAuth
    urllib3.disable_warnings(urllib3.exceptions.InsecureRequestWarning)

    import secrets
    device_id = secrets.token_hex(16)
    spec = {"device_name": "phone", "device_os": "Android", "type": "native",
            "id": device_id, "app_id": "app.id", "app_name": "RemoteTitanOS"}
    access = {"scope": ["read", "write", "control"]}
    try:
        access["featuring"] = js_system(host).get("featuring")
    except Exception:
        pass
    r = requests.post(f"https://{host}:1926/6/pair/request",
                      json={"access": access, "device": spec}, verify=False, timeout=8)
    r.raise_for_status()
    d = r.json()
    if d.get("error_id") not in (None, "SUCCESS"):
        raise RuntimeError(f"pair/request: {d}")
    ts, temp_key = d["timestamp"], d["auth_key"]

    pin = input("  PIN affiche sur la TV : ").strip()
    h = hmac.new(JS_SHARED_KEY, digestmod=hashlib.sha1)
    h.update(str(ts).encode()); h.update(str(pin).encode())
    sig = base64.b64encode(h.digest()).decode()
    payload = {"auth": {"auth_appId": "1", "auth_timestamp": ts,
                        "auth_signature": sig, "pin": str(pin)}, "device": spec}
    r = requests.post(f"https://{host}:1926/6/pair/grant", json=payload,
                      auth=HTTPDigestAuth(device_id, temp_key), verify=False, timeout=8)
    r.raise_for_status()
    d = r.json()
    if d.get("error_id") not in (None, "SUCCESS"):
        raise RuntimeError(f"pair/grant: {d}")
    _save(JS_CRED, {"host": host, "device_id": device_id, "auth_key": temp_key})
    return device_id, temp_key


def js_key(host, key):
    import requests
    import urllib3
    from requests.auth import HTTPDigestAuth
    urllib3.disable_warnings(urllib3.exceptions.InsecureRequestWarning)
    c = json.loads(JS_CRED.read_text())
    r = requests.post(f"https://{host}:1926/6/input/key", json={"key": key},
                      auth=HTTPDigestAuth(c["device_id"], c["auth_key"]), verify=False, timeout=6)
    return r.status_code


# ----------------------------------------------------------------- Titan MQTT
class Titan:
    def __init__(self, host, username=None, password=None):
        import paho.mqtt.client as mqtt
        self.host = host
        self.username = username
        self.password = password
        self._waiters = {}
        self._connected = threading.Event()
        self.challenge = None
        caf = tempfile.NamedTemporaryFile("w", suffix=".crt", delete=False)
        caf.write(TITAN_CA); caf.flush()
        cid = "eos-" + (username or uuid.uuid4().hex)
        self.c = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=cid, protocol=mqtt.MQTTv5)
        ctx = ssl.create_default_context(cafile=caf.name)
        ctx.check_hostname = False
        self.c.tls_set_context(ctx)
        if username:
            self.c.username_pw_set(username, password)
        self.c.on_connect = lambda *a: self._connected.set()
        self.c.on_message = self._on_message

    @classmethod
    def load(cls, host):
        d = json.loads(MQTT_CRED.read_text())
        return cls(d["host"], d["username"], d["password"])

    def connect(self):
        self.c.connect(self.host, 8883, keepalive=30)
        self.c.loop_start()
        if not self._connected.wait(8):
            raise RuntimeError("MQTT connect timeout")
        return self

    def close(self):
        self.c.loop_stop(); self.c.disconnect()

    def _on_message(self, c, u, m):
        w = self._waiters.get(m.topic)
        if w:
            w[1].append(m.payload.decode(errors="replace")); w[0].set()

    def request(self, topic, payload, timeout=6):
        from paho.mqtt.packettypes import PacketTypes
        from paho.mqtt.properties import Properties
        rt = f"{topic}/{uuid.uuid4()}"
        ev = threading.Event()
        self._waiters[rt] = (ev, [])
        self.c.subscribe(rt, qos=0)
        time.sleep(0.3)
        props = Properties(PacketTypes.PUBLISH)
        props.ResponseTopic = rt
        props.CorrelationData = rt.encode()
        data = b"" if payload is None else json.dumps(payload).encode()
        self.c.publish(topic, data, qos=0, properties=props)
        ev.wait(timeout)
        res = self._waiters.pop(rt)[1]
        if not res:
            raise RuntimeError(f"{topic}: pas de reponse")
        return json.loads(res[0])

    def publish(self, topic, payload):
        self.c.publish(topic, json.dumps(payload).encode(), qos=0)

    def pair_start(self):
        r = self.request("pairing/start", {"type": "mobile"})
        if "data" not in r:
            raise RuntimeError(f"pairing/start: {r}")
        self.challenge = r["data"]["challenge"]

    def pair_finish(self, pin):
        username = str(uuid.uuid4())
        result = hmac.new(pin.encode(), self.challenge.encode(), hashlib.sha256).hexdigest()
        r = self.request("pairing/finish", {"username": username, "challenge_result": result})
        if "data" not in r:
            raise RuntimeError(f"pairing/finish: {r}")
        self.username = r["data"].get("username", username)
        self.password = r["data"]["password"]
        _save(MQTT_CRED, {"host": self.host, "username": self.username, "password": self.password})

    def installed_apps(self):
        r = self.request("proxy", {
            "endpoint": "/v1/me/user_apps", "method": "GET", "headers": {},
            "query_params": {"page": "1", "per_page": "50"}, "authenticated": True, "api": "gaea"})
        body = r["data"]["body"]
        body = json.loads(body) if isinstance(body, str) else body
        return [e["app"] for e in body.get("collection", [])]

    def apps_raw(self):
        r = self.request("proxy", {
            "endpoint": "/v1/me/user_apps", "method": "GET", "headers": {},
            "query_params": {"page": "1", "per_page": "50"}, "authenticated": True, "api": "gaea"})
        body = r["data"]["body"]
        return json.loads(body) if isinstance(body, str) else body

    def info(self, timeout=6):
        """Lit le message retenu 'info' : liste les topics supportes par ce firmware."""
        import threading as _t
        ev = _t.Event()
        box = []
        self._waiters["info"] = (ev, box)
        self.c.subscribe("info", qos=0)
        ev.wait(timeout)
        self._waiters.pop("info", None)
        return box[0] if box else None

    def try_topic(self, topic, payload):
        try:
            return self.request(topic, payload, timeout=6)
        except Exception as e:
            return f"<{e}>"

    def launch(self, app_code, url):
        return self.request("deeplink", {"app_code": app_code, "url": url})

    def key(self, name):
        self.publish("rc", {"key_code": KEYCODES[name]})


# ----------------------------------------------------------------- Wake-on-LAN
def wol(mac):
    mac = mac.replace(":", "").replace("-", "")
    pkt = b"\xff" * 6 + bytes.fromhex(mac) * 16
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    s.sendto(pkt, ("255.255.255.255", 9))
    s.close()


# ----------------------------------------------------------------- main
def diagnostic(host):
    print(f"\n== Diagnostic de {host} ==\n")
    ports = {1925: "JointSpace (HTTP)", 1926: "JointSpace (HTTPS)",
             8883: "Titan MQTT (apps/touches)", 56789: "DIAL (YouTube/Netflix)",
             7788: "DevTools Chromium"}
    for p, name in ports.items():
        print(f"  [{'OUVERT' if port_open(host, p) else 'ferme '}] {p:5d}  {name}")

    print("\n-- Infos TV (JointSpace) --")
    try:
        s = js_system(host)
        print(f"  Modele : {s.get('name')}  |  pays : {s.get('country')}")
        api = s.get("api_version", {})
        print(f"  API JointSpace v{api.get('Major')}.{api.get('Minor')}.{api.get('Patch')}"
              f"  |  pairing : {s.get('featuring', {}).get('systemfeatures', {}).get('pairing_type')}")
    except Exception as e:
        print(f"  (non lu : {e})")

    if not port_open(host, 8883):
        print("\n!! Port 8883 ferme : le lancement d'apps via MQTT n'est pas dispo.")
        print("   La TV doit etre ALLUMEE. Rallume-la et relance.")
        return

    print("\n-- Pairing Titan MQTT (lancement d'apps) --")
    if MQTT_CRED.exists():
        print("  Deja paire (identifiants trouves).")
    else:
        print("  Un code a 4 chiffres va s'afficher sur la TV.")
        t = Titan(host).connect()
        t.pair_start()
        pin = input("  Code affiche sur la TV : ").strip()
        t.pair_finish(pin)
        t.close()
        print("  OK, paire.")

    print("\n-- Apps installees sur la TV --")
    try:
        t = Titan.load(host).connect()
        apps = t.installed_apps()
        for a in apps:
            print(f"    {a.get('code',''):18s} {a.get('name',''):22s} {a.get('url','')}")
        t.close()
        print(f"\n  => {len(apps)} apps lancables. Tout fonctionne.")
    except Exception as e:
        print(f"  (echec liste apps : {e})")

    print("\n-- Pairing JointSpace (touches/power fiables) --")
    if JS_CRED.exists():
        print("  Deja paire.")
    else:
        try:
            print("  Un 2e code va s'afficher sur la TV.")
            js_pair(host)
            print("  OK, paire.")
        except Exception as e:
            print(f"  (echec : {e})")

    print("\nTermine. Note l'adresse MAC de ta TV pour le Wake-on-LAN (allumage).")


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__); return
    host = args[0]
    if "--apps" in args:
        t = Titan.load(host).connect()
        for a in t.installed_apps():
            print(f"{a.get('code',''):18s} {a.get('name',''):22s} {a.get('url','')}")
        t.close()
    elif "--launch" in args:
        code = args[args.index("--launch") + 1]
        t = Titan.load(host).connect()
        app = next(a for a in t.installed_apps() if a.get("code") == code)
        print(t.launch(app["code"], app["url"]))
        t.close()
    elif "--info" in args:
        t = Titan.load(host).connect()
        print("== topics supportes (info) ==")
        print(t.info())
        t.close()
    elif "--appsraw" in args:
        t = Titan.load(host).connect()
        data = t.apps_raw()
        coll = data.get("collection", [])
        print(f"== {len(coll)} apps, structure complete de la 1ere ==")
        if coll:
            print(json.dumps(coll[0], indent=2, ensure_ascii=False))
        t.close()
    elif "--trylaunch" in args:
        code = args[args.index("--trylaunch") + 1]
        t = Titan.load(host).connect()
        app = next((a for a in t.installed_apps() if a.get("code") == code), {})
        code, url, aid = app.get("code"), app.get("url"), app.get("id")
        atype, typ = app.get("app_type"), app.get("type")
        print("app:", json.dumps({"id": aid, "code": code, "url": url, "app_type": atype}, ensure_ascii=False))
        variants = [
            ("deeplink", {"app_code": str(aid), "url": url}),
            ("deeplink", {"app_code": code, "url": url, "app_type": atype}),
            ("deeplink", {"app_code": code, "url": url, "type": typ}),
            ("deeplink", {"app_code": code, "url": ""}),
            ("deeplink", {"app_code": code, "url": url, "market": "BE"}),
            ("deeplink", {"app_code": str(aid), "url": url, "app_type": atype}),
            ("deeplink", {"app_code": code, "app_type": atype, "url": url, "id": aid}),
            ("deeplink", {"url": url}),
            ("deeplink", {"app_code": code}),
        ]
        for topic, payload in variants:
            print(f"\n>> {topic}  {json.dumps(payload, ensure_ascii=False)[:90]}")
            print("  <<", t.try_topic(topic, payload))
            time.sleep(0.6)
        t.close()
    elif "--key" in args:
        name = args[args.index("--key") + 1]
        t = Titan.load(host).connect()
        t.key(name); time.sleep(0.5); t.close()
        print(f"Touche {name} envoyee (regarde la TV).")
    elif "--dial" in args:
        import requests
        name = args[args.index("--dial") + 1]
        origins = {"YouTube": "https://www.youtube.com", "YouTubeTV": "https://www.youtube.com",
                   "Netflix": "https://www.netflix.com", "AmazonInstantVideo": None}
        hdr = {}
        if origins.get(name):
            hdr["Origin"] = origins[name]
        try:
            r = requests.post(f"http://{host}:56789/apps/{name}", headers=hdr, timeout=6)
            print(f"DIAL {name}: HTTP {r.status_code}  {r.text[:120]}")
        except Exception as e:
            print(f"DIAL {name}: erreur {e}")
    elif "--on" in args:
        mac = args[args.index("--on") + 1] if args.index("--on") + 1 < len(args) else None
        if not mac:
            print("Usage: --on <MAC> (ex: 38:1b:9e:fa:3c:7a)"); return
        wol(mac); print("Paquet Wake-on-LAN envoye.")
    else:
        diagnostic(host)


if __name__ == "__main__":
    main()
