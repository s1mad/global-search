import hashlib
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path


SHA = r"[0-9a-f]{40}"
CODE = r"[1-9][0-9]{0,9}"
VERSION = r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)"
APK_NAME = rf"global-search-{VERSION}-nightly\.[0-9]{{8}}-[a-f0-9]{{7}}-{CODE}-[1-9][0-9]*-[1-9][0-9]*\.apk"
DIGEST = r"sha256:[0-9a-f]{64}"
MAX_CODE = 2_100_000_000
CHANGE_GROUPS = {
    "Breaking changes": (),
    "Features": ("feat",),
    "Improvements": ("perf", "refactor"),
    "Bug fixes": ("fix", "revert"),
    "Documentation": ("docs",),
    "Other changes": (),
    "Build and release": ("build", "ci"),
    "Dependencies": ("deps",),
    "Tests": ("test",),
    "Maintenance": ("chore", "style"),
}
TECHNICAL_GROUPS = {"Build and release", "Dependencies", "Tests", "Maintenance"}
CONVENTIONAL = re.compile(r"([a-z]+)(?:\(([\w./-]+)\))?(!)?: (.+)")
NOTES_LIMIT = 48_000


def require(condition, message):
    if not condition:
        raise ValueError(message)


def command(*args, payload=None):
    return subprocess.run(args, input=payload, text=True, stdout=subprocess.PIPE, check=True).stdout.strip()


def api(path, method="GET", data=None, paginate=False):
    args = ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}", "--method", method]
    if paginate:
        args += ["--paginate", "--slurp"]
    if data is not None:
        args += ["--input", "-"]
    result = command(*args, payload=json.dumps(data) if data is not None else None)
    if paginate:
        return [item for page in json.loads(result) for item in page]
    return json.loads(result) if result else None


def output(**values):
    with open(os.environ["GITHUB_OUTPUT"], "a") as file:
        for name, value in values.items():
            print(f"{name}={value}", file=file)


def android_code(raw):
    require(re.fullmatch(CODE, raw) and int(raw) <= MAX_CODE, "Invalid Android version code.")
    return int(raw)


def marker(body, name, optional=False):
    prefix = f"<!-- global-search-nightly{name}:"
    lines = [line for line in body.splitlines() if prefix in line]
    if optional and not lines:
        return None
    match = re.fullmatch(rf"{prefix}({SHA}):({CODE}) -->", lines[0]) if len(lines) == 1 else None
    require(match, f"Invalid Nightly{name} release marker.")
    return match[1], android_code(match[2])


def actor():
    return os.environ["APP_SLUG"] + "[bot]"


def find_release(releases, tag):
    matches = [release for release in releases if release["tag_name"] == tag]
    require(len(matches) <= 1, f"Multiple releases use {tag}.")
    return matches[0] if matches else None


def nightly_state(release, trusted):
    if release is None:
        return None, None
    require(release["tag_name"] == "nightly" and release["prerelease"] is True and not release.get("immutable"),
            "Nightly must be a mutable prerelease.")
    if trusted:
        require(release["author"]["login"] == actor(), "Nightly belongs to another author.")
    current = marker(release["body"], "")
    pending = marker(release["body"], "-pending", optional=True)
    require(not pending or (not release["draft"] and pending[1] > current[1]),
            "Invalid pending Nightly version.")
    return current, pending


def tag_sha(tag):
    name = f"refs/tags/{tag}"
    matches = [entry["object"] for entry in api(f"git/matching-refs/tags/{tag}") if entry["ref"] == name]
    if not matches:
        return None
    require(len(matches) == 1 and matches[0]["type"] == "commit" and re.fullmatch(SHA, matches[0]["sha"]),
            f"Expected a lightweight tag for {tag}.")
    return matches[0]["sha"]


def master_is(sha):
    return command("git", "rev-parse", "HEAD") == sha == api("git/ref/heads/master")["object"]["sha"]


def stable_metadata(release, trusted):
    tag = release["tag_name"]
    sha = release["target_commitish"]
    require(re.fullmatch(rf"v{VERSION}", tag) and re.fullmatch(SHA, sha)
            and release["draft"] is False and release["prerelease"] is False,
            "Expected a published stable release.")
    stable_marker = f"<!-- global-search-stable:{tag}:{sha} -->"
    markers = [line for line in (release["body"] or "").splitlines() if "<!-- global-search-stable:" in line]
    require(markers == [stable_marker] and tag_sha(tag) == sha
            and command("git", "show", f"{sha}:version.txt") == tag[1:],
            "The stable release does not match its tag and version metadata.")
    if trusted:
        require(release["author"]["login"] == actor(), "The stable release belongs to another author.")
    return tag, sha, android_code(command("git", "show", f"{sha}:version-code.txt"))


