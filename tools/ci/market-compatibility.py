#!/usr/bin/env python3
"""Check signed plugin/host pairs and annotate exact version rows in a market catalog."""
import argparse
from functools import lru_cache
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import shutil
import subprocess
from urllib.parse import unquote, urlsplit


def _unescape_property(value):
    escapes = {"t": "\t", "n": "\n", "r": "\r", "f": "\f"}
    result, index = [], 0
    while index < len(value):
        char = value[index]
        if char != "\\" or index + 1 >= len(value):
            result.append(char)
            index += 1
        elif value[index + 1] == "u":
            result.append(chr(int(value[index + 2:index + 6], 16)))
            index += 6
        else:
            result.append(escapes.get(value[index + 1], value[index + 1]))
            index += 2
    return "".join(result)


def _signing_properties(root):
    path = root / "keystore.properties"
    if not path.is_file():
        raise ValueError(
            "keystore.properties not found; the release certificate is derived "
            "from the local signing keystore, not a pinned upstream fingerprint")
    values = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line[0] in "#!":
            continue
        for index, char in enumerate(line):
            if char in "=:" and line[index - 1] != "\\":
                values[line[:index].strip()] = _unescape_property(line[index + 1:].strip())
                break
    missing = [name for name in ("storeFile", "storePassword", "keyAlias") if not values.get(name)]
    if missing:
        raise ValueError(f"keystore.properties is missing: {', '.join(missing)}")
    return values


def release_certificate():
    """SHA-256 of this fork's own signing certificate, exported from the keystore."""
    root = Path(__file__).resolve().parents[2]
    values = _signing_properties(root)
    store = Path(values["storeFile"])
    if not store.is_absolute():
        store = root / store
    keytool = shutil.which("keytool")
    if not keytool and os.environ.get("JAVA_HOME"):
        candidate = Path(os.environ["JAVA_HOME"]) / "bin" / "keytool"
        keytool = str(candidate) if candidate.is_file() else None
    if not keytool:
        raise ValueError("keytool not found; set JAVA_HOME or put keytool on PATH")
    env = {**os.environ, "AURORAPLAY_STOREPASS": values["storePassword"]}
    result = subprocess.run(
        [keytool, "-exportcert", "-keystore", str(store), "-alias", values["keyAlias"],
         "-storepass:env", "AURORAPLAY_STOREPASS"],
        capture_output=True, env=env)
    if result.returncode != 0 or not result.stdout:
        raise ValueError("Could not export the signing certificate from the keystore: "
                         + result.stderr.decode("utf-8", "replace").strip())
    return hashlib.sha256(result.stdout).hexdigest()


