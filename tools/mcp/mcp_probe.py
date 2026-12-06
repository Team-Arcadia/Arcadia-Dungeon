#!/usr/bin/env python3
"""Client MCP d'essai, indépendant du mod : parle au serveur de pilotage d'Arcadia Dungeon comme le ferait un
assistant (transport « Streamable HTTP », JSON-RPC 2.0). Bibliothèque standard seulement.

    python tools/mcp/mcp_probe.py --token-file run/config/arcadia_dungeon/mcp-token.txt
    python tools/mcp/mcp_probe.py --url http://127.0.0.1:24484/mcp --token-file ... --out captures/

Le jeu doit tourner, option « Pilotage par un assistant (MCP) » allumée. Le script ne change rien au jeu : il
n'appelle que des outils de lecture (aide, état, listes, captures de la vue 3D si l'Atelier est ouvert). Il vérifie
la poignée de main, la liste des outils (98 outils, schémas fermés, annotations), les refus (jeton, origine, Host
forgé, corps trop gros 413, rafale d'échecs d'authentification 429, outil inconnu, argument hors schéma) et écrit les images reçues dans --out. Code de sortie 0 si tout passe, 1 sinon.

English: stand-alone MCP test client for the mod's assistant-control server (standard library only, read-only
tools). Exit code 0 when every check passes.
"""
import argparse
import base64
import json
import os
import sys
import time
import urllib.error
import urllib.request

PROTOCOL = "2025-06-18"
# Nombre d'outils du serveur de pilotage (docs/MCP.md) : à tenir à jour avec la liste.
TOOLS = 105
# Plafond du corps d'une requête (McpHttpServer.MAX_BODY) et rafale d'échecs d'authentification (AUTH_BURST, puis
# AUTH_PER_SECOND par seconde).
MAX_BODY = 256 * 1024
AUTH_BURST = 10
AUTH_PER_SECOND = 2


