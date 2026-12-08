"""Uploads the release jars to CurseForge, one file per Minecraft version and loader.

    python scripts/publish_curseforge.py dist/                 upload every emi-search-plus-*.jar in dist/
    python scripts/publish_curseforge.py dist/ --dry-run       only print what would be uploaded

Needs CURSEFORGE_TOKEN (an API token from https://legacy.curseforge.com/account/api-tokens) and
CURSEFORGE_PROJECT_ID (the number in the "About Project" box of the project page) in the environment.
The GitHub workflow runs it when a v* tag is pushed; see README "Publishing".

Jar names are emi-search-plus-<mod version>+<minecraft version>-<loader>.jar, as the Gradle builds name them.
The changelog is CHANGELOG.md; its first heading must name the mod version, so an old
changelog is never uploaded by mistake. Only the standard library is used.
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

API = "https://minecraft.curseforge.com/api"
ROOT = Path(__file__).resolve().parent.parent
JAR = re.compile(r"^emi-search-plus-(?P<mod>[^+]+)\+(?P<mc>[^-]+)-(?P<loader>fabric|neoforge)\.jar$")
LOADER_NAMES = {"fabric": "Fabric", "neoforge": "NeoForge"}

# Other CurseForge projects each file is linked to (by project slug).
RELATIONS = {
    "fabric": [
        {"slug": "semi-seasonal-emi", "type": "requiredDependency"},
        {"slug": "fabric-api", "type": "requiredDependency"},
        {"slug": "modmenu", "type": "optionalDependency"},
    ],
    "neoforge": [
        {"slug": "semi-seasonal-emi", "type": "requiredDependency"},
    ],
}
JAVA = "Java 25"
ENVIRONMENT = "Client"


def request(method, url, token, body=None, content_type=None):
    req = urllib.request.Request(url, data=body, method=method)
    req.add_header("X-Api-Token", token)
    req.add_header("User-Agent", "emi-search-plus-publisher")
    if content_type:
        req.add_header("Content-Type", content_type)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        sys.exit(f"CurseForge {method} {url.replace(API, '')} failed: HTTP {e.code} {e.read().decode(errors='replace')}")


class GameVersions:
    """Maps names like "26.3", "Fabric", "Java 25" and "Client" to CurseForge's numeric game-version ids."""

    def __init__(self, token):
        types = request("GET", f"{API}/game/version-types", token)
        versions = request("GET", f"{API}/game/versions", token)
        slug_of = {t["id"]: t["slug"] for t in types}
        self.by_group = {}
        for v in versions:
            slug = slug_of.get(v["gameVersionTypeID"], "")
            group = "minecraft" if slug.startswith("minecraft-") else slug
            self.by_group.setdefault(group, {})[v["name"]] = v["id"]

    def get(self, group, name, required=True):
        vid = self.by_group.get(group, {}).get(name)
        if vid is None and required:
            sys.exit(f'CurseForge has no {group} version named "{name}" yet; '
                     f'known: {", ".join(sorted(self.by_group.get(group, {}))[-15:])}')
        if vid is None:
            print(f'  note: no {group} tag "{name}" on CurseForge, leaving it off')
        return vid


def multipart(fields, file_field, file_path):
    boundary = uuid.uuid4().hex
    parts = []
    for name, value in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{file_field}"; filename="{file_path.name}"\r\n'
                 f'Content-Type: application/java-archive\r\n\r\n'.encode())
    parts.append(file_path.read_bytes())
    parts.append(f"\r\n--{boundary}--\r\n".encode())
    return b"".join(parts), f"multipart/form-data; boundary={boundary}"


def release_type(version):
    v = version.lower()
    return "alpha" if "alpha" in v else "beta" if ("beta" in v or "rc" in v) else "release"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("dir", type=Path, help="folder with the release jars")
    ap.add_argument("--dry-run", action="store_true", help="print the uploads without sending anything")
    ap.add_argument("--changelog", type=Path, default=ROOT / "CHANGELOG.md")
    args = ap.parse_args()

    jars = []
    for p in sorted(args.dir.glob("emi-search-plus-*.jar")):
        m = JAR.match(p.name)
        if m:
            jars.append((p, m["mod"], m["mc"], m["loader"]))
        elif not p.name.endswith("-dev.jar"):
            print(f"skipping {p.name}: not a release jar name")
    if not jars:
        sys.exit(f"no release jars in {args.dir}")
    mods = {j[1] for j in jars}
    if len(mods) != 1:
        sys.exit(f"jars of more than one mod version in {args.dir}: {sorted(mods)}")
    mod = mods.pop()

    changelog = args.changelog.read_text(encoding="utf-8")
    first_heading = next((l for l in changelog.splitlines() if l.startswith("#")), "")
    if mod not in first_heading:
        sys.exit(f'{args.changelog} does not start with the notes for {mod} (first heading: "{first_heading}"). Update it first.')

    token = os.environ.get("CURSEFORGE_TOKEN", "")
    project = os.environ.get("CURSEFORGE_PROJECT_ID", "")
    if not args.dry_run and (not token or not project.isdigit()):
        sys.exit("set CURSEFORGE_TOKEN and CURSEFORGE_PROJECT_ID (a number) to upload")
    versions = GameVersions(token) if token else None

    for path, mod, mc, loader in jars:
        names = [("minecraft", mc, True), ("modloader", LOADER_NAMES[loader], True),
                 ("java", JAVA, False), ("environment", ENVIRONMENT, False)]
        display = f"EMIS+ {mod} ({LOADER_NAMES[loader]} {mc})"
        print(f"{display}  <-  {path.name}")
        if versions:
            ids = [i for g, n, req in names if (i := versions.get(g, n, req)) is not None]
        else:
            ids = [f"{g}:{n}" for g, n, _ in names]
        metadata = {
            "changelog": changelog,
            "changelogType": "markdown",
            "displayName": display,
            "gameVersions": ids,
            "releaseType": release_type(mod),
            "relations": {"projects": RELATIONS[loader]},
        }
        if args.dry_run:
            shown = dict(metadata, changelog=f"<{len(changelog)} chars from {args.changelog.name}>")
            print("  " + json.dumps(shown))
            continue
        body, ctype = multipart({"metadata": json.dumps(metadata)}, "file", path)
        result = request("POST", f"{API}/projects/{project}/upload-file", token, body, ctype)
        print(f"  uploaded, CurseForge file id {result.get('id')}")


if __name__ == "__main__":
    main()
