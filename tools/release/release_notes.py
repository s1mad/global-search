import re
import subprocess
from urllib.parse import quote

from initial_notes import INITIAL_SECTIONS, INITIAL_SHA


SECTIONS = ("New features", "Improvements", "Bug fixes", "Breaking changes")
COMMIT_SECTIONS = {
    "feat": "New features",
    "perf": "Improvements",
    "refactor": "Improvements",
    "fix": "Bug fixes",
    "revert": "Bug fixes",
}
TECHNICAL_SCOPES = {"build", "ci", "deps", "release", "test"}
CONVENTIONAL = re.compile(r"([a-z]+)(?:\(([\w./-]+)\))?(!)?: (.+)")
NOTES_LIMIT = 48_000
SHA = re.compile(r"[0-9a-f]{40}")


def is_ancestor(before, after):
    exists = subprocess.run(["git", "cat-file", "-e", f"{before}^{{commit}}"], capture_output=True)
    if exists.returncode:
        return False
    result = subprocess.run(["git", "merge-base", "--is-ancestor", before, after])
    if result.returncode != 1:
        result.check_returncode()
    return result.returncode == 0


def _entry(subject):
    subject = re.sub(r" \(#[1-9][0-9]*\)$", "", subject).strip()
    match = CONVENTIONAL.fullmatch(subject)
    if not match:
        return "Improvements", subject
    kind, scope, breaking, title = match.groups()
    if scope in TECHNICAL_SCOPES:
        return None, title
    return "Breaking changes" if breaking else COMMIT_SECTIONS.get(kind), title


def _bullet(title):
    title = "".join(char for char in title if char.isprintable()).strip()
    if not title:
        return None
    title = title[0].upper() + title[1:]
    title = title if len(title) <= 150 else title[:147].rstrip() + "..."
    escape = {match.start() for match in re.finditer(r"(?i)(?<=\bwww)\.", title)}
    ordered = re.match(r"[0-9]{1,9}\.(?: |$)", title)
    if ordered:
        escape.add(title.index("."))
    escaped = []
    for index, char in enumerate(title):
        internal_hyphen = (
            char == "-" and 0 < index < len(title) - 1
            and title[index - 1].isalnum() and title[index + 1].isalnum()
        )
        if index not in escape and (char.isalnum() or char in " ,." or internal_hyphen):
            escaped.append(char)
        else:
            escaped.append(f"&#{ord(char)};")
    return "- " + "".join(escaped)


def _sections(sha, base_sha):
    groups = {name: [] for name in SECTIONS}
    if base_sha is None and is_ancestor(INITIAL_SHA, sha):
        for name in SECTIONS:
            groups[name].extend(INITIAL_SECTIONS.get(name, ()))
        base_sha = INITIAL_SHA
    revision = f"{base_sha}..{sha}" if base_sha else sha
    history = subprocess.check_output(
        ["git", "log", "--no-merges", "--topo-order", "--format=%s", revision], text=True,
    )
    for subject in history.split("\n"):
        section, title = _entry(subject)
        if section:
            groups[section].append(title)

    seen = set()
    budget = NOTES_LIMIT
    parts = {}
    for name in ("Breaking changes", *SECTIONS[:-1]):
        heading = f"### {name}"
        bullets = []
        for title in groups[name]:
            bullet = _bullet(title)
            if bullet is None or bullet.casefold() in seen:
                continue
            cost = len(bullet.encode("utf-8")) + 1
            if not bullets:
                cost += len(heading) + 4
            if cost > budget:
                continue
            budget -= cost
            seen.add(bullet.casefold())
            bullets.append(bullet)
        if bullets:
            parts[name] = heading + "\n\n" + "\n".join(bullets)
    return [parts[name] for name in SECTIONS if name in parts]


def render_notes(repository, sha, base_sha, *, nightly, asset_name, tag, previous_sha=None):
    if any(value is not None and not SHA.fullmatch(value) for value in (sha, base_sha, previous_sha)) or sha is None:
        raise ValueError("Release notes require full commit SHAs.")
    if not re.fullmatch(r"https://github\.com/[a-zA-Z0-9_.-]+/[a-zA-Z0-9_.-]+", repository):
        raise ValueError("Expected a GitHub repository URL.")

    parts = ["Automated nightly build. May contain bugs or unfinished features."] if nightly else []
    parts += _sections(sha, base_sha) or ["No user-facing changes in this build."]
    history = f"{repository}/commits/{sha}"
    compare = ""
    if base_sha and base_sha != sha and is_ancestor(base_sha, sha):
        compare = f"{repository}/compare/{base_sha}...{sha}"
    links = []
    if asset_name:
        asset_path = f"{quote(tag, safe='')}/{quote(asset_name, safe='')}"
        links.append(f"[Download APK]({repository}/releases/download/{asset_path})")
    links += [f"[Full changelog]({compare or history})", f"[Source code]({repository}/tree/{sha})"]
    parts.append(" · ".join(links))
    if nightly and previous_sha and previous_sha not in (base_sha, sha) and is_ancestor(previous_sha, sha):
        parts.append(f"[Previous Nightly]({repository}/compare/{previous_sha}...{sha})")
    return "\n\n".join(parts)