class Client:
    def __init__(self, url, token):
        self.url = url
        self.token = token
        self.next_id = 0

    def post(self, message, token=None, extra=None, raw=None):
        """Rend (code HTTP, corps décodé ou None). ``raw`` : corps envoyé tel quel à la place du message."""
        headers = {
            "Content-Type": "application/json",
            "Accept": "application/json, text/event-stream",
            "MCP-Protocol-Version": PROTOCOL,
        }
        bearer = self.token if token is None else token
        if bearer:
            headers["Authorization"] = "Bearer " + bearer
        headers.update(extra or {})
        data = json.dumps(message).encode("utf-8") if raw is None else raw
        request = urllib.request.Request(self.url, data=data, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                body = response.read()
                return response.status, json.loads(body) if body else None
        except urllib.error.HTTPError as error:
            body = error.read()
            try:
                return error.code, json.loads(body) if body else None
            except ValueError:
                return error.code, None
        except (ConnectionError, urllib.error.URLError):
            # Connexion coupée par le serveur avant la réponse (corps refusé en cours d'envoi).
            return 0, None

    def request(self, method, params=None):
        self.next_id += 1
        message = {"jsonrpc": "2.0", "id": self.next_id, "method": method}
        if params is not None:
            message["params"] = params
        status, reply = self.post(message)
        if status != 200 or reply is None:
            raise RuntimeError("%s : HTTP %s %s" % (method, status, reply))
        if reply.get("id") != self.next_id:
            raise RuntimeError("%s : identifiant de réponse inattendu %r" % (method, reply.get("id")))
        return reply

    def call(self, name, arguments=None):
        """Rend (est une erreur, contenus)."""
        reply = self.request("tools/call", {"name": name, "arguments": arguments or {}})
        if "error" in reply:
            return True, [{"type": "text", "text": json.dumps(reply["error"])}]
        return bool(reply["result"].get("isError")), reply["result"].get("content", [])


def text_of(content):
    for item in content:
        if item.get("type") == "text":
            return item["text"]
    return ""


def main():
    parser = argparse.ArgumentParser(description="Client MCP d'essai pour Arcadia Dungeon")
    parser.add_argument("--url", default="http://127.0.0.1:24484/mcp")
    parser.add_argument("--token-file", required=True, help="config/arcadia_dungeon/mcp-token.txt du dossier du jeu")
    parser.add_argument("--out", default="", help="dossier où écrire les images reçues (facultatif)")
    options = parser.parse_args()
    with open(options.token_file, encoding="utf-8") as handle:
        token = handle.read().strip()
    client = Client(options.url, token)
    failures = []

    def check(label, ok, detail=""):
        print("%s  %s%s" % ("ok  " if ok else "FAIL", label, (" : " + detail) if detail else ""))
        if not ok:
            failures.append(label)

    def save(name, content):
        for item in content:
            if item.get("type") == "image" and options.out:
                os.makedirs(options.out, exist_ok=True)
                path = os.path.join(options.out, name)
                with open(path, "wb") as handle:
                    handle.write(base64.b64decode(item["data"]))
                return path
        return ""

    # Poignée de main, comme un client MCP : initialize, notification initialized, tools/list.
    init = client.request("initialize", {"protocolVersion": PROTOCOL, "capabilities": {},
                                         "clientInfo": {"name": "mcp_probe", "version": "1"}})["result"]
    check("initialize", init.get("protocolVersion") == PROTOCOL and "tools" in init.get("capabilities", {}),
          "%s %s" % (init.get("serverInfo", {}).get("name"), init.get("serverInfo", {}).get("version")))
    status, _ = client.post({"jsonrpc": "2.0", "method": "notifications/initialized"})
    check("notifications/initialized acceptée", status == 202, "HTTP %s" % status)
    check("ping", client.request("ping").get("result") == {})

    tools = client.request("tools/list")["result"]["tools"]
    names = [tool["name"] for tool in tools]
    check("tools/list : %d outils, noms uniques" % TOOLS, len(tools) == TOOLS and len(set(names)) == len(names),
          "%d outils" % len(tools))
    weak = sorted(tool["name"] for tool in tools
                  if len(tool.get("description", "")) < 40
                  or tool["inputSchema"].get("type") != "object"
                  or tool["inputSchema"].get("additionalProperties") is not False
                  or not isinstance(tool.get("annotations", {}).get("readOnlyHint"), bool)
                  or not isinstance(tool.get("annotations", {}).get("destructiveHint"), bool))
    check("chaque outil a une description, un schéma fermé et ses annotations", not weak, ", ".join(weak))
    read_only = sorted(tool["name"] for tool in tools if tool["annotations"]["readOnlyHint"])
    destructive = sorted(tool["name"] for tool in tools if tool["annotations"]["destructiveHint"])
    check("aucun outil à la fois lecture seule et destructif", not set(read_only) & set(destructive))
    print("      lecture seule (%d) : %s" % (len(read_only), ", ".join(read_only)))
    print("      destructifs (%d) : %s" % (len(destructive), ", ".join(destructive)))
    forbidden = [name for name in names if name in ("run_command", "execute", "eval", "read_file", "write_file")]
    check("aucun outil de commande libre ou de fichier", not forbidden, ", ".join(forbidden))

    # Refus : jeton, origine, outil inconnu, argument hors schéma.
    listing = {"jsonrpc": "2.0", "id": 1, "method": "tools/list"}
    check("sans jeton : 401", client.post(listing, token="")[0] == 401)
    check("mauvais jeton : 401", client.post(listing, token="0" * 64)[0] == 401)
    check("origine web : 403", client.post(listing, extra={"Origin": "https://example.com"})[0] == 403)
    # Host forgé (ré-aiguillage DNS) : refusé même avec le bon jeton.
    check("Host forgé : 403", client.post(listing, extra={"Host": "evil.example.com"})[0] == 403)
    check("Host forgé au nom voisin : 403", client.post(listing, extra={"Host": "localhost.example.com:24484"})[0]
          == 403)
    # Corps au-delà du plafond, avec le bon jeton : 413.
    big = json.dumps({"jsonrpc": "2.0", "id": 1, "method": "ping", "params": {"pad": "x" * (MAX_BODY + 1024)}})
    status = client.post(None, raw=big.encode("utf-8"))[0]
    check("corps trop gros : 413", status == 413, "HTTP %s" % status)
    # Rafale d'échecs d'authentification : 429 au-delà du seau, sans priver le vrai client de son débit.
    codes = [client.post(listing, token="0" * 64)[0] for _ in range(AUTH_BURST + 6)]
    check("rafale sans le bon jeton : 429", 429 in codes and set(codes) <= {401, 429},
          "%d x 401, %d x 429" % (codes.count(401), codes.count(429)))
    check("le vrai client répond pendant la rafale refusée", client.post(listing)[0] == 200)
    # Le seau des échecs se remplit avant la suite (d'autres contrôles attendent des 401).
    time.sleep(AUTH_BURST / AUTH_PER_SECOND + 0.5)
    is_error, content = client.call("run_command", {"command": "op @a"})
    check("outil inconnu refusé", is_error, text_of(content)[:80])
    is_error, content = client.call("model_spawn", {"id": "x; op @a"})
    check("argument hors motif refusé", is_error, text_of(content)[:80])
    is_error, content = client.call("help", {"topic": "limits", "extra": 1})
    check("propriété inconnue refusée", is_error, text_of(content)[:80])

    # Appels de lecture.
    is_error, content = client.call("help")
    helped = {} if is_error else json.loads(text_of(content))
    humanoid = [bone["name"] for bone in helped.get("templates", {}).get("humanoid", {}).get("bones", [])]
    check("help : os du gabarit humanoïde et états par type", "arm_r" in humanoid and "states" in helped,
          ", ".join(humanoid))
    is_error, content = client.call("game_state")
    state = {} if is_error else json.loads(text_of(content))
    check("game_state", not is_error and "in_world" in state,
          "écran %s, en jeu %s" % (state.get("screen"), state.get("in_world")))
    is_error, content = client.call("atelier_list")
    listed = {} if is_error else json.loads(text_of(content))
    check("atelier_list", not is_error and len(listed.get("builtin", [])) > 0,
          "%d modèles du mod, %d personnalisés" % (len(listed.get("builtin", [])), len(listed.get("custom", []))))
    if state.get("atelier", {}).get("open"):
        is_error, content = client.call("atelier_tree")
        tree = {} if is_error else json.loads(text_of(content))
        check("atelier_tree", not is_error and "bones" in tree,
              "%s : %d os, %d cubes" % (tree.get("id"), len(tree.get("bones", [])), tree.get("cube_count", -1)))
        is_error, content = client.call("atelier_view_sheet", {"cell_width": 240})
        path = save("probe-sheet.png", content)
        info = {} if is_error else json.loads(text_of(content))
        image = [item for item in content if item.get("type") == "image"]
        png = base64.b64decode(image[0]["data"]) if image else b""
        check("atelier_view_sheet : image PNG de plusieurs angles", not is_error and png[:8] == b"\x89PNG\r\n\x1a\n"
              and len(info.get("cells", [])) == 5,
              "%sx%s, %d octets%s" % (info.get("width"), info.get("height"), len(png), (", " + path) if path else ""))
        is_error, content = client.call("atelier_tree", {})
        check("éditeur intact après la capture", not is_error)
        # Compositeur d'actions (lot FX4) : attaques prêtes proposées, annonce au sol de chaque coup (lecture seule).
        is_error, content = client.call("atelier_action_state")
        acted = {} if is_error else json.loads(text_of(content))
        ready = acted.get("ready_attacks", [])
        check("atelier_action_state : attaques prêtes et annonces des coups", not is_error and len(ready) >= 4
              and all(name in acted.get("templates", []) for name in ready) and "hit_announces" in acted,
              ", ".join(ready))
    else:
        print("      (Atelier fermé : atelier_tree et atelier_view_sheet non essayés)")

    print("%d contrôle(s) en échec" % len(failures) if failures else "tous les contrôles passent")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
