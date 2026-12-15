set -euo pipefail

api="repos/${GITHUB_REPOSITORY:?}"
release_branch=release-please--branches--master

find_release() {
  gh api "$api/releases" --paginate --slurp |
    jq -c --arg tag "$1" '
      flatten | map(select(.tag_name == $tag)) |
      if length > 1 then error("Multiple releases use " + $tag) else .[0] end
    '
}

pending_release() {
  local version current_release release_commit
  version=$(<version.txt)
  current_release=$(find_release "v$version")
  if jq -e 'type == "object" and .draft == false' <<< "$current_release" >/dev/null; then
    return
  fi

  release_commit=$(git log -1 --format=%H -- version.txt)
  gh api "$api/commits/$release_commit/pulls" --paginate --slurp |
    jq -e --arg sha "$release_commit" --arg actor "${APP_SLUG:?}[bot]" \
      --arg branch "$release_branch" --arg version "$version" '
      flatten | any(.merged_at != null and .merge_commit_sha == $sha and .base.ref == "master"
        and .head.ref == $branch and .user.login == $actor
        and .title == ("chore(master): release " + $version))
    ' >/dev/null || {
      echo "The version on master has no published release or matching merged release PR." >&2
      return 1
    }
  echo "sha=$release_commit" >> "$GITHUB_OUTPUT"
}

merge_release_pr() {
  local number head pr files checks state merged base old_version version
  if [[ -z "${RELEASE_PR:-}" ]]; then
    number=$(gh api --method GET "$api/pulls" -f state=open -f base=master \
      -f head="${GITHUB_REPOSITORY%%/*}:$release_branch" | jq -r '.[0].number // empty')
    if [[ -z "$number" ]]; then
      return
    fi
  else
    number=$(jq -er '.number | select(type == "number" and . > 0 and floor == .)' <<< "$RELEASE_PR")
  fi
  pr=$(gh api "$api/pulls/$number")
  head=$(jq -er --arg repo "$GITHUB_REPOSITORY" --arg actor "${APP_SLUG:?}[bot]" \
    --arg branch "$release_branch" '
    select(.state == "open" and .draft == false and .user.login == $actor and
      .base.ref == "master" and .head.repo.full_name == $repo and .head.ref == $branch and
      any(.labels[]; .name == "autorelease: pending") and
      (.title | test("^chore\\(master\\): release [0-9]+\\.[0-9]+\\.[0-9]+$"))) |
    .head.sha | select(test("^[a-f0-9]{40}$"))
  ' <<< "$pr")
  jq -e --arg head "$head" '.sha == null or .sha == $head' <<< "${RELEASE_PR:-null}" >/dev/null
  base=$(jq -er '.base.sha | select(test("^[a-f0-9]{40}$"))' <<< "$pr")
  gh api "$api/compare/$base...$head" |
    jq -e --arg base "$base" '.merge_base_commit.sha == $base' >/dev/null || {
      echo "Release PR #$number is out of date with master." >&2
      return 1
    }
  files=$(gh api "$api/pulls/$number/files" --paginate --slurp)
  jq -e '
    flatten | (map(.filename) | sort) == [".release-please-manifest.json", "CHANGELOG.md", "version.txt"]
  ' <<< "$files" >/dev/null || {
    echo "The release PR contains unexpected files or is missing release metadata." >&2
    return 1
  }

  version=$(gh api "$api/contents/version.txt?ref=$head" --jq .content | base64 --decode)
  old_version=$(gh api "$api/contents/version.txt?ref=$base" --jq .content | base64 --decode)
  if [[ ! "$version" =~ ^[1-9][0-9]*\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ||
        "$version" == "$old_version" ||
        "$(printf '%s\n' "$old_version" "$version" | sort -V | tail -1)" != "$version" ]]; then
    echo "The proposed release must advance the Android version on master." >&2
    return 1
  fi
  jq -e --arg version "$version" '.title == ("chore(master): release " + $version)' <<< "$pr" >/dev/null
  gh api "$api/contents/.release-please-manifest.json?ref=$head" --jq .content |
    base64 --decode | jq -e --arg version "$version" '.["."] == $version' >/dev/null

  for ((attempt = 0; attempt < 120; attempt++)); do
    pr=$(gh api "$api/pulls/$number")
    jq -e --arg head "$head" --arg base "$base" \
      '.state == "open" and .head.sha == $head and .base.sha == $base' <<< "$pr" >/dev/null
    if checks=$(GH_TOKEN="${CHECKS_TOKEN:?}" gh pr checks "$number" --repo "$GITHUB_REPOSITORY" \
      --required --json name,state); then
      if jq -e 'map(select(.state == "SUCCESS") | .name) | contains(["check", "img"])' <<< "$checks" >/dev/null; then
        merged=$(gh api --method PUT "$api/pulls/$number/merge" -f merge_method=squash -f sha="$head")
        jq -er 'select(.merged == true) | .sha | select(test("^[a-f0-9]{40}$")) | "sha=" + .' \
          <<< "$merged" >> "$GITHUB_OUTPUT"
        return
      fi
      state=$(jq -r 'map(select(.state | IN("FAILURE", "TIMED_OUT", "CANCELLED", "ACTION_REQUIRED", "STARTUP_FAILURE"))) | length' <<< "$checks")
      if ((state > 0)); then
        echo "A required check failed for release PR #$number." >&2
        return 1
      fi
    fi
    sleep 10
  done
  echo "Timed out waiting for required checks on release PR #$number." >&2
  return 1
}

