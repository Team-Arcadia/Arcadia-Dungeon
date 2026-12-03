#!/usr/bin/env python3
"""Essai du pilotage MCP contre un serveur dédié de développement.

Prouve que le MCP (client seulement) ne dépend pas du serveur intégré : lance le serveur dédié du mod
(``:neoforge:runMcpServer``, dossier ``run/mcp-dedicated``), le rend joignable sur la boucle locale seulement,
met le joueur de l'auto-test opérateur (ops.json, UUID hors ligne), lance le client d'auto-test connecté dessus
(``-Pselftest=mcp_dedicated``) qui déroule ``tools/mcp/mcp_probe.py`` et les outils de débogage, puis arrête le
serveur par RCON.

Usage (depuis la racine du dépôt) :

    python tools/mcp/dedicated_trial.py [--port 25599] [--rcon-port 25598] [--player Dev]

Le dossier ``run/mcp-dedicated`` appartient à l'essai : ``server.properties`` y est réécrit à chaque lancement
(boucle locale, hors ligne, RCON au mot de passe tiré au hasard), le monde d'essai y reçoit
``debugCommands = true``. Le contrat de licence du serveur n'est jamais accepté par ce script : il reprend
``run/server/eula.txt`` seulement si l'utilisateur l'y a déjà accepté, sinon il s'arrête en le disant.

Bibliothèque standard seulement. Code de sortie : 0 si l'auto-test passe, 1 sinon, 2 si l'essai n'a pas pu démarrer.
"""

import argparse
import hashlib
import json
import os
import re
import secrets
import socket
import struct
import subprocess
import sys
import time
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def gradlew():
    return str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))


class Rcon:
    """Client RCON minimal (protocole Source) : authentification puis commandes."""

    def __init__(self, port, password, timeout=10):
        self.sock = socket.create_connection(("127.0.0.1", port), timeout=timeout)
        self.next = 1
        if self.request(3, password)[0] == -1:
            raise RuntimeError("mot de passe RCON refusé")

    def request(self, kind, body):
        ident = self.next
        self.next += 1
        data = struct.pack("<ii", ident, kind) + body.encode("utf-8") + b"\x00\x00"
        self.sock.sendall(struct.pack("<i", len(data)) + data)
        size = struct.unpack("<i", self.read(4))[0]
        payload = self.read(size)
        got, _ = struct.unpack("<ii", payload[:8])
        return got, payload[8:-2].decode("utf-8", "replace")

    def read(self, n):
        out = b""
        while len(out) < n:
            chunk = self.sock.recv(n - len(out))
            if not chunk:
                raise ConnectionError("connexion RCON fermée")
            out += chunk
        return out

    def command(self, text):
        return self.request(2, text)[1]

    def close(self):
        self.sock.close()


def kill_tree(process):
    """Arrête un processus lancé par gradlew et ses enfants.

    Sous Windows, ``terminate()`` ne tue que ``gradlew.bat`` : le Java enfant (serveur ou client de jeu) resterait
    orphelin. ``taskkill /T`` tue l'arbre entier. Ailleurs, le processus mène son propre groupe (voir ``spawn``) et
    c'est le groupe qui reçoit le signal."""
    if process.poll() is not None:
        return
    try:
        if os.name == "nt":
            subprocess.run(["taskkill", "/PID", str(process.pid), "/T", "/F"], stdout=subprocess.DEVNULL,
                           stderr=subprocess.DEVNULL, check=False)
        else:
            import signal
            os.killpg(os.getpgid(process.pid), signal.SIGTERM)
    except OSError:
        process.terminate()
    try:
        process.wait(timeout=30)
    except subprocess.TimeoutExpired:
        process.kill()


def spawn(command, log):
    """Lance une tâche gradlew dans son propre groupe de processus, sortie dans ``log``."""
    extra = {"creationflags": subprocess.CREATE_NEW_PROCESS_GROUP} if os.name == "nt" else {"start_new_session": True}
    return subprocess.Popen(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                            **extra)


def forget_password(folder):
    """Retire le mot de passe RCON de server.properties et coupe RCON : rien d'utilisable ne reste sur le disque."""
    file = folder / "server.properties"
    if not file.is_file():
        return
    text = file.read_text(encoding="utf-8")
    text = re.sub(r"(?m)^rcon\.password=.*$", "rcon.password=", text)
    text = re.sub(r"(?m)^enable-rcon=.*$", "enable-rcon=false", text)
    file.write_text(text, encoding="utf-8")


def offline_uuid(name):
    """UUID d'un joueur hors ligne, calculé comme le jeu (UUID v3 de « OfflinePlayer:<nom> »)."""
    return str(uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + name).encode("utf-8")).digest(), version=3))


def write_ops(folder, player):
    """Opérateurs du serveur d'essai : le joueur de l'auto-test par son UUID hors ligne, ou personne.

    La commande ``op <nom>`` ne convient pas : elle résout le nom auprès des comptes en ligne et donnerait le droit à
    un autre UUID que celui du client hors ligne."""
    ops = [] if player is None else [{"uuid": offline_uuid(player), "name": player, "level": 4,
                                      "bypassesPlayerLimit": False}]
    (folder / "ops.json").write_text(json.dumps(ops, indent=2), encoding="utf-8")