def verifier():
    spec = importlib.util.spec_from_file_location("market_verifier", Path(__file__).with_name("verify-protection.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    module.interface_symbols = lru_cache(maxsize=32)(module.interface_symbols)
    return module


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def host_result(checker, plugin, host):
    # Unknown protocols are not evidence that a version cannot run.
    if plugin["schema"] != 2 or host.get("pluginSystem", {}).get("schema") != 2:
        return None
    abi = plugin["abis"][0]
    if abi not in host["abis"]:
        return None
    guard = next((f["sha256"] for f in host["files"] if f["path"] == f"lib/{abi}/libmobile_guard.so"), None)
    if guard is None or guard != plugin.get("guardSha256"):
        return "incompatible"
    try:
        checker.check_plugin_compatibility(plugin, host)
    except ValueError:
        return "incompatible"
    return "passed"


def make_report(host_paths, plugin_paths, certificate=None):
    certificate = certificate or release_certificate()
    check = verifier()
    hosts, plugins = {}, {}
    for path in sorted(set(host_paths)):
        digest = sha256(path)
        if digest not in hosts:
            hosts[digest] = check.verify_protection(path, certificate)
    for path in sorted(set(plugin_paths)):
        digest = sha256(path)
        if digest in plugins:
            continue
        manifest = check.verify_plugin_package(path, certificate)
        results = {key: host_result(check, manifest, host) for key, host in hosts.items()}
        plugins[digest] = {"id": manifest["pluginId"], "version": manifest["pluginVersion"],
                           "abi": manifest["abis"][0], "sha256": digest,
                           "hostChecks": {key: result for key, result in results.items() if result is not None}}
    return {"schemaVersion": 1,
            "hosts": [{"version": data["releaseVersion"], "abis": data["abis"], "sha256": digest}
                      for digest, data in sorted(hosts.items())],
            "plugins": sorted(plugins.values(), key=lambda p: (p["id"], p["version"], p["abi"], p["sha256"]))}


def local_package(catalog, row):
    url = urlsplit(row["url"])
    if url.scheme or url.netloc:  # Never fetch a URL supplied by a catalog.
        return None
    path = (catalog.parent / unquote(url.path)).resolve()
    if not path.is_relative_to(catalog.parent.resolve()) or not path.is_file():
        raise ValueError(f"Invalid market package path: {row['url']}")
    if path.stat().st_size != row["size"] or sha256(path) != row["sha256"].lower():
        raise ValueError(f"Market package does not match catalog: {path.name}")
    return path


def annotate(catalog, *reports):
    hosts, plugins = {}, {}
    for report in reports:
        if report["schemaVersion"] != 1:
            raise ValueError("Unknown market compatibility report format")
        hosts.update((h["sha256"], h) for h in report["hosts"])
        for package in report["plugins"]:
            previous = plugins.get(package["sha256"], {})
            plugins[package["sha256"]] = {**package, "hostChecks": {
                **previous.get("hostChecks", {}), **package["hostChecks"]}}
    host_rows = [r for e in catalog["entries"] if e["kind"] == "host" for r in e["versions"]]
    for row in host_rows:
        host = hosts.get(row["sha256"].lower())
        if host and (host["version"] != row["version"].removeprefix("v") or
                     row["abi"] not in ("all", "universal", "any", *host["abis"])):
            raise ValueError("Host catalog row disagrees with its signed APK")
    for entry in catalog["entries"]:
        if entry["kind"] != "plugin":
            continue
        for row in entry["versions"]:
            plugin = plugins.get(row["sha256"].lower())
            if not plugin:
                continue
            if (entry["id"], row["version"].removeprefix("v"), row["abi"]) != (plugin["id"], plugin["version"], plugin["abi"]):
                raise ValueError("Plugin catalog row disagrees with its signed package")
            groups = {}
            for host in host_rows:
                if host["abi"] not in ("all", "universal", "any", row["abi"]):
                    continue
                version = host["version"].removeprefix("v")
                groups.setdefault(version, set()).add(plugin["hostChecks"].get(host["sha256"].lower()))
            # If two APKs use the same number, a version-wide warning must apply to both.
            warnings = [version for version, states in groups.items() if states == {"incompatible"}]
            if warnings:
                row["incompatibleHostVersions"] = warnings
            else:
                row.pop("incompatibleHostVersions", None)
    return catalog


def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def scan_catalog(path, report_path=None, release_report=None):
    catalog = json.loads(path.read_text(encoding="utf-8"))
    host_paths, plugin_paths = [], []
    for entry in catalog["entries"]:
        for row in entry["versions"]:
            package = local_package(path, row)
            if package is not None:
                (host_paths if entry["kind"] == "host" else plugin_paths).append(package)
    report = make_report(host_paths, plugin_paths)
    before = json.dumps(catalog, sort_keys=True)
    # Prefer fresh checks of market packages; a release report can also cover a
    # catalog URL which is not mirrored on disk. Both are matched by file hash.
    reports = [json.loads(release_report.read_text(encoding="utf-8"))] if release_report else []
    annotate(catalog, *reports, report)
    if json.dumps(catalog, sort_keys=True) != before:
        save(path, catalog)
    if report_path:
        save(report_path, report)
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--report", type=Path)
    parser.add_argument("--release-report", type=Path)
    args = parser.parse_args()
    result = scan_catalog(args.catalog.resolve(), args.report, args.release_report)
    print(f"Checked {len(result['hosts'])} signed host APKs and {len(result['plugins'])} signed plugin packages.")