inspect_draft() {
  local release
  release=$(find_release "v${RELEASE_VERSION:?}")
  if [[ "$release" != null ]]; then
    jq -e --arg sha "${RELEASE_SHA:?}" '.draft and .target_commitish == $sha' <<< "$release" >/dev/null
    echo "exists=true" >> "$GITHUB_OUTPUT"
  fi
}

publish_release() {
  local tag apk release id digest asset_digest existing_tag
  tag="v${RELEASE_VERSION:?}"
  apk="${APK_PATH:?}"
  release=$(find_release "$tag")
  id=$(jq -er --arg sha "${RELEASE_SHA:?}" 'select(.draft and .target_commitish == $sha) | .id' <<< "$release")
  existing_tag=$(gh api "$api/git/matching-refs/tags/$tag" |
    jq -r --arg ref "refs/tags/$tag" '.[] | select(.ref == $ref) | .ref')
  if [[ -n "$existing_tag" ]]; then
    gh api "$api/commits/$tag" | jq -e --arg sha "$RELEASE_SHA" '.sha == $sha' >/dev/null
  fi

  digest="sha256:$(sha256sum "$apk" | cut -d ' ' -f 1)"
  asset_digest=$(jq -r --arg name "${apk##*/}" '.assets[] | select(.name == $name) | .digest // empty' <<< "$release")
  if [[ "$asset_digest" != "$digest" ]]; then
    gh release upload "$tag" "$apk" --clobber --repo "$GITHUB_REPOSITORY"
  fi
  gh api "$api/releases/$id" | jq -e --arg sha "$RELEASE_SHA" --arg name "${apk##*/}" --arg digest "$digest" '
    .draft and .target_commitish == $sha and
    any(.assets[]; .name == $name and .state == "uploaded" and .digest == $digest)
  ' >/dev/null
  gh api --method PATCH "$api/releases/$id" -F draft=false |
    jq -er --arg tag "$tag" 'select(.draft == false and .tag_name == $tag) | .html_url'
  gh api "$api/commits/$tag" | jq -e --arg sha "$RELEASE_SHA" '.sha == $sha' >/dev/null
}

case "${1:?}" in
  pending) pending_release ;;
  merge) merge_release_pr ;;
  draft) inspect_draft ;;
  publish) publish_release ;;
  *) exit 2 ;;
esac
