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
APP_PATHS = (
    "app/src/main", "app/src/release", "app/build.gradle.kts", "gradle", "gradlew",
    "gradlew.bat", "gradle.properties", "build.gradle.kts", "settings.gradle.kts", "LICENSE",
)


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


def stable_published(releases, version, base_code, trusted):
    release = find_release(releases, f"v{version}")
    if release is None and (version, base_code) == ("0.0.1", 1):
        return True
    if release is None or release["draft"]:
        return False
    sha = command("git", "log", "--first-parent", "-1", "--format=%H", "--", "version.txt", "version-code.txt")
    stable_marker = f"<!-- global-search-stable:v{version}:{sha} -->"
    require(release["prerelease"] is False and release["target_commitish"] == sha
            and stable_marker in (release["body"] or "").splitlines()
            and tag_sha(f"v{version}") == sha, "The stable release does not match master version metadata.")
    if trusted:
        require(release["author"]["login"] == actor(), "The stable release belongs to another author.")
    return True


def select(sha, trusted=False):
    if not master_is(sha):
        print("Master advanced. Start a new Nightly run.")
        return None
    version = Path("version.txt").read_text().strip()
    require(re.fullmatch(VERSION, version), "Invalid stable version.")
    base_code = android_code(Path("version-code.txt").read_text().strip())
    releases = api("releases", paginate=True)
    if not stable_published(releases, version, base_code, trusted):
        print("The current stable release is unfinished.")
        return None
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
        command("git", "merge-base", "--is-ancestor", previous_sha, sha)
        changed = command("git", "diff", "--name-only", previous_sha, sha, "--", *APP_PATHS)
        if not changed and not (pending and tag_sha("nightly") == pending[0]):
            print("No changes to the Android application since the published Nightly.")
            return None
    floor = max(base_code, last_code)
    if pending and pending[0] == sha and pending[1] > floor:
        code = pending[1]
    else:
        code = android_code(str(max(floor, pending[1] if pending else 0) + 1))
    return version, code, release, current, pending


def asset_owned(asset):
    return re.fullmatch(APK_NAME, asset["name"]) and (asset.get("uploader") or {}).get("login") == actor()


def verify_asset(asset, digest):
    require(asset_owned(asset) and asset["state"] == "uploaded" and asset["digest"] == digest,
            "The uploaded Nightly asset does not match the signed APK.")


def assets_for(release):
    return api(f"releases/{release['id']}/assets", paginate=True)


def body_for(sha, code, version, asset=None, previous_sha=None):
    repository = f"https://github.com/{os.environ['GITHUB_REPOSITORY']}"
    lines = [
        f"Android Nightly {version} (version code {code}).",
        "This preview may be unstable.",
        "",
        f"- [Source code]({repository}/tree/{sha})",
    ]
    if previous_sha:
        lines.append(f"- [Changes since the previous Nightly]({repository}/compare/{previous_sha}...{sha})")
    if asset:
        lines.append(f"- [Download APK]({asset['browser_download_url']})")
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


def publish(sha, version, code, release, current, pending):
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
                            prerelease=True, make_latest="false", body=body_for(sha, code, version))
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
        move_tag(current[0], sha)
        if not master_is(sha):
            move_tag(sha, current[0], force=True)
            print("Master advanced before publication. Start a new Nightly run.")
            return

    try:
        published = edit_release(release, body=body_for(sha, code, version, asset, None if draft else current[0]),
                                 draft=False, prerelease=True, make_latest="false", target_commitish=sha)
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
    base_version, code, release, current, pending = selection
    version = os.environ["RELEASE_VERSION"]
    require(re.fullmatch(rf"{re.escape(base_version)}-nightly\.[0-9]{{8}}\+{sha[:7]}", version)
            and str(code) == os.environ["RELEASE_VERSION_CODE"], "The planned Nightly version changed.")
    if action == "verify":
        output(ready="true")
    else:
        publish(sha, version, code, release, current, pending)


if __name__ == "__main__":
    try:
        require(len(sys.argv) == 2 and sys.argv[1] in ("plan", "verify", "publish"),
                "Expected plan, verify, or publish.")
        main(sys.argv[1])
    except (ValueError, KeyError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
