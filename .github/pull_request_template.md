Use a draft while work is in progress. Opening a ready PR or selecting **Ready for review** starts the build, formatting and image checks. Each new push to the ready PR runs them again.

If a fork needs formatting, download the `kotlin-format` artifact, extract it, apply `git apply format.patch` and push the fix to your PR branch.
