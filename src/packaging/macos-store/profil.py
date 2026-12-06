"""Provisioning-Profil «Mac App Store» über die App-Store-Connect-API holen oder anlegen (Karte 2751).

Aufruf: python3 profil.py <p8-Datei> <key-id> <issuer-id> <ziel.provisionprofile>
Zertifikate kann nur der Accountinhaber erzeugen, Profile darf der Team-Schlüssel (Admin).
"""
import base64, json, sys, time, urllib.request
import jwt

ID = "ch.plaintext.qrrechnung"
NAME = "QR-Rechnung Mac App Store"
p8, kid, iss, ziel = sys.argv[1:5]
tok = jwt.encode({"iss": iss, "iat": int(time.time()), "exp": int(time.time()) + 900, "aud": "appstoreconnect-v1"},
                 open(p8).read(), algorithm="ES256", headers={"kid": kid, "typ": "JWT"})


def api(pfad, daten=None):
    r = urllib.request.Request("https://api.appstoreconnect.apple.com" + pfad,
                               data=json.dumps(daten).encode() if daten else None,
                               headers={"Authorization": "Bearer " + tok, "Content-Type": "application/json"})
    try:
        return json.load(urllib.request.urlopen(r))
    except urllib.error.HTTPError as e:
        sys.exit(f"{pfad}: {e.code} {e.read().decode()}")


bundle = [b for b in api(f"/v1/bundleIds?filter[identifier]={ID}")["data"] if b["attributes"]["identifier"] == ID]
if not bundle:
    sys.exit(f"Bundle-ID {ID} ist nicht registriert")
bid = bundle[0]["id"]
print("Bundle-ID", ID, "Plattform", bundle[0]["attributes"]["platform"])
zert = [c["id"] for t in ("MAC_APP_DISTRIBUTION", "DISTRIBUTION")
        for c in api(f"/v1/certificates?filter[certificateType]={t}&limit=50")["data"]]
if not zert:
    sys.exit("kein Zertifikat «Mac App Distribution» im Team")
for p in api(f"/v1/bundleIds/{bid}/profiles?limit=50")["data"]:
    a = p["attributes"]
    if a["profileType"] == "MAC_APP_STORE" and a["profileState"] == "ACTIVE" and a["name"] == NAME:
        drin = {c["id"] for c in api(f"/v1/profiles/{p['id']}/certificates")["data"]}
        if drin & set(zert):
            print("Profil vorhanden:", a["name"], "gültig bis", a["expirationDate"])
            break
else:
    p = api("/v1/profiles", {"data": {"type": "profiles", "attributes": {"name": NAME, "profileType": "MAC_APP_STORE"},
                                      "relationships": {"bundleId": {"data": {"type": "bundleIds", "id": bid}},
                                                        "certificates": {"data": [{"type": "certificates", "id": z}
                                                                                  for z in zert]}}}})["data"]
    print("Profil angelegt:", p["attributes"]["name"], "gültig bis", p["attributes"]["expirationDate"])
open(ziel, "wb").write(base64.b64decode(p["attributes"]["profileContent"]))
