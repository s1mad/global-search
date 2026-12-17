import hashlib
import json
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch


SCRIPT = Path(__file__).with_name("nightly.py").resolve()
BOT = "release-app[bot]"
DOWNLOAD = "https://github.com/s1mad/global-search/releases/download/nightly/"
DRAFT_DOWNLOAD = "https://github.com/s1mad/global-search/releases/download/untagged-fixture/"


def mock_gh(args):
    path = Path(os.environ["MOCK_GH_STATE"])
    state = json.loads(path.read_text())
    if args[0] == "release":
        assert args[1:3] == ["upload", "nightly"], args
        apk = Path(args[3])
        assert "+" not in apk.name, apk.name
        assert state["release"]["draft"] or "global-search-nightly-pending" in state["release"]["body"]
        digest = hashlib.sha256(apk.read_bytes()).hexdigest()
        state["assets"].append({
            "id": max((asset["id"] for asset in state["assets"]), default=0) + 1,
            "name": apk.name,
            "state": "uploaded",
            "digest": "sha256:" + (("0" * 64) if state.get("bad_digest") else digest),
            "browser_download_url": (DRAFT_DOWNLOAD if state["release"]["draft"] else DOWNLOAD) + apk.name,
            "uploader": {"login": BOT},
        })
        state["events"].append("upload")
        path.write_text(json.dumps(state))
        return
    assert args[0] == "api", args
    endpoint = args[1].removeprefix("repos/s1mad/global-search/")
    method = args[args.index("--method") + 1]
    payload = json.load(sys.stdin) if "--input" in args else None
    release = state.get("release")
    result = None
    if endpoint == "git/ref/heads/master":
        result = {"object": {"sha": state["master"]}}
    elif endpoint.startswith("git/matching-refs/tags/"):
        tag = endpoint.split("/")[-1]
        item = state["tags"].get(tag)
        result = [{"ref": f"refs/tags/{tag}", "object": {"type": "commit", "sha": item}}] if item else []
    elif endpoint == "git/refs/tags/nightly" and method == "PATCH":
        assert release and state["assets"] and "global-search-nightly-pending" in release["body"]
        state["tags"]["nightly"] = payload["sha"]
        result = {"object": {"sha": payload["sha"]}}
        restored = f"<!-- global-search-nightly:{payload['sha']}:" in release["body"]
        state.setdefault("moves", []).append(payload)
        state["events"].append("restore" if restored else "move")
    elif endpoint == "releases" and method == "GET":
        visible = release and (not release["draft"] or os.environ.get("APP_SLUG"))
        result = [[item for item in (release if visible else None, state.get("stable")) if item]
                  + state.get("additional_stable", [])]
    elif endpoint == "releases" and method == "POST":
        assert not release and payload["draft"] and payload["prerelease"]
        assert payload["make_latest"] == "false"
        result = state["release"] = {
            "id": 70, "author": {"login": BOT},
            "html_url": "https://github.com/s1mad/global-search/releases/tag/nightly", **payload,
        }
        state["events"].append("draft")
    elif endpoint == "releases/70/assets":
        result = [state["assets"]]
    elif endpoint == "releases/70" and method == "GET":
        result = release
    elif endpoint == "releases/70" and method == "PATCH":
        if payload.get("draft") is False:
            assert payload["prerelease"] and payload["make_latest"] == "false"
            assert any(f"[Download APK]({DOWNLOAD}{asset['name']})" in payload["body"] for asset in state["assets"])
            if state.get("fail_publish"):
                return 1
            if release["draft"]:
                assert len(state["assets"]) == 1
                asset = state["assets"][0]
                assert asset["browser_download_url"] == DRAFT_DOWNLOAD + asset["name"]
                asset["browser_download_url"] = DOWNLOAD + asset["name"]
                state["tags"]["nightly"] = payload["target_commitish"]
            assert state["tags"]["nightly"] == payload["target_commitish"]
            state["events"].append("publish")
        else:
            state["events"].append("reserve")
        release.update(payload)
        result = release
    elif endpoint.startswith("releases/assets/") and method == "DELETE":
        asset_id = int(endpoint.split("/")[-1])
        state["assets"] = [asset for asset in state["assets"] if asset["id"] != asset_id]
        state["events"].append("delete")
    else:
        raise AssertionError(args)
    path.write_text(json.dumps(state))
    if endpoint == "releases/70" and payload and payload.get("draft") is False and state.get("lost_response"):
        return 1
    if result is not None:
        print(json.dumps(result))


class NightlyTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        mock = self.root / "gh"
        mock.write_text(f'#!/bin/sh\nexec "{sys.executable}" "{Path(__file__).resolve()}" --mock-gh "$@"\n')
        mock.chmod(0o700)
        self.state = self.root / "gh.json"
        self.outputs = self.root / "outputs"
        self.env = {
            **os.environ,
            "PATH": f"{self.root}{os.pathsep}{os.environ['PATH']}",
            "MOCK_GH_STATE": str(self.state),
            "GITHUB_REPOSITORY": "s1mad/global-search",
            "GITHUB_OUTPUT": str(self.outputs),
            "GITHUB_RUN_ID": "42",
            "GITHUB_RUN_ATTEMPT": "1",
        }
        self.env.pop("APP_SLUG", None)
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.set_state(tags={}, assets=[], events=[])
        self.first = self.commit({"version.txt": "0.0.1\n", "version-code.txt": "1\n", "app/src/main/fixture": "one"})

    def git(self, *args):
        return subprocess.check_output(["git", *args], cwd=self.root, text=True).strip()

    def commit(self, files, subject="Fixture"):
        for name, contents in files.items():
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(contents)
        self.git("add", "--", *files)
        self.git("commit", "-qm", subject)
        sha = self.git("rev-parse", "HEAD")
        self.set_state(master=sha)
        return sha

    def get_state(self):
        return json.loads(self.state.read_text())

    def set_state(self, **changes):
        state = self.get_state() if self.state.exists() else {}
        self.state.write_text(json.dumps({**state, **changes}))

    def run_nightly(self, action, expected=0, **env):
        self.outputs.write_text("")
        result = subprocess.run([sys.executable, SCRIPT, action], cwd=self.root, text=True,
                                capture_output=True, env={**self.env, **env})
        self.assertEqual(result.returncode, expected, result.stdout + result.stderr)
        return dict(line.split("=", 1) for line in self.outputs.read_text().splitlines())

    def publish(self, target=None, *, status=0, attempt=1):
        target = target or self.run_nightly("plan")
        apk = self.root / f"global-search-{target['version']}.apk"
        apk.write_text(target["version"])
        env = {f"RELEASE_{name.upper()}": value for name, value in target.items() if name != "code"}
        self.run_nightly("publish", expected=status, APP_SLUG="release-app", APK_PATH=str(apk),
                         RELEASE_VERSION_CODE=target["code"], GITHUB_RUN_ATTEMPT=str(attempt), **env)

    def test_first_publish_skips_only_the_same_sha(self):
        plan = self.run_nightly("plan")
        self.assertEqual(plan["sha"], self.first)
        self.assertEqual(plan["code"], "2")
        self.assertRegex(plan["version"], rf"^0\.0\.1-nightly\.\d{{8}}\+{self.first[:7]}$")
        self.publish(plan)
        self.assertEqual(self.run_nightly("plan"), {})
        docs = self.commit({"docs/fixture.md": "documentation"}, "docs: update the setup guide")
        self.assertEqual(self.run_nightly("plan")["sha"], docs)
        self.publish()
        self.assertEqual(self.run_nightly("plan"), {})
        self.assertIn("### Documentation", self.get_state()["release"]["body"])
        self.assertEqual(self.get_state()["events"], ["draft", "upload", "publish", "reserve", "upload", "move",
                                                       "publish", "delete"])

    def test_first_publish_uses_the_public_download_url_for_the_draft_asset(self):
        self.publish()
        state = self.get_state()
        asset_name = state["assets"][0]["name"]
        self.assertIn(f"[Download APK]({DOWNLOAD}{asset_name})", state["release"]["body"])
        self.assertNotIn(DRAFT_DOWNLOAD, state["release"]["body"])

    def test_update_preserves_release_and_foreign_assets(self):
        self.publish()
        initial = self.get_state()
        foreign = dict(initial["assets"][0], id=999, name="foreign.apk", uploader={"login": "someone"})
        self.set_state(assets=[*initial["assets"], foreign], events=[])
        updated = self.commit({"app/build.gradle.kts": "changed"})
        self.publish()
        state = self.get_state()
        self.assertEqual(state["events"], ["reserve", "upload", "move", "publish", "delete"])
        self.assertEqual(state["tags"]["nightly"], updated)
        self.assertEqual(state["release"]["id"], initial["release"]["id"])
        self.assertEqual(len(state["assets"]), 2)
        self.assertIn(foreign, state["assets"])
        self.assertIn(f"<!-- global-search-nightly:{updated}:3 -->", state["release"]["body"])
        self.assertIn(f"{self.first}...{updated}", state["release"]["body"])

    def test_digest_failure_keeps_previous_download_and_reserves_code(self):
        self.publish()
        initial = self.get_state()["release"]["body"]
        failed_sha = self.commit({"app/src/main/fixture": "two"})
        self.set_state(bad_digest=True, events=[])
        self.publish(status=1)
        state = self.get_state()
        self.assertEqual(state["tags"]["nightly"], self.first)
        self.assertTrue(state["release"]["body"].startswith(initial))
        self.assertIn(f"<!-- global-search-nightly-pending:{failed_sha}:3 -->", state["release"]["body"])
        self.assertEqual(state["events"], ["reserve", "upload"])
        self.assertEqual(self.run_nightly("plan")["code"], "3")
        new_sha = self.commit({"app/src/main/fixture": "three"})
        self.set_state(bad_digest=False)
        plan = self.run_nightly("plan")
        self.assertEqual(plan["code"], "4")
        self.publish(plan, attempt=2)
        self.assertEqual(self.get_state()["tags"]["nightly"], new_sha)
        self.assertEqual(len(self.get_state()["assets"]), 1)

    def test_final_edit_failure_rolls_back_tag_and_can_retry(self):
        self.publish()
        changed = self.commit({"app/src/main/fixture": "two"})
        self.set_state(fail_publish=True, events=[])
        plan = self.run_nightly("plan")
        self.publish(plan, status=1)
        state = self.get_state()
        self.assertEqual(state["events"], ["reserve", "upload", "move", "restore"])
        self.assertEqual(state["tags"]["nightly"], self.first)
        self.assertIn(f"<!-- global-search-nightly:{self.first}:2 -->", state["release"]["body"])
        self.set_state(fail_publish=False)
        self.publish(attempt=2)
        self.assertEqual(self.get_state()["tags"]["nightly"], changed)
        self.assertIn(f"<!-- global-search-nightly:{changed}:3 -->", self.get_state()["release"]["body"])

    def test_retry_after_success_with_lost_response_keeps_published_build(self):
        self.publish()
        changed = self.commit({"app/src/main/fixture": "two"})
        self.set_state(lost_response=True, events=[])
        self.publish(status=1)
        state = self.get_state()
        self.assertEqual(state["events"], ["reserve", "upload", "move", "publish"])
        self.assertEqual(state["tags"]["nightly"], changed)
        self.assertIn(f"<!-- global-search-nightly:{changed}:3 -->", state["release"]["body"])
        self.assertEqual(self.run_nightly("plan"), {})

    def test_interruption_after_tag_move_can_recover_after_revert(self):
        self.publish()
        interrupted = self.commit({"app/src/main/fixture": "two"})
        state = self.get_state()
        state["tags"]["nightly"] = interrupted
        state["release"]["body"] += f"\n\n<!-- global-search-nightly-pending:{interrupted}:3 -->"
        self.set_state(**state)
        reverted = self.commit({"app/src/main/fixture": "one"})
        plan = self.run_nightly("plan")
        self.assertEqual(plan["code"], "4")
        self.publish(plan)
        self.assertEqual(self.get_state()["tags"]["nightly"], reverted)

    def test_old_build_and_unfinished_stable_do_not_publish(self):
        plan = self.run_nightly("plan")
        self.commit({"app/src/main/fixture": "two"})
        self.publish(plan)
        self.assertEqual(self.get_state()["events"], [])
        stable_sha = self.commit({"version.txt": "0.1.0\n", "version-code.txt": "10\n"})
        self.assertEqual(self.run_nightly("plan"), {})
        self.set_state(stable={"tag_name": "v0.1.0", "target_commitish": stable_sha, "draft": False,
                               "prerelease": False, "author": {"login": BOT}, "published_at": "2026-12-17T10:00:00Z",
                               "body": f"<!-- global-search-stable:v0.1.0:{stable_sha} -->"},
                       tags={"v0.1.0": stable_sha})
        self.assertEqual(self.run_nightly("plan")["code"], "11")

    def test_failed_first_upload_does_not_publish_a_draft(self):
        self.set_state(bad_digest=True)
        self.publish(status=1)
        state = self.get_state()
        self.assertTrue(state["release"]["draft"])
        self.assertNotIn("nightly", state["tags"])
        self.set_state(bad_digest=False, events=[])
        changed = self.commit({"app/src/main/fixture": "new attempt"})
        self.publish(attempt=2)
        state = self.get_state()
        self.assertFalse(state["release"]["draft"])
        self.assertEqual(state["tags"]["nightly"], changed)
        self.assertEqual(len(state["assets"]), 1)
        self.assertEqual(state["events"], ["reserve", "upload", "delete", "publish"])

    def test_foreign_draft_attachment_blocks_publication_without_deletion(self):
        self.set_state(bad_digest=True)
        self.publish(status=1)
        state = self.get_state()
        foreign = dict(state["assets"][0], id=999, name="foreign.apk", uploader={"login": "someone"})
        self.set_state(bad_digest=False, events=[], assets=[*state["assets"], foreign])
        self.publish(status=1, attempt=2)
        state = self.get_state()
        self.assertTrue(state["release"]["draft"])
        self.assertIn(foreign, state["assets"])
        self.assertNotIn("delete", state["events"])
        self.assertNotIn("publish", state["events"])

    def test_stable_code_above_pending_is_the_floor(self):
        self.publish()
        changed = self.commit({"app/src/main/fixture": "two"})
        self.set_state(bad_digest=True)
        self.publish(status=1)
        stable = self.commit({"version.txt": "0.1.0\n", "version-code.txt": "4\n"})
        state = self.get_state()
        state["release"]["body"] = state["release"]["body"].replace(changed, stable)
        state["tags"]["v0.1.0"] = stable
        state["stable"] = {"tag_name": "v0.1.0", "target_commitish": stable, "draft": False,
                           "prerelease": False, "author": {"login": BOT}, "published_at": "2026-12-17T10:00:00Z",
                           "body": f"<!-- global-search-stable:v0.1.0:{stable} -->"}
        self.set_state(**state)
        self.assertEqual(self.run_nightly("plan")["code"], "5")

    def test_rewritten_history_updates_only_the_owned_tag(self):
        self.publish()
        self.git("checkout", "--orphan", "rewritten")
        rewritten = self.commit({"app/src/main/fixture": "rewritten", "version.txt": "0.0.1\n",
                                 "version-code.txt": "1\n"}, "feat: create the new history")
        self.publish()
        state = self.get_state()
        self.assertEqual(state["tags"]["nightly"], rewritten)
        self.assertEqual(state["moves"], [{"sha": rewritten, "force": True}])
        self.assertIn("Create the new history", state["release"]["body"])
        self.assertNotIn("Compare with the previous Nightly", state["release"]["body"])

    def test_rewritten_history_rejects_an_unrelated_tag_target(self):
        self.publish()
        self.git("checkout", "--orphan", "rewritten")
        self.commit({"app/src/main/fixture": "rewritten", "version.txt": "0.0.1\n", "version-code.txt": "1\n"})
        self.set_state(tags={"nightly": "a" * 40}, events=[])
        self.publish(status=1)
        state = self.get_state()
        self.assertEqual(state["events"], [])
        self.assertEqual(state["tags"]["nightly"], "a" * 40)

    def test_return_to_published_sha_repairs_interrupted_tag_without_a_build(self):
        self.publish()
        interrupted = self.commit({"app/src/main/fixture": "two"})
        self.git("reset", "--hard", self.first)
        state = self.get_state()
        state["master"] = self.first
        state["tags"]["nightly"] = interrupted
        state["release"]["body"] += f"\n\n<!-- global-search-nightly-pending:{interrupted}:3 -->"
        self.set_state(**state)
        self.assertEqual(self.run_nightly("plan"), {"repair": self.first})
        self.assertEqual(self.run_nightly("verify", APP_SLUG="release-app", RELEASE_SHA=self.first), {})
        state = self.get_state()
        self.assertEqual(state["tags"]["nightly"], self.first)
        self.assertIn(f"<!-- global-search-nightly-pending:{interrupted}:3 -->", state["release"]["body"])
        self.assertEqual(self.run_nightly("plan"), {})

    def test_changelog_groups_commits_since_stable_and_escapes_titles(self):
        self.commit({"docs/before.md": "older"}, "docs: exclude the older docs")
        stable = self.commit({"version.txt": "0.1.0\n", "version-code.txt": "10\n"})
        self.set_state(stable={"tag_name": "v0.1.0", "target_commitish": stable, "draft": False,
                               "prerelease": False, "author": {"login": BOT}, "published_at": "2026-12-17T10:00:00Z",
                               "body": f"<!-- global-search-stable:v0.1.0:{stable} -->"},
                       tags={"v0.1.0": stable})
        feature = self.commit({"app/src/main/fixture": "two"}, "feat(search): add suggestions (#12)")
        self.publish()
        self.commit({"app/src/main/suggestions": "one"}, "perf: load suggestions faster")
        self.commit({"app/src/main/suggestions": "two"}, "feat: add suggestions")
        self.commit({"app/src/main/suggestions": "three"}, "test: cover suggestions")
        self.commit({"app/src/main/suggestions": "four"}, "feat(search)!: change the search API")
        updated = self.commit({"app/src/main/suggestions": "five"},
                              "fix: - handle [link](https://bad.example) @person <!-- global-search-nightly:x -->")
        self.publish()
        body = self.get_state()["release"]["body"]
        self.assertIn(f"Compare with stable v0.1.0](https://github.com/s1mad/global-search/compare/{stable}...{updated})",
                      body)
        self.assertIn(f"Compare with the previous Nightly](https://github.com/s1mad/global-search/compare/{feature}...{updated})",
                      body)
        for group in ("Breaking changes", "Features", "Improvements", "Bug fixes"):
            self.assertIn(f"### {group}", body)
        self.assertEqual(body.count("Add suggestions"), 1)
        self.assertIn("<summary>Tests</summary>", body)
        self.assertIn("Cover suggestions", body)
        for excluded in ("Exclude the older docs", "#12", "https://bad.example", "@person"):
            self.assertNotIn(excluded, body)
        self.assertIn("- &#45; handle &#91;link&#93;", body)
        self.assertEqual(body.count("<!-- global-search-nightly:"), 1)
        self.assertIn(f"`{updated[:7]}`](https://github.com/s1mad/global-search/commit/{updated})", body)

    def test_rewritten_master_uses_latest_stable_code_and_avoids_divergent_comparison(self):
        old = self.commit({"version.txt": "0.1.0\n", "version-code.txt": "10\n"})
        latest = self.commit({"version.txt": "0.2.0\n", "version-code.txt": "20\n"})
        self.git("checkout", "--orphan", "rewritten")
        new = self.commit({"app/src/main/fixture": "rewritten", "version.txt": "0.1.0\n",
                           "version-code.txt": "10\n"}, "Restore the old Android version on new history")
        old_release = {
            "tag_name": "v0.1.0", "target_commitish": old, "draft": False, "prerelease": False,
            "author": {"login": BOT}, "published_at": "2026-12-16T10:00:00Z",
            "body": f"<!-- global-search-stable:v0.1.0:{old} -->",
        }
        latest_release = {
            **old_release, "tag_name": "v0.2.0", "target_commitish": latest, "published_at": "2026-12-17T10:00:00Z",
            "body": f"<!-- global-search-stable:v0.2.0:{latest} -->",
        }
        self.set_state(stable=old_release, additional_stable=[latest_release], tags={"v0.1.0": old, "v0.2.0": latest})
        plan = self.run_nightly("plan")
        self.assertEqual(plan["code"], "21")
        self.publish(plan)
        body = self.get_state()["release"]["body"]
        self.assertIn("History differs from [stable v0.2.0]", body)
        self.assertIn(f"/commits/{new}", body)
        self.assertIn("### Other changes", body)
        self.assertNotIn("/compare/", body)

    def test_changelog_bounds_the_body_without_a_category_limit(self):
        import nightly

        first_lines = [f"{number:040x}\0feat: feature number {number}" for number in range(25)]
        more_lines = [f"{number:040x}\0chore: maintenance change {number} " + "_:" * 50 for number in range(25, 300)]
        with patch.object(nightly, "command", return_value="\n".join(first_lines + more_lines)), patch.dict(
            os.environ, {"GITHUB_REPOSITORY": "s1mad/global-search"},
        ):
            body = nightly.body_for("a" * 40, 2, "0.0.1-nightly.20261217+aaaaaaa")
        self.assertEqual(body.count("- Feature number "), 25)
        self.assertLess(len(body.encode("utf-8")), 50_000)
        self.assertIn("More commits are listed in the full history.", body)
        self.assertEqual(body.count("<details>"), body.count("</details>"))
        self.assertTrue(body.endswith(f"<!-- global-search-nightly:{'a' * 40}:2 -->"))

    def test_unowned_tag_is_rejected(self):
        self.set_state(tags={"nightly": self.first})
        self.publish(status=1)
        self.assertEqual(self.get_state()["events"], [])


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--mock-gh":
        sys.exit(mock_gh(sys.argv[2:]))
    unittest.main()
