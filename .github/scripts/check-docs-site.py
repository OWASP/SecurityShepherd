"""Checks the documentation site for mistakes that `zensical build --strict` lets through (#1070).

Zensical's strict mode fails on links to pages or anchors that don't exist, but not on:
- a `nav` entry in zensical.toml whose file doesn't exist (the menu gets a dead link),
- a page in docs/ that isn't in `nav` (it's published, but nobody can find it),
- an image or other file that a page links to but that doesn't exist.

It also rejects Security Shepherd versions that aren't full SemVer, such as 4.0 or v4.0.0, in every
Markdown file in the repository.

Run after the build, from the project root:
    uv run --locked --no-sync python .github/scripts/check-docs-site.py
"""

import fnmatch
import re
import subprocess
import sys
import tomllib
from pathlib import Path
from urllib.parse import unquote, urlsplit

config = tomllib.loads(Path("zensical.toml").read_text())["project"]
docs = Path(config.get("docs_dir", "docs"))
site = Path(config.get("site_dir", "site"))
# Absolute links in the built site start with the path of site_url, e.g. /SecurityShepherd/
site_path = urlsplit(config["site_url"]).path
excluded = [line.strip() for line in config.get("exclude_docs", "").splitlines() if line.strip()]
errors = []


def nav_files(entries):
    for entry in entries:
        for value in entry.values() if isinstance(entry, dict) else [entry]:
            if isinstance(value, list):
                yield from nav_files(value)
            elif not re.match(r"[a-z]+://", value):
                yield value


# 1. Every nav entry exists, and every page is in nav
in_nav = set(nav_files(config["nav"]))
for page in sorted(in_nav):
    if not (docs / page).is_file():
        errors.append(f"zensical.toml: nav entry {page} doesn't exist in {docs}/")
for page in sorted(docs.rglob("*.md")):
    name = page.relative_to(docs).as_posix()
    if name not in in_nav and not any(fnmatch.fnmatch(name, pattern) for pattern in excluded):
        errors.append(f"{docs}/{name} isn't in nav in zensical.toml, so it can't be reached")

# 2. Every local link and file reference in the built site resolves
if not site.is_dir():
    sys.exit(f"{site}/ doesn't exist: run `zensical build` first")
for html in sorted(site.rglob("*.html")):
    for url in re.findall(r'(?:href|src)="([^"]*)"', html.read_text()):
        if not url or re.match(r"[a-z][a-z0-9+.-]*:|//|#", url):
            continue  # external, or an anchor on the same page (strict mode checks those)
        path = unquote(urlsplit(url).path)
        if path.startswith("/"):
            if not path.startswith(site_path):
                errors.append(f"{html}: {url} is outside the site ({site_path})")
                continue
            target = site / path[len(site_path) :]
        else:
            target = html.parent / path
        if target.is_dir():
            target = target / "index.html"
        if not target.is_file():
            errors.append(f"{html}: {url} doesn't exist")

# 3. Security Shepherd versions are full SemVer: 4.0.0 or 4.1.0-SNAPSHOT, not 4.0 or v4.0.0. The rule
# starts at 4.0.0, so 3.1 and older are never checked. A version is Security Shepherd's if it follows
# the name, or if it follows a word such as "to" or "since" and has a major version from 4 up to
# pom.xml's. A version alone in backticks isn't matched, so docs can show what not to write.
major = int(re.search(r"<version>(\d+)\.", Path("pom.xml").read_text()).group(1))
majors = "|".join(str(number) for number in range(4, major + 1))
version_pattern = re.compile(
    r"shepherd(?:mobile)?(?:\s+version)?[\s:-]+(v?0*(?:[4-9]|[1-9]\d)(?!\w)(?:[-+.]\w+)*)"
    r"|\b(?:to|in|of|for|from|since|until|before|after|version|release)\s+"
    rf"(v?0*(?:{majors})\.\d+(?:[-+.]\w+)*)(?!:\d)",
    re.IGNORECASE,
)
# File names such as SecurityShepherd-4.0.0.war end in an extension
number = r"(?:0|[1-9]\d*)"
full_version = re.compile(rf"{number}\.{number}\.{number}(?:-SNAPSHOT)?(?:\.[a-z]\w*)*")
tracked = subprocess.run(
    ["git", "ls-files", "*.md", "zensical-overrides"], capture_output=True, check=True, text=True
).stdout.splitlines()
for name in tracked:
    text = Path(name).read_text()
    for match in version_pattern.finditer(text):
        version = match.group(1) or match.group(2)
        if not full_version.fullmatch(version):
            line = text.count("\n", 0, match.end()) + 1
            errors.append(f"{name}:{line}: {version} must be a full SemVer version, X.Y.Z or X.Y.Z-SNAPSHOT")

for error in dict.fromkeys(errors):
    print(f"ERROR: {error}")
if errors:
    sys.exit(1)
print(f"OK: {len(in_nav)} pages in nav, every local link in {site}/ resolves, and all versions are full")