def prepare(folder, port, rcon_port, password, player):
    folder.mkdir(parents=True, exist_ok=True)
    eula = ROOT / "run" / "server" / "eula.txt"
    if not eula.is_file() or not re.search(r"^eula=true\s*$", eula.read_text(encoding="utf-8"), re.M):
        print("arrêt : le contrat de licence du serveur n'est pas accepté dans run/server/eula.txt ;"
              " lancez une fois ./gradlew :neoforge:runServer et acceptez-le vous-même, puis relancez l'essai.")
        sys.exit(2)
    (folder / "eula.txt").write_text(eula.read_text(encoding="utf-8"), encoding="utf-8")
    (folder / "server.properties").write_text("\n".join([
        "# Écrit par tools/mcp/dedicated_trial.py à chaque essai.",
        "server-ip=127.0.0.1",
        f"server-port={port}",
        "online-mode=false",
        "enforce-secure-profile=false",
        "enable-rcon=true",
        f"rcon.port={rcon_port}",
        f"rcon.password={password}",
        "difficulty=normal",
        "level-name=world",
        "spawn-protection=0",
        "max-players=4",
        "motd=Arcadia Dungeon MCP dedicated trial",
        "",
    ]), encoding="utf-8")
    write_ops(folder, player)
    config = folder / "world" / "serverconfig" / "arcadia_dungeon-server.toml"
    config.parent.mkdir(parents=True, exist_ok=True)
    if config.is_file():
        text = config.read_text(encoding="utf-8")
        if re.search(r"debugCommands\s*=", text):
            text = re.sub(r"debugCommands\s*=\s*\w+", "debugCommands = true", text)
        else:
            text += "\n[debug]\n\tdebugCommands = true\n"
        config.write_text(text, encoding="utf-8")
    else:
        config.write_text("[debug]\n\tdebugCommands = true\n", encoding="utf-8")


def connect(rcon_port, password, server, deadline):
    while time.time() < deadline:
        if server.poll() is not None:
            raise RuntimeError("le serveur dédié s'est arrêté avant d'être prêt (code %s)" % server.returncode)
        try:
            return Rcon(rcon_port, password)
        except (OSError, ConnectionError):
            time.sleep(3)
    raise RuntimeError("serveur dédié pas prêt à temps")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--port", type=int, default=25599)
    parser.add_argument("--rcon-port", type=int, default=25598)
    parser.add_argument("--player", default="Dev", help="nom du joueur de l'auto-test (opérateur le temps de l'essai)")
    parser.add_argument("--timeout", type=int, default=2400, help="durée maximale de l'auto-test, en secondes")
    args = parser.parse_args()

    folder = ROOT / "run" / "mcp-dedicated"
    password = secrets.token_hex(16)
    prepare(folder, args.port, args.rcon_port, password, args.player)
    logs = ROOT / "_temp"
    logs.mkdir(exist_ok=True)
    server_log = open(logs / "mcp-dedicated-server.log", "w", encoding="utf-8", errors="replace")
    print("serveur dédié : lancement (journal _temp/mcp-dedicated-server.log)")
    server = spawn([gradlew(), ":neoforge:runMcpServer", "--offline", "--no-daemon", "--console=plain"], server_log)
    code = 1
    rcon = None
    client = None
    try:
        rcon = connect(args.rcon_port, password, server, time.time() + 900)
        print("serveur dédié prêt ; RCON :", rcon.command("list").strip() or "(list)")
        client_log = logs / "mcp-dedicated-client.log"
        print("client d'auto-test : lancement (journal _temp/mcp-dedicated-client.log)")
        with open(client_log, "w", encoding="utf-8", errors="replace") as out:
            client = spawn([gradlew(), ":neoforge:runSelfTest", "--offline", "--no-daemon", "--console=plain",
                            "-Pselftest=mcp_dedicated", "-PmcpServer=127.0.0.1:%d" % args.port], out)
            try:
                client.wait(timeout=args.timeout)
            except subprocess.TimeoutExpired:
                # Le client de jeu est un enfant de gradlew : c'est l'arbre entier qu'il faut arrêter.
                kill_tree(client)
                raise RuntimeError("auto-test trop long (plus de %d s) : client arrêté" % args.timeout)
        code = 0 if client.returncode == 0 else 1
        report = ROOT / "run" / "selftest" / "selftest-report.json"
        if report.is_file():
            data = json.loads(report.read_text(encoding="utf-8"))
            steps = data.get("results", data.get("steps", []))
            if isinstance(steps, list):
                ok = sum(1 for r in steps if isinstance(r, dict) and r.get("status", r.get("result")) in ("ok", "OK", "pass"))
                print("rapport : %d étapes, %d ok" % (len(steps), ok))
                for r in steps:
                    if isinstance(r, dict) and r.get("status", r.get("result")) not in ("ok", "OK", "pass"):
                        print("  échec :", r)
        probe = ROOT / "run" / "selftest" / "mcp-probe.log"
        if probe.is_file():
            print("mcp_probe.py :", probe.read_text(encoding="utf-8").strip().splitlines()[-1])
        print("client d'auto-test : code", client.returncode)
    except Exception as e:  # noqa: BLE001 : tout échec de l'essai est rapporté tel quel
        print("essai interrompu :", e)
        code = 2
    finally:
        if client is not None:
            kill_tree(client)
        try:
            if rcon is None:
                rcon = Rcon(args.rcon_port, password)
            rcon.command("stop")
            rcon.close()
        except Exception:  # noqa: BLE001
            pass
        try:
            server.wait(timeout=180)
        except subprocess.TimeoutExpired:
            pass
        # Arrêt propre ou non : plus aucun processus de l'essai ne doit rester (Java enfant de gradlew compris).
        kill_tree(server)
        server_log.close()
        write_ops(folder, None)
        forget_password(folder)
        print("serveur dédié arrêté, liste des opérateurs vidée, mot de passe RCON retiré de server.properties")
    sys.exit(code)


if __name__ == "__main__":
    main()
