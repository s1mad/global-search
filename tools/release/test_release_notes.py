import os
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import release_notes


REPOSITORY = "https://github.com/s1mad/global-search"
WARNING = "Automated nightly build. May contain bugs or unfinished features."
NO_CHANGES = "No user-facing changes in this build."


class ReleaseNotesTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(directory.name)
        self.git("init", "-q")
        self.git("config", "user.email", "test@example.com")
        self.git("config", "user.name", "Test")
        self.base = self.commit("feat: old change")

    def git(self, *args):
        return subprocess.check_output(["git", *args], text=True).strip()

    def commit(self, title):
        self.git("commit", "--allow-empty", "-qm", title)
        return self.git("rev-parse", "HEAD")

    def render(self, sha, base, *, nightly=False, previous=None):
        tag = "nightly" if nightly else "v1.0.0"
        return release_notes.render_notes(REPOSITORY, sha, base, nightly=nightly,
                                          asset_name="global-search-1.0.0.apk", tag=tag, previous_sha=previous)

    def test_shared_structure_and_footer(self):
        previous = self.commit("feat(search): add suggestions (#12)")
        self.commit("fix: keep focus")
        self.commit("perf: load faster")
        self.commit("ci: update checks")
        self.commit("fix(ci): repair packaging task")
        self.commit("feat: add suggestions")
        sha = self.commit("feat(search)!: replace a deprecated option")
        stable = self.render(sha, self.base, previous=previous)
        nightly = self.render(sha, self.base, nightly=True, previous=previous)
        notes = [
            "### New features\n\n- Add suggestions",
            "### Improvements\n\n- Load faster",
            "### Bug fixes\n\n- Keep focus",
            "### Breaking changes\n\n- Replace a deprecated option",
        ]
        for body, tag in ((stable, "v1.0.0"), (nightly, "nightly")):
            links = f"[Download APK]({REPOSITORY}/releases/download/{tag}/global-search-1.0.0.apk)"
            links += f" · [Full changelog]({REPOSITORY}/compare/{self.base}...{sha})"
            links += f" · [Source code]({REPOSITORY}/tree/{sha})"
            expected = notes + [links]
            if tag == "nightly":
                expected = [WARNING] + expected + [f"[Previous Nightly]({REPOSITORY}/compare/{previous}...{sha})"]
            self.assertEqual(body, "\n\n".join(expected))

    def test_breaking_changes_take_priority_over_duplicate_entries(self):
        self.commit("feat!: change file access")
        sha = self.commit("feat: change file access")
        notes = self.render(sha, self.base)
        self.assertIn("### Breaking changes\n\n- Change file access", notes)
        self.assertNotIn("### New features", notes)
        self.assertEqual(notes.count("- Change file access"), 1)

    def test_initial_summary_combines_with_later_changes(self):
        sha = self.commit("fix: restore app focus")
        with patch.object(release_notes, "INITIAL_SHA", self.base), patch.object(
            release_notes, "INITIAL_SECTIONS", {"New features": ["Search files and SMS."]},
        ):
            body = self.render(sha, None)
            self.assertIn("### New features\n\n- Search files and SMS.", body)
            self.assertIn("### Bug fixes\n\n- Restore app focus", body)
            self.assertNotIn("Old change", body)
            self.assertIn(f"[Full changelog]({REPOSITORY}/commits/{sha})", body)
            self.assertNotIn("Restore app focus", self.render(self.base, None))

    def test_divergent_bases_use_history_and_skip_previous_link(self):
        previous = self.commit("feat: old branch suggestion")
        self.git("checkout", "--orphan", "rewritten")
        sha = self.commit("feat: search bookmarks")
        with patch.object(release_notes, "INITIAL_SHA", self.base):
            first = self.render(sha, None, nightly=True, previous=previous)
            later = self.render(sha, self.base, nightly=True, previous=previous)
        for body in (first, later):
            self.assertIn("- Search bookmarks", body)
            self.assertNotIn("Old branch suggestion", body)
            self.assertNotIn("/compare/", body)
            self.assertNotIn("[Previous Nightly]", body)
            self.assertIn(f"[Full changelog]({REPOSITORY}/commits/{sha})", body)

    def test_empty_user_changes_and_duplicate_comparisons(self):
        sha = self.commit("test: extend coverage")
        stable = self.render(sha, self.base)
        nightly = self.render(sha, self.base, nightly=True, previous=self.base)
        self.assertTrue(stable.startswith(NO_CHANGES))
        self.assertTrue(nightly.startswith(f"{WARNING}\n\n{NO_CHANGES}"))
        self.assertNotIn("[Previous Nightly]", nightly)

    def test_bullets_preserve_plain_punctuation_and_escape_markup(self):
        self.commit("feat: left-handed mode version 1.2.")
        self.commit("fix: - handle [bad](https://bad.example) @person <!-- marker -->")
        self.commit("fix: 1. keep the list safe")
        sha = self.commit("fix: www.bad.example is plain text")
        notes = self.render(sha, self.base)
        self.assertIn("- Left-handed mode version 1.2.", notes)
        self.assertIn("- &#45; handle &#91;bad&#93;", notes)
        self.assertIn("- 1&#46; keep the list safe", notes)
        self.assertNotIn("https://bad.example", notes)
        self.assertNotIn("www.bad.example", notes.lower())
        self.assertNotIn("@person", notes)
        self.assertNotIn("<!--", notes)

    def test_body_stays_bounded_without_limiting_entries_per_section(self):
        first = [f"feat: feature number {number}" for number in range(25)]
        more = [f"fix: bug number {number} " + "_:" * 50 for number in range(25, 300)]
        sha = self.commit("fix: fix a regression")
        with patch.object(release_notes.subprocess, "check_output", return_value="\n".join(first + more)):
            body = self.render(sha, self.base)
        self.assertEqual(body.count("- Feature number "), 25)
        self.assertLess(len(body.encode("utf-8")), 50_000)
        self.assertIn("[Full changelog]", body)
        self.assertIn("[Download APK]", body)


if __name__ == "__main__":
    unittest.main()