def latest_stable(releases, trusted):
    published = [release for release in releases if release["draft"] is False and release["prerelease"] is False
                 and re.fullmatch(rf"v{VERSION}", release["tag_name"])]
    if not published:
        return None
    latest = max(published, key=lambda release: release["published_at"])
    return stable_metadata(latest, trusted)


def is_ancestor(before, after):
    exists = subprocess.run(["git", "cat-file", "-e", f"{before}^{{commit}}"], capture_output=True)
    if exists.returncode:
        return False
    result = subprocess.run(["git", "merge-base", "--is-ancestor", before, after])
    if result.returncode != 1:
        result.check_returncode()
    return result.returncode == 0


def select(sha, trusted=False):
    if not master_is(sha):
        print("Master advanced. Start a new Nightly run.")
        return None
    version = Path("version.txt").read_text().strip()
    require(re.fullmatch(VERSION, version), "Invalid stable version.")
    base_code = android_code(Path("version-code.txt").read_text().strip())
    releases = api("releases", paginate=True)
    stable = find_release(releases, f"v{version}")
    if (stable is not None and stable["draft"]) or (stable is None and (version, base_code) != ("0.0.1", 1)):
        print("The current stable release is unfinished.")
        return None
    if stable is not None:
        require(stable_metadata(stable, trusted)[2] == base_code, "Stable version code differs from master.")
    latest = latest_stable(releases, trusted)
    release = find_release(releases, "nightly")
    current, pending = nightly_state(release, trusted)
    if trusted:
        tag = tag_sha("nightly")
        if release is None or release["draft"]:
            require(tag is None, "The Nightly tag is already in use.")
        else:
            require(tag == current[0] or (pending and tag == pending[0]),
                    "The Nightly tag does not match the owned release.")
    last_code = 0
    if current and not release["draft"]:
        previous_sha, last_code = current
        if previous_sha == sha:
            print("This master commit already has a published Nightly.")
            if pending and tag_sha("nightly") == pending[0]:
                if trusted:
                    move_tag(pending[0], sha, force=True)
                else:
                    output(repair=sha)
            return None
    floor = max(base_code, last_code, latest[2] if latest else 0)
    if pending and pending[0] == sha and pending[1] > floor:
        code = pending[1]
    else:
        code = android_code(str(max(floor, pending[1] if pending else 0) + 1))
    return version, code, release, current, pending, latest


def asset_owned(asset):
    return re.fullmatch(APK_NAME, asset["name"]) and (asset.get("uploader") or {}).get("login") == actor()


def verify_asset(asset, digest):
    require(asset_owned(asset) and asset["state"] == "uploaded" and asset["digest"] == digest,
            "The uploaded Nightly asset does not match the signed APK.")


def assets_for(release):
    return api(f"releases/{release['id']}/assets", paginate=True)


def changelog(repository, sha, stable_sha):
    revision = f"{stable_sha}..{sha}" if stable_sha else sha
    history = command("git", "log", "--no-merges", "--topo-order", "--format=%H%x00%s", revision)
    groups = {name: {} for name in CHANGE_GROUPS}
    for entry in history.split("\n") if history else ():
        commit_sha, subject = entry.split("\0", 1)
        subject = re.sub(r" \(#[1-9][0-9]*\)$", "", subject).strip()
        match = CONVENTIONAL.fullmatch(subject)
        if match:
            kind, scope, breaking, title = match.groups()
            if scope == "deps":
                kind = "deps"
            elif kind in ("fix", "perf", "refactor") and scope in ("build", "ci", "release"):
                kind = "ci"
        else:
            kind, breaking, title = None, False, subject
        group = "Breaking changes" if breaking else next(
            (name for name, kinds in CHANGE_GROUPS.items() if kind in kinds), "Other changes",
        )
        title = "".join(char for char in title if char.isprintable()).strip() or "Untitled commit"
        title = title[0].upper() + title[1:]
        title = title if len(title) <= 150 else title[:147].rstrip() + "..."
        title = "".join(char if char.isalnum() or char in " ," else f"&#{ord(char)};" for char in title)
        groups[group].setdefault(title, []).append(f"[`{commit_sha[:7]}`]({repository}/commit/{commit_sha})")

    lines = ["", "## Changelog"]
    budget = NOTES_LIMIT
    omitted = False
    for name, entries in groups.items():
        if not entries:
            continue
        if name in TECHNICAL_GROUPS:
            opening = ["", "<details>", f"<summary>{name}</summary>", ""]
            closing = ["", "</details>"]
        else:
            opening = ["", f"### {name}", ""]
            closing = []
        section_cost = sum(len(line) + 1 for line in opening + closing)
        for title, links in entries.items():
            first_link = links[0]
            line = f"- {title} ({first_link}"
            cost = len(line.encode("utf-8")) + 2
            if section_cost + cost > budget:
                omitted = True
                break
            if opening:
                lines += opening
                opening = []
                budget -= section_cost
                section_cost = 0
            budget -= cost
            for link in links[1:]:
                cost = len(link) + 2
                if cost > budget:
                    omitted = True
                    break
                line += ", " + link
                budget -= cost
            lines.append(line + ")")
        if not opening:
            lines += closing
    if omitted:
        lines += ["", "More commits are listed in the full history."]
    elif not history:
        lines += ["", "No new commits since the stable release."]
    return lines


