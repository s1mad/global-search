import base64
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).with_name("github-release.sh")
METADATA_FILES = [".release-please-manifest.json", "CHANGELOG.md", "version.txt"]
REPO = "example/global-search"
BRANCH = "release-please--branches--master"


def mock_gh(args):
    state_path = Path(os.environ["MOCK_STATE"])
    state = json.loads(state_path.read_text())
    prefix = f"repos/{REPO}/"
    args_string = " ".join(args)
    releases = state.setdefault("releases", [])
    tags = state.setdefault("tags", {})
    pr = state.get("pr")
    endpoint = args[1].removeprefix(prefix) if args[0] == "api" else ""
    if endpoint == "releases":
        output = [releases]
    elif endpoint.startswith("git/matching-refs/tags/"):
        pattern = endpoint.removeprefix("git/matching-refs/tags/")
        output = [{"ref": "refs/tags/" + tag} for tag in tags if tag.startswith(pattern)]
    elif endpoint.startswith("commits/") and endpoint.endswith("/pulls"):
        output = [[pr]]
    elif endpoint.startswith("commits/"):
        output = {"sha": tags[endpoint.removeprefix("commits/")]}
    elif args[:2] == ["api", prefix + "pulls/7"]:
        output = pr
    elif args[0:2] == ["api", "--method"] and "state=open" in args:
        output = [{"number": 7}]
    elif args[0:2] == ["api", "--method"] and "/issues/7/labels" in args_string:
        if args[2] == "DELETE":
            pr["labels"] = [{"name": "autorelease: tagged"}]
        else:
            if {"name": "autorelease: tagged"} not in pr["labels"]:
                pr["labels"].append({"name": "autorelease: tagged"})
        output = pr["labels"]
    elif args[0] == "api" and args[1].startswith(prefix + "compare/"):
        base, head = args[1].removeprefix(prefix + "compare/").split("...")
        output = {
            "merge_base_commit": {"sha": base},
            "files": [
                {"filename": path, "status": "modified"}
                for path in state["files"][head]
            ],
        }
    elif args[0] == "api" and args[1].startswith(prefix + "contents/"):
        path, ref = args[1].removeprefix(prefix + "contents/").split("?ref=")
        output = {"content": base64.b64encode(state["contents"][ref][path].encode()).decode()}
    elif args[:2] == ["api", "graphql"]:
        mutation = json.load(sys.stdin)["variables"]["input"]
        head = pr["head"]["sha"]
        assert mutation["expectedHeadOid"] == head
        assert mutation["branch"]["branchName"] == BRANCH
        additions = {
            entry["path"]: base64.b64decode(entry["contents"]).decode()
            for entry in mutation["fileChanges"]["additions"]
        }
        assert "version-code.txt" in additions
        assert set(additions) <= {"version-code.txt", "CHANGELOG.md"}
        state["counter_updates"] = state.get("counter_updates", 0) + 1
        new_head = state["updated_head"]
        pr["head"]["sha"] = new_head
        state["files"][new_head] = sorted({*state["files"][head], *additions})
        state["contents"][new_head] = {**state["contents"][head], **additions}
        output = new_head
    elif args[0] == "api" and args[1].startswith(prefix + "git/commits/"):
        sha = args[1].split("/")[-1]
        output = {"tree": {"sha": sha}}
        if sha == state.get("merge_sha"):
            output = {
                "tree": {"sha": pr["head"]["sha"]},
                "parents": [{"sha": pr["base"]["sha"]}],
                "message": f"{pr['title']}\n\n{state['merge_message']}",
            }
    elif args[0] == "api" and args[1].startswith(prefix + "git/trees/"):
        output = {
            "tree": [{"path": path, "mode": "100644"} for path in state["files"][args[1].split("/")[-1]]]
        }
    elif args[:2] == ["pr", "checks"]:
        responses = state.get("check_responses")
        output = responses.pop(0) if responses else [
            {"name": job, "state": state.get("check_state", "SUCCESS")} for job in ("check", "img")
        ]
    elif args[:3] == ["api", "--method", "PUT"]:
        assert f"sha={pr['head']['sha']}" in args
        assert f"commit_title={pr['title']}" in args
        state["merge_message"] = next(arg.removeprefix("commit_message=") for arg in args
                                      if arg.startswith("commit_message="))
        state["merges"] = state.get("merges", 0) + 1
        output = {"merged": True, "sha": state["merge_sha"]}
    elif args[:4] == ["api", "--method", "POST", prefix + "releases"]:
        fields = dict(arg.split("=", 1) for arg in args[4:] if "=" in arg)
        output = {
            "id": 10,
            "tag_name": fields["tag_name"],
            "target_commitish": fields["target_commitish"],
            "name": fields["name"],
            "draft": fields["draft"] == "true",
            "prerelease": fields["prerelease"] == "true",
            "body": fields["body"],
            "author": {"login": "release[bot]"},
            "assets": [],
        }
        releases.append(output)
    elif args[:4] == ["api", "--method", "PATCH", prefix + "releases/10"]:
        output = releases[-1]
        if "draft=false" in args:
            output["draft"] = False
            output["html_url"] = "https://example.invalid/release"
            tags[output["tag_name"]] = output["target_commitish"]
            state["publishes"] = state.get("publishes", 0) + 1
        else:
            output["body"] = next(arg.removeprefix("body=") for arg in args if arg.startswith("body="))
    elif args[:2] == ["api", prefix + "releases/10"]:
        output = releases[-1]
        if state.get("attach_unexpected_asset"):
            output["assets"].append({"name": "unexpected.txt", "state": "uploaded"})
    elif args[:2] == ["release", "upload"]:
        asset = Path(args[3])
        releases[-1]["assets"] = [{
            "name": asset.name,
            "state": "uploaded",
            "digest": "sha256:" + hashlib.sha256(asset.read_bytes()).hexdigest(),
        }]
        output = None
    else:
        raise AssertionError(args)
    state_path.write_text(json.dumps(state))
    if "--jq" in args:
        if args[1] == "graphql":
            print(output)
        else:
            subprocess.run(
                ["jq", "-r", args[args.index("--jq") + 1]],
                input=json.dumps(output), text=True, check=True,
            )
    else:
        print(json.dumps(output))


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.git("init", "-q")
        self.git("config", "user.name", "Release Test")
        self.git("config", "user.email", "test@example.invalid")
        self.set_version("0.0.1", "1")
        self.bootstrap = self.commit("Initialize version metadata")
        self.target = self.commit("feat(search): show baseline search results")
        self.state = self.root / ".state.json"
        self.state.write_text("{}")
        self.output = self.root / ".output"
        gh = self.root / "gh"
        gh.write_text('#!/bin/sh\nexec "$PYTHON_EXE" "$MOCK_SCRIPT" --mock-gh "$@"\n')
        gh.chmod(0o700)
        sleep = self.root / "sleep"
        sleep.write_text("#!/bin/sh\nexit 0\n")
        sleep.chmod(0o700)
        self.env = {
            **os.environ,
            "PATH": f"{self.root}:{os.environ['PATH']}",
            "PYTHON_EXE": sys.executable,
            "MOCK_SCRIPT": str(Path(__file__).resolve()),
            "MOCK_STATE": str(self.state),
            "GITHUB_REPOSITORY": REPO,
            "GITHUB_SHA": self.target,
            "GITHUB_OUTPUT": str(self.output),
            "GITHUB_RUN_ID": "123",
            "GITHUB_RUN_ATTEMPT": "1",
            "APP_SLUG": "release",
            "APP_TOKEN": "mock",
            "CHECKS_TOKEN": "mock",
            "RELEASE_PR": json.dumps({"number": 7}),
        }

    def git(self, *args):
        return subprocess.check_output(["git", *args], cwd=self.root, text=True).strip()

    def commit(self, message, body=None):
        self.git("add", "version.txt", "version-code.txt", ".release-please-manifest.json", "CHANGELOG.md")
        args = ("-m", body) if body else ()
        self.git("commit", "-qm", message, "--allow-empty", *args)
        return self.git("rev-parse", "HEAD")

    def set_version(self, version, code):
        (self.root / "version.txt").write_text(f"{version}\n")
        (self.root / "version-code.txt").write_text(f"{code}\n")
        (self.root / ".release-please-manifest.json").write_text(json.dumps({".": version}))
        (self.root / "CHANGELOG.md").write_text(f"# Changelog\n\n## {version}\n\nRelease notes\n")

    def run_release(self, command, status=0, **env):
        self.output.write_text("")
        result = subprocess.run(
            ["bash", str(SCRIPT), command], cwd=self.root, env={**self.env, **env},
            capture_output=True, text=True,
        )
        self.assertEqual(result.returncode == 0, status == 0, result.stderr)
        return self.output.read_text()

    def nightly(self, code, **changes):
        return {
            "tag_name": "nightly", "draft": False, "prerelease": True,
            "author": {"login": "release[bot]"},
            "body": f"Nightly build\n\n<!-- global-search-nightly:{self.target}:{code} -->",
            **changes,
        }

    def pending_nightly(self, published, pending):
        release = self.nightly(published)
        release["body"] += f"\n<!-- global-search-nightly-pending:{self.target}:{pending} -->"
        return release

    def test_source_version_only_allows_preparing_a_release_pr(self):
        self.state.write_text(json.dumps({
            "releases": [self.nightly(2)],
            "tags": {"v99.0.0": self.bootstrap, "nightly": self.target},
        }))
        self.assertEqual(self.run_release("pending"), "")
        self.assertEqual(self.run_release("version"), "value=0.0.1\ncode=1\n")
        release = {"RELEASE_VERSION": "0.0.1", "RELEASE_SHA": self.target}
        self.run_release("draft", status=1, **release)
        self.run_release("publish", status=1, **release)
        self.state.write_text(json.dumps({"tags": {"v0.0.1": self.target}}))
        self.run_release("pending", status=1)

    def test_reads_only_a_trusted_published_nightly_code(self):
        self.state.write_text(json.dumps({"releases": [self.nightly(99, tag_name="nightly-old")]}))
        result = self.run_release_output("nightly-code")
        self.assertEqual(result, "0\n")
        self.state.write_text(json.dumps({"releases": [self.nightly(2)]}))
        self.assertEqual(self.run_release_output("nightly-code"), "2\n")
        self.state.write_text(json.dumps({"releases": [self.pending_nightly(2, 4)]}))
        self.assertEqual(self.run_release_output("nightly-code"), "4\n")
        self.state.write_text(json.dumps({"releases": [self.nightly(2, draft=True)]}))
        self.assertEqual(self.run_release_output("nightly-code"), "0\n")
        marker = self.nightly(2)["body"]
        pending_marker = self.pending_nightly(2, 4)["body"].splitlines()[-1]
        invalid = (
            self.nightly(2, draft=True, author={"login": "github-actions[bot]"}),
            self.nightly(2, prerelease=False),
            self.nightly(2, author={"login": "github-actions[bot]"}),
            self.nightly(2, body="Missing marker"),
            self.nightly(2, body=f"{marker}\n{marker}"),
            self.nightly(2, body="<!-- global-search-nightly:invalid:2 -->"),
            self.nightly("02"), self.nightly("2100000001"),
            self.pending_nightly(2, 1), self.pending_nightly(2, 2),
            self.pending_nightly(2, "2100000001"),
            self.nightly(2, body=f"{marker}\n{pending_marker}\n{pending_marker}"),
            self.nightly(2, body=f"{marker}\n<!-- global-search-nightly-pending:invalid:4 -->"),
            self.nightly(2, body=pending_marker),
        )
        for release in invalid:
            with self.subTest(release=release):
                self.state.write_text(json.dumps({"releases": [release]}))
                self.run_release("nightly-code", status=1)

    def run_release_output(self, command):
        return subprocess.check_output(
            ["bash", str(SCRIPT), command], cwd=self.root, env=self.env, text=True,
        )

    def test_metadata_checks_manifest_and_android_limit(self):
        for code in ("0", "01", "2100000001", "99999999999"):
            with self.subTest(code=code):
                self.set_version("2.0.0", code)
                self.commit("Try invalid version code")
                self.run_release("version", status=1)
        self.set_version("42.20000.30000", "2100000000")
        self.commit("Set maximum code with large SemVer components")
        self.assertEqual(self.run_release("version"), "value=42.20000.30000\ncode=2100000000\n")
        (self.root / ".release-please-manifest.json").write_text('{".": "42.0.0"}')
        self.commit("Mismatch the manifest")
        self.run_release("version", status=1)

    def prepare_pr(self, version="24.6.1", base_code="1"):
        head = "b" * 40
        return {
            "pr": {
                "number": 7, "state": "open", "draft": False,
                "user": {"login": "release[bot]"},
                "base": {"ref": "master", "sha": self.target},
                "head": {"ref": BRANCH, "sha": head, "repo": {"full_name": REPO}},
                "labels": [{"name": "autorelease: pending"}],
                "title": f"chore(master): release {version}",
            },
            "files": {head: METADATA_FILES[:]},
            "contents": {
                self.target: {"version.txt": "0.0.1\n", "version-code.txt": base_code + "\n"},
                head: {
                    "version.txt": version + "\n",
                    ".release-please-manifest.json": json.dumps({".": version}),
                    "CHANGELOG.md": (
                        f"# Changelog\n\n## [{version}]"
                        f"(https://github.com/{REPO}/compare/v0.0.1...v{version}) (2026-12-17)\n"
                        "\n[Another link](https://example.invalid/details)\n\n"
                    ),
                },
            },
            "updated_head": "c" * 40,
            "merge_sha": "d" * 40,
        }

    def test_release_pr_counter_is_independent_of_semver_and_reused_on_retry(self):
        state = self.prepare_pr()
        state["check_state"] = "FAILURE"
        self.state.write_text(json.dumps(state))
        self.run_release("merge", status=1)
        state = json.loads(self.state.read_text())
        updated = state["updated_head"]
        self.assertEqual(state["counter_updates"], 1)
        self.assertEqual(state["contents"][updated]["version-code.txt"], "2\n")
        self.assertEqual(
            state["contents"][updated]["CHANGELOG.md"],
            "# Changelog\n\n## 24.6.1 (2026-12-17)\n\n[Another link](https://example.invalid/details)\n\n",
        )
        self.assertNotIn("merges", state)
        state["check_state"] = "SUCCESS"
        self.state.write_text(json.dumps(state))
        self.assertEqual(self.run_release("merge"), f"sha={state['merge_sha']}\n")
        state = json.loads(self.state.read_text())
        self.assertEqual(state["counter_updates"], 1)
        self.assertEqual(state["merges"], 1)
        self.assertEqual(state["merge_message"], "<!-- release-run:123 -->")

    def test_nightly_advancing_refreshes_the_open_release_pr_once(self):
        state = self.prepare_pr("0.1.0")
        state["check_state"] = "FAILURE"
        self.state.write_text(json.dumps(state))
        self.run_release("merge", status=1)
        state = json.loads(self.state.read_text())
        self.assertEqual(state["contents"][state["updated_head"]]["version-code.txt"], "2\n")

        state.update(releases=[self.pending_nightly(2, 3)], updated_head="e" * 40)
        self.state.write_text(json.dumps(state))
        self.run_release("merge", status=1)
        state = json.loads(self.state.read_text())
        self.assertEqual(state["contents"][state["updated_head"]]["version-code.txt"], "4\n")
        self.assertEqual(state["counter_updates"], 2)

        state["check_state"] = "SUCCESS"
        self.state.write_text(json.dumps(state))
        self.assertEqual(self.run_release("merge"), f"sha={state['merge_sha']}\n")
        self.assertEqual(json.loads(self.state.read_text())["counter_updates"], 2)

    def test_retry_rejects_a_release_pr_based_on_newer_master(self):
        self.state.write_text(json.dumps(self.prepare_pr()))
        self.run_release("merge", status=1, GITHUB_RUN_ATTEMPT="2", GITHUB_SHA=self.bootstrap)
        state = json.loads(self.state.read_text())
        self.assertNotIn("counter_updates", state)
        self.assertNotIn("merges", state)

    def test_release_pr_requires_exact_check_names(self):
        state = self.prepare_pr()
        state["check_responses"] = [[
            {"name": "precheck", "state": "SUCCESS"},
            {"name": "img (draft)", "state": "SUCCESS"},
        ], [
            {"name": "check", "state": "FAILURE"},
        ]]
        self.state.write_text(json.dumps(state))
        self.run_release("merge", status=1)
        state = json.loads(self.state.read_text())
        self.assertNotIn("merges", state)
        self.assertEqual(state["check_responses"], [])

    def test_merged_release_retries_use_the_same_commit_and_clear_the_label(self):
        self.set_version("0.1.0", "3")
        (self.root / "CHANGELOG.md").write_text("# Changelog\n\n## 0.1.0 (2026-12-17)\n\nRelease notes\n")
        merged = self.commit("chore(master): release 0.1.0")
        latest = self.commit("Advance master after release PR")
        state = self.prepare_pr("0.1.0")
        state["releases"] = [self.nightly(2)]
        state["pr"].update(state="closed", merge_commit_sha=merged, merged_at="2026-01-01")
        self.state.write_text(json.dumps(state))
        self.assertEqual(self.run_release("pending", GITHUB_SHA=latest), f"sha={merged}\n")
        self.git("checkout", "--detach", merged)
        self.assertEqual(self.run_release("version"), "value=0.1.0\ncode=3\n")
        release = {"RELEASE_VERSION": "0.1.0", "RELEASE_SHA": merged}
        self.run_release("draft", **release)
        draft = json.loads(self.state.read_text())["releases"][-1]
        self.assertEqual(draft["name"], "Global Search 0.1.0")
        self.assertIn("show baseline search results", draft["body"].lower())
        self.assertIn(f"https://github.com/{REPO}/releases/download/v0.1.0/global-search-0.1.0.apk", draft["body"])
        self.assertIn(f"https://github.com/{REPO}/commits/{merged}", draft["body"])
        self.assertIn(f"https://github.com/{REPO}/tree/{merged}", draft["body"])
        self.assertNotIn("Nightly", draft["body"])
        self.assertTrue(draft["body"].endswith(
            f"<!-- global-search-stable:v0.1.0:{merged} -->\n<!-- release-run:123 -->"
        ))
        self.git("reset", "--hard", latest)
        self.assertEqual(self.run_release("pending", GITHUB_SHA=latest), f"sha={merged}\n")
        apk = self.root / "global-search-0.1.0.apk"
        apk.write_bytes(b"mock artifact")
        state = json.loads(self.state.read_text())
        state["releases"][0] = self.pending_nightly(2, 3)
        self.state.write_text(json.dumps(state))
        self.run_release("pending", status=1, GITHUB_SHA=latest)
        self.run_release("publish", status=1, APK_PATH=str(apk), **release)
        self.assertNotIn("publishes", json.loads(self.state.read_text()))
        state["releases"][0] = self.nightly(2)
        self.state.write_text(json.dumps(state))
        self.run_release("publish", APK_PATH=str(apk), **release)

        state = json.loads(self.state.read_text())
        self.assertEqual(state["pr"]["labels"], [{"name": "autorelease: tagged"}])
        state["pr"]["labels"].append({"name": "autorelease: pending"})
        self.state.write_text(json.dumps(state))
        self.assertEqual(self.run_release("pending", GITHUB_RUN_ATTEMPT="2"), "complete=true\n")
        self.assertEqual(self.run_release("pending", GITHUB_RUN_ID="125"), "")
        state = json.loads(self.state.read_text())
        self.assertEqual(state["publishes"], 1)
        self.assertNotIn({"name": "autorelease: pending"}, state["pr"]["labels"])

    def test_retry_resumes_its_squash_and_stops_before_a_later_release(self):
        self.set_version("0.2.0", "2")
        merged = self.commit("chore(master): release 0.2.0", "<!-- release-run:123 -->")
        state = self.prepare_pr("0.2.0")
        state["pr"].update(state="closed", merge_commit_sha=merged, merged_at="2026-01-01")
        self.state.write_text(json.dumps(state))
        latest = self.commit("fix(search): refine selection after first release")
        retry = {"GITHUB_RUN_ATTEMPT": "2"}
        self.assertEqual(self.run_release("pending", **retry), f"sha={merged}\n")
        self.run_release("pending", status=1, GITHUB_RUN_ID="124", **retry)

        self.git("checkout", "--detach", merged)
        release = {"RELEASE_VERSION": "0.2.0", "RELEASE_SHA": merged, "GITHUB_RUN_ID": "125"}
        self.run_release("draft", **release)
        apk = self.root / "global-search-0.2.0.apk"
        apk.write_bytes(b"mock artifact")
        self.run_release("publish", APK_PATH=str(apk), **release)
        self.git("reset", "--hard", latest)
        self.assertEqual(self.run_release("pending", **retry), "complete=true\n")
        self.run_release("pending", status=1, GITHUB_RUN_ID="124", **retry)

        self.set_version("0.3.0", "3")
        later = self.commit("chore(master): release 0.3.0", "<!-- release-run:126 -->")
        state = json.loads(self.state.read_text())
        state["pr"].update(title="chore(master): release 0.3.0", merge_commit_sha=later)
        self.state.write_text(json.dumps(state))
        self.run_release("pending", status=1, **retry)
        self.assertEqual(self.run_release("pending", GITHUB_RUN_ID="127"), f"sha={later}\n")
        next_release = {"RELEASE_VERSION": "0.3.0", "RELEASE_SHA": later, "GITHUB_RUN_ID": "126"}
        state["tags"]["v0.2.0"] = latest
        self.state.write_text(json.dumps(state))
        self.run_release("draft", status=1, **next_release)
        self.assertEqual(len(json.loads(self.state.read_text())["releases"]), 1)

        state["tags"]["v0.2.0"] = merged
        self.state.write_text(json.dumps(state))
        self.run_release("draft", **next_release)
        draft = json.loads(self.state.read_text())["releases"][-1]
        self.assertEqual(draft["name"], "Global Search 0.3.0")
        self.assertIn("refine selection after first release", draft["body"].lower())
        self.assertIn(f"https://github.com/{REPO}/compare/{merged}...{later}", draft["body"])
        self.assertNotIn("show baseline search results", draft["body"].lower())
        self.run_release("pending", status=1, **retry)
        self.assertEqual(json.loads(self.state.read_text())["publishes"], 1)

    def test_stable_draft_requires_current_changelog_entry(self):
        self.set_version("0.1.0", "2")
        (self.root / "CHANGELOG.md").write_text("# Changelog\n\n## 0.1.0\n\n## 0.0.1\n\nOld notes.\n")
        merged = self.commit("chore(master): release 0.1.0")
        self.run_release("draft", status=1, RELEASE_VERSION="0.1.0", RELEASE_SHA=merged)
        self.assertEqual(json.loads(self.state.read_text())["releases"], [])

    def test_first_stable_refuses_foreign_draft_and_unexpected_assets(self):
        self.set_version("0.1.0", "2")
        merged = self.commit("chore(master): release 0.1.0")
        later = self.commit("Subsequent change on master")
        state = self.prepare_pr("0.1.0")
        state["pr"].update(state="closed", merge_commit_sha=merged, merged_at="2026-01-01")
        foreign = {
            "id": 10, "tag_name": "v0.1.0", "target_commitish": later, "draft": True,
            "prerelease": False, "author": {"login": "github-actions[bot]"}, "assets": [],
            "body": "Foreign draft",
        }
        for author, body in (
            ("github-actions[bot]", f"<!-- global-search-stable:v0.1.0:{later} -->"),
            ("release[bot]", "Draft without the stable release marker"),
        ):
            with self.subTest(author=author):
                state["releases"] = [{**foreign, "author": {"login": author}, "body": body}]
                self.state.write_text(json.dumps(state))
                self.run_release("pending", status=1)
                self.git("checkout", "--detach", later)
                self.run_release("draft", status=1, RELEASE_VERSION="0.1.0", RELEASE_SHA=later)
                self.git("reset", "--hard", merged)
                self.assertEqual(json.loads(self.state.read_text())["releases"], state["releases"])

        state["releases"] = []
        self.state.write_text(json.dumps(state))
        release = {"RELEASE_VERSION": "0.1.0", "RELEASE_SHA": merged}
        self.run_release("draft", **release)
        clean = json.loads(self.state.read_text())
        state = json.loads(self.state.read_text())
        state["releases"][0]["assets"] = [{"name": "unexpected.txt", "state": "uploaded"}]
        self.state.write_text(json.dumps(state))
        self.run_release("pending", status=1)
        self.run_release("draft", status=1, **release)

        clean["attach_unexpected_asset"] = True
        self.state.write_text(json.dumps(clean))
        apk = self.root / "global-search-0.1.0.apk"
        apk.write_bytes(b"mock artifact")
        self.run_release("publish", status=1, APK_PATH=str(apk), **release)
        state = json.loads(self.state.read_text())
        self.assertNotIn("publishes", state)
        self.assertTrue(state["releases"][0]["draft"])

    def test_release_pr_rejects_extra_files_counter_jumps_and_overflow(self):
        state = self.prepare_pr()
        head = state["pr"]["head"]["sha"]
        state["files"][head].append(".github/workflows/release.yml")
        self.state.write_text(json.dumps(state))
        self.run_release("merge", status=1)
        self.assertNotIn("counter_updates", json.loads(self.state.read_text()))

        state = self.prepare_pr()
        state["files"][head].append("version-code.txt")
        state["contents"][head]["version-code.txt"] = "1000\n"
        self.state.write_text(json.dumps(state))
        self.run_release("merge", status=1)
        self.assertNotIn("merges", json.loads(self.state.read_text()))

        self.state.write_text(json.dumps(self.prepare_pr(base_code="2100000000")))
        self.run_release("merge", status=1)
        self.assertNotIn("counter_updates", json.loads(self.state.read_text()))


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--mock-gh":
        mock_gh(sys.argv[2:])
    else:
        unittest.main()
