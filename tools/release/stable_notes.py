import sys

from release_notes import render_notes


if __name__ == "__main__":
    repository, sha, base_sha, asset_name, tag = sys.argv[1:]
    print(render_notes(repository, sha, base_sha or None, nightly=False, asset_name=asset_name, tag=tag))