def body_for(sha, code, version, stable=None, asset_name=None, previous_sha=None):
    repository = f"https://github.com/{os.environ['GITHUB_REPOSITORY']}"
    lines = [
        f"Android Nightly {version} (version code {code}).",
        "This preview may be unstable.",
        "",
    ]
    if asset_name:
        lines.append(f"- [Download APK]({repository}/releases/download/nightly/{asset_name})")
    lines += [
        f"- [Source code]({repository}/tree/{sha})",
        f"- [Full commit history]({repository}/commits/{sha})",
    ]
    stable_tag, stable_sha, _ = stable if stable else (None, None, None)
    if stable:
        if stable_sha == sha:
            lines.append(f"- Built from the same commit as [stable {stable_tag}]({repository}/releases/tag/{stable_tag}).")
        elif is_ancestor(stable_sha, sha):
            lines.append(f"- [Compare with stable {stable_tag}]({repository}/compare/{stable_sha}...{sha})")
        else:
            lines.append(f"- History differs from [stable {stable_tag}]({repository}/releases/tag/{stable_tag}).")
    if previous_sha and previous_sha not in (sha, stable_sha) and is_ancestor(previous_sha, sha):
        lines.append(f"- [Compare with the previous Nightly]({repository}/compare/{previous_sha}...{sha})")
    if not stable:
        lines += ["", "Changelog from the start of the project."]
    lines += changelog(repository, sha, stable_sha)
    lines += ["", f"<!-- global-search-nightly:{sha}:{code} -->"]
    return "\n".join(lines)


def edit_release(release, **changes):
    return api(f"releases/{release['id']}", "PATCH", changes)


def move_tag(before, after, *, force=False):
    require(tag_sha("nightly") == before, "The Nightly tag changed during publication.")
    updated = api("git/refs/tags/nightly", "PATCH", {"sha": after, "force": force})
    require(updated["object"]["sha"] == after, "GitHub did not move the Nightly tag.")


def reserve_update(release, current, pending, sha, code):
    if pending and tag_sha("nightly") == pending[0]:
        move_tag(pending[0], current[0], force=True)
    require(tag_sha("nightly") == current[0], "The Nightly tag changed before upload.")
    prefix = "<!-- global-search-nightly-pending:"
    body = "\n".join(line for line in release["body"].splitlines() if not line.startswith(prefix)).rstrip()
    staged = edit_release(release, body=f"{body}\n\n{prefix}{sha}:{code} -->")
    require(nightly_state(staged, trusted=True) == (current, (sha, code)) and staged["draft"] is False,
            "GitHub did not reserve the pending Nightly.")
    return staged


def publish(sha, version, code, release, current, pending, stable):
    apk = Path(os.environ["APK_PATH"])
    require(apk.name == f"global-search-{version}.apk", "Unexpected signed APK name.")
    run = os.environ["GITHUB_RUN_ID"]
    attempt = os.environ["GITHUB_RUN_ATTEMPT"]
    asset_version = version.replace("+", "-")
    asset_path = apk.with_name(f"global-search-{asset_version}-{code}-{run}-{attempt}.apk")
    require(re.fullmatch(APK_NAME, asset_path.name), "Invalid Nightly asset name.")
    digest = "sha256:" + hashlib.sha256(apk.read_bytes()).hexdigest()

    draft = release is None or release["draft"]
    if draft:
        draft_fields = dict(tag_name="nightly", name="Nightly", target_commitish=sha, draft=True,
                            prerelease=True, make_latest="false", body=body_for(sha, code, version, stable))
        release = api("releases", "POST", draft_fields) if release is None else edit_release(release, **draft_fields)
        require(nightly_state(release, trusted=True)[0] == (sha, code) and release["draft"],
                "GitHub did not reserve the requested Nightly draft.")
    else:
        release = reserve_update(release, current, pending, sha, code)

    asset = next((item for item in assets_for(release) if item["name"] == asset_path.name), None)
    if asset is None:
        if not asset_path.exists():
            os.link(apk, asset_path)
        command("gh", "release", "upload", "nightly", str(asset_path), "--repo", os.environ["GITHUB_REPOSITORY"])
        asset = next((item for item in assets_for(release) if item["name"] == asset_path.name), None)
    require(asset is not None, "GitHub did not return the Nightly APK after upload.")
    verify_asset(asset, digest)

    latest = api(f"releases/{release['id']}")
    require(nightly_state(latest, trusted=True) == nightly_state(release, trusted=True)
            and latest["body"] == release["body"] and latest["draft"] == draft,
            "Nightly changed during upload.")
    if not master_is(sha):
        print("Master advanced during upload. Start a new Nightly run.")
        return
    body = body_for(sha, code, version, stable, asset["name"], None if draft else current[0])
    if draft:
        attachments = assets_for(release)
        require(all(asset_owned(item) for item in attachments), "The Nightly draft contains foreign attachments.")
        for previous in attachments:
            if previous["id"] != asset["id"]:
                api(f"releases/assets/{previous['id']}", "DELETE")
        remaining = assets_for(release)
        require(len(remaining) == 1 and remaining[0]["id"] == asset["id"],
                "The Nightly draft does not contain only the selected APK.")
        verify_asset(remaining[0], digest)
        require(tag_sha("nightly") is None, "The Nightly tag is already in use.")
        if not master_is(sha):
            print("Master advanced before publication. Start a new Nightly run.")
            return
    else:
        move_tag(current[0], sha, force=not is_ancestor(current[0], sha))
        if not master_is(sha):
            move_tag(sha, current[0], force=True)
            print("Master advanced before publication. Start a new Nightly run.")
            return

    try:
        published = edit_release(release, body=body, draft=False, prerelease=True, make_latest="false", target_commitish=sha)
    except subprocess.CalledProcessError:
        if not draft:
            observed = api(f"releases/{release['id']}")
            if nightly_state(observed, trusted=True) == (current, (sha, code)) and tag_sha("nightly") == sha:
                move_tag(sha, current[0], force=True)
        raise
    require(nightly_state(published, trusted=True) == ((sha, code), None)
            and published["draft"] is False and tag_sha("nightly") == sha,
            "GitHub did not publish the requested Nightly.")
    print(published["html_url"])
    for previous in assets_for(published):
        if previous["id"] != asset["id"] and asset_owned(previous):
            try:
                api(f"releases/assets/{previous['id']}", "DELETE")
            except subprocess.CalledProcessError:
                print(f"Could not remove previous Nightly asset {previous['id']}.", file=sys.stderr)


def main(action):
    if action == "plan":
        sha = command("git", "rev-parse", "HEAD")
        selection = select(sha)
        if selection:
            version, code, *_ = selection
            date = datetime.now(timezone.utc).strftime("%Y%m%d")
            output(sha=sha, version=f"{version}-nightly.{date}+{sha[:7]}", code=code)
        return
    sha = os.environ["RELEASE_SHA"]
    selection = select(sha, trusted=True)
    if not selection:
        return
    base_version, code, release, current, pending, stable = selection
    version = os.environ["RELEASE_VERSION"]
    require(re.fullmatch(rf"{re.escape(base_version)}-nightly\.[0-9]{{8}}\+{sha[:7]}", version)
            and str(code) == os.environ["RELEASE_VERSION_CODE"], "The planned Nightly version changed.")
    if action == "verify":
        output(ready="true")
    else:
        publish(sha, version, code, release, current, pending, stable)


if __name__ == "__main__":
    try:
        require(len(sys.argv) == 2 and sys.argv[1] in ("plan", "verify", "publish"),
                "Expected plan, verify, or publish.")
        main(sys.argv[1])
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
