set -euo pipefail

api="repos/${GITHUB_REPOSITORY:?}"
release_branch=release-please--branches--master
stable_version='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
commit_sha='^[a-f0-9]{40}$'
max_code=2100000000

fail() {
  echo "$*" >&2
  exit 1
}

version_code() {
  local code=$1
  [[ "$code" =~ ^[1-9][0-9]{0,9}$ ]] && ((code <= max_code)) ||
    fail "version-code.txt must contain an integer from 1 to $max_code."
  printf '%s\n' "$code"
}

version_metadata() {
  local ref=$1 version code
  version=$(git show "$ref:version.txt") || return
  code=$(git show "$ref:version-code.txt") || return
  [[ "$version" =~ $stable_version ]] || fail "Invalid stable version: $version."
  code=$(version_code "$code") || return
  git show "$ref:.release-please-manifest.json" |
    jq -e --arg version "$version" '. == {".": $version}' >/dev/null ||
    fail "version.txt and the release manifest disagree."
  printf '%s %s\n' "$version" "$code"
}

verify_version_advance() {
  local previous=$1 next=$2
  [[ "$previous" =~ $stable_version && "$next" =~ $stable_version && "$next" != "$previous" &&
    "$(printf '%s\n' "$previous" "$next" | sort -V | tail -1)" == "$next" ]] ||
    fail "The proposed release must advance the Android version on master."
}

find_release() {
  gh api "$api/releases" --paginate --slurp |
    jq -c --arg tag "$1" '
      flatten | map(select(.tag_name == $tag)) |
      if length > 1 then error("Multiple releases use " + $tag) else .[0] end
    '
}

tag_sha() {
  local tag=$1 existing
  existing=$(gh api "$api/git/matching-refs/tags/$tag" |
    jq -r --arg ref "refs/tags/$tag" '.[] | select(.ref == $ref) | .ref') || return
  if [[ -n "$existing" ]]; then
    gh api "$api/commits/$tag" --jq .sha
  fi
}

verify_tag() {
  local tag=$1 sha=$2 existing
  existing=$(tag_sha "$tag")
  [[ -z "$existing" || "$existing" == "$sha" ]] ||
    fail "$tag points to a different commit."
}

find_merged_pr() {
  local sha=$1 version=$2
  gh api "$api/commits/$sha/pulls" --paginate --slurp |
    jq -er --arg sha "$sha" --arg actor "${APP_SLUG:?}[bot]" \
      --arg branch "$release_branch" --arg version "$version" '
      flatten | map(select(.merged_at != null and .merge_commit_sha == $sha and .base.ref == "master"
        and .head.ref == $branch and .user.login == $actor
        and .title == ("chore(master): release " + $version))) |
      if length == 1 then .[0] else error("Expected one matching merged release PR") end
    '
}

mark_tagged() {
  local pr=$1 number
  number=$(jq -er .number <<< "$pr")
  GH_TOKEN="${APP_TOKEN:?}" gh api --method POST "$api/issues/$number/labels" \
    -f 'labels[]=autorelease: tagged' >/dev/null
  if jq -e 'any(.labels[]; .name == "autorelease: pending")' <<< "$pr" >/dev/null; then
    GH_TOKEN="$APP_TOKEN" gh api --method DELETE "$api/issues/$number/labels/autorelease%3A%20pending"
  fi
}

release_marker() {
  [[ "${GITHUB_RUN_ID:?}" =~ ^[1-9][0-9]*$ ]] || fail "Invalid workflow run ID."
  printf '<!-- release-run:%s -->\n' "$GITHUB_RUN_ID"
}

pending_release() {
  local metadata version code current_release release_commit pr marker
  metadata=$(version_metadata HEAD)
  read -r version code <<< "$metadata"
  current_release=$(find_release "v$version")
  if [[ "${GITHUB_RUN_ATTEMPT:-1}" != 1 ]]; then
    marker=$(release_marker)
    local completed
    completed=$(gh api "$api/releases" --paginate --slurp |
      jq -r --arg marker "$marker" '
        flatten | any(.draft == false and .prerelease == false and
          .author.login == "github-actions[bot]" and ((.body // "") | contains($marker)))
      ')
    if [[ "$completed" == true ]] &&
        ! jq -e --arg marker "$marker" '(.body // "") | contains($marker)' <<< "$current_release" >/dev/null; then
      echo "complete=true" >> "$GITHUB_OUTPUT"
      return
    fi
  fi
  if [[ "$current_release" != null ]]; then
    release_commit=$(jq -er '
      select(.prerelease == false and .author.login == "github-actions[bot]") |
      .target_commitish | select(test("^[a-f0-9]{40}$"))
    ' <<< "$current_release")
    git merge-base --is-ancestor "$release_commit" HEAD ||
      fail "The release commit must be in master history."
    [[ "$(version_metadata "$release_commit")" == "$metadata" ]] ||
      fail "The release commit has different Android version metadata."
  elif [[ "$version" == 0.1.0 && "$code" == 1 ]]; then
    release_commit="${GITHUB_SHA:?}"
    [[ "$release_commit" =~ $commit_sha ]]
    git merge-base --is-ancestor "$release_commit" HEAD
    [[ "$(version_metadata "$release_commit")" == "$metadata" ]]
  else
    release_commit=$(git log --first-parent -1 --format=%H -- version.txt version-code.txt)
  fi

  if [[ "$version" != 0.1.0 || "$code" != 1 ]]; then
    [[ "$release_commit" == "$(git log --first-parent -1 --format=%H -- version.txt version-code.txt)" ]]
    pr=$(find_merged_pr "$release_commit" "$version")
    local previous_version previous_code changes
    changes=$(git diff --name-status --no-renames "$release_commit^" "$release_commit")
    [[ "$changes" == $'M\t.release-please-manifest.json\nM\tCHANGELOG.md\nM\tversion-code.txt\nM\tversion.txt' ]] ||
      fail "The merged release PR changed an invalid set of files."
    [[ "$(version_metadata "$release_commit")" == "$metadata" ]]
    metadata=$(version_metadata "$release_commit^")
    read -r previous_version previous_code <<< "$metadata"
    verify_version_advance "$previous_version" "$version"
    ((code == previous_code + 1)) || fail "The merged release must increment version-code.txt by one."
  fi

  if jq -e 'type == "object" and .draft == false' <<< "$current_release" >/dev/null; then
    [[ "$(tag_sha "v$version")" == "$release_commit" ]]
    if [[ -n "${pr:-}" ]] && jq -e 'any(.labels[]; .name == "autorelease: pending")' <<< "$pr" >/dev/null; then
      mark_tagged "$pr"
    fi
    marker=$(release_marker)
    if jq -e --arg marker "$marker" '(.body // "") | contains($marker)' <<< "$current_release" >/dev/null; then
      echo "complete=true" >> "$GITHUB_OUTPUT"
    fi
    return
  fi

  verify_tag "v$version" "$release_commit"
  echo "sha=$release_commit" >> "$GITHUB_OUTPUT"
  if [[ "$version" == 0.1.0 && "$code" == 1 ]]; then
    echo "bootstrap=true" >> "$GITHUB_OUTPUT"
  fi
}

read_remote_file() {
  gh api "$api/contents/$2?ref=$1" --jq '.content' | base64 --decode
}

add_version_code() {
  local head=$1 code=$2 payload
  payload=$(jq -n --arg repo "$GITHUB_REPOSITORY" --arg branch "$release_branch" \
    --arg head "$head" --arg contents "$(printf '%s\n' "$code" | base64)" '
    {
      query: "mutation($input: CreateCommitOnBranchInput!) { createCommitOnBranch(input: $input) { commit { oid } } }",
      variables: {input: {
        branch: {repositoryNameWithOwner: $repo, branchName: $branch},
        expectedHeadOid: $head,
        message: {headline: "build: increment Android version code"},
        fileChanges: {additions: [{path: "version-code.txt", contents: $contents}]}
      }}
    }
  ')
  gh api graphql --input - --jq '.data.createCommitOnBranch.commit.oid' <<< "$payload"
}

release_pr_files() {
  gh api "$api/compare/$1...$2" | jq -ce --arg base "$1" '
    select(.merge_base_commit.sha == $base) | .files |
    select(type == "array" and all(.[]; .previous_filename == null and (.status | IN("added", "modified")))) |
    map(.filename) | sort |
    select(. == [".release-please-manifest.json", "CHANGELOG.md", "version.txt"] or
      . == [".release-please-manifest.json", "CHANGELOG.md", "version-code.txt", "version.txt"])
  '
}

merge_release_pr() {
  local number head pr files checks state merged base existing_tag old_version version old_code next_code code tree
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
      any(.labels[]; .name == "autorelease: pending")) |
    .head.sha | select(test("^[a-f0-9]{40}$"))
  ' <<< "$pr")
  jq -e --arg head "$head" '.sha == null or .sha == $head' <<< "${RELEASE_PR:-null}" >/dev/null
  base=$(jq -er '.base.sha | select(test("^[a-f0-9]{40}$"))' <<< "$pr")
  files=$(release_pr_files "$base" "$head") ||
    fail "The release PR is out of date or has an invalid set of files."

  version=$(read_remote_file "$head" version.txt)
  old_version=$(read_remote_file "$base" version.txt)
  verify_version_advance "$old_version" "$version"
  jq -e --arg version "$version" '.title == ("chore(master): release " + $version)' <<< "$pr" >/dev/null
  read_remote_file "$head" .release-please-manifest.json |
    jq -e --arg version "$version" '. == {".": $version}' >/dev/null
  existing_tag=$(tag_sha "v$version")
  [[ "$(find_release "v$version")" == null && -z "$existing_tag" ]] ||
    fail "The proposed stable release tag is already in use."

  code=$(read_remote_file "$base" version-code.txt)
  old_code=$(version_code "$code")
  next_code=$(version_code "$((old_code + 1))")
  if [[ "$(jq length <<< "$files")" == 3 ]]; then
    head=$(add_version_code "$head" "$next_code")
    [[ "$head" =~ $commit_sha ]]
    files=$(release_pr_files "$base" "$head")
  fi
  [[ "$(jq length <<< "$files")" == 4 ]]
  tree=$(gh api "$api/git/commits/$head" --jq .tree.sha)
  gh api "$api/git/trees/$tree" |
    jq -e --argjson files "$files" '
      [.tree[] | select(.path as $path | $files | index($path)) |
        select(.mode == "100644") | .path] | sort == $files
    ' >/dev/null
  code=$(read_remote_file "$head" version-code.txt)
  [[ "$(version_code "$code")" == "$next_code" ]] ||
    fail "The release PR must increment version-code.txt by one."

  for ((attempt = 0; attempt < 120; attempt++)); do
    pr=$(gh api "$api/pulls/$number")
    jq -e --arg head "$head" --arg base "$base" --arg version "$version" '
      .state == "open" and .draft == false and .head.sha == $head and .base.sha == $base and
      .title == ("chore(master): release " + $version) and
      any(.labels[]; .name == "autorelease: pending")
    ' <<< "$pr" >/dev/null
    if checks=$(GH_TOKEN="${CHECKS_TOKEN:?}" gh pr checks "$number" --repo "$GITHUB_REPOSITORY" \
      --required --json name,state); then
      if jq -e 'map(select(.state == "SUCCESS") | .name) | contains(["check", "img"])' <<< "$checks" >/dev/null; then
        merged=$(gh api --method PUT "$api/pulls/$number/merge" -f merge_method=squash -f sha="$head")
        local sha
        sha=$(jq -er 'select(.merged == true) | .sha | select(test("^[a-f0-9]{40}$"))' <<< "$merged")
        gh api "$api/git/commits/$sha" |
          jq -e --arg tree "$tree" --arg base "$base" '.tree.sha == $tree and [.parents[].sha] == [$base]' >/dev/null ||
          fail "The merge did not match the reviewed release PR."
        echo "sha=$sha" >> "$GITHUB_OUTPUT"
        return
      fi
    fi
    if [[ -n "$checks" ]]; then
      state=$(jq -r 'map(select(.state | IN("FAILURE", "TIMED_OUT", "CANCELLED", "ACTION_REQUIRED", "STARTUP_FAILURE"))) | length' <<< "$checks")
      if ((state > 0)); then
        fail "A required check failed for release PR #$number."
      fi
    fi
    sleep 10
  done
  fail "Timed out waiting for required checks on release PR #$number."
}

draft_id() {
  jq -er --arg sha "${RELEASE_SHA:?}" '
    select(.draft and .prerelease == false and .target_commitish == $sha and
      .author.login == "github-actions[bot]") | .id
  '
}

reserve_draft() {
  local tag release id notes body marker
  tag="v${RELEASE_VERSION:?}"
  [[ "$(git rev-parse HEAD)" == "${RELEASE_SHA:?}" ]]
  verify_tag "$tag" "$RELEASE_SHA"
  release=$(find_release "$tag")
  marker=$(release_marker)
  if [[ "$release" != null ]]; then
    id=$(draft_id <<< "$release")
    body=$(jq -r '.body // ""' <<< "$release")
    if [[ "$body" != *"$marker"* ]]; then
      gh api --method PATCH "$api/releases/$id" -f body="$body"$'\n\n'"$marker" |
        draft_id >/dev/null
    fi
    return
  fi
  notes=$(awk -v version="$RELEASE_VERSION" '
    /^## / {
      if (matched) exit
      matched = $0 == "## " version || index($0, "## [" version "](") == 1
      next
    }
    matched { print }
  ' CHANGELOG.md)
  [[ -n "${notes//[[:space:]]/}" ]] || fail "Release notes are missing for $RELEASE_VERSION."
  gh api --method POST "$api/releases" -f tag_name="$tag" -f target_commitish="$RELEASE_SHA" \
    -f name="$RELEASE_VERSION" -F draft=true -F prerelease=false -f body="$notes"$'\n\n'"$marker" |
    draft_id >/dev/null
}

publish_release() {
  local tag apk release id digest asset_digest pr
  tag="v${RELEASE_VERSION:?}"
  apk="${APK_PATH:?}"
  release=$(find_release "$tag")
  id=$(draft_id <<< "$release")
  verify_tag "$tag" "$RELEASE_SHA"

  digest="sha256:$(sha256sum "$apk" | cut -d ' ' -f 1)"
  asset_digest=$(jq -r --arg name "${apk##*/}" '.assets[] | select(.name == $name) | .digest // empty' <<< "$release")
  if [[ "$asset_digest" != "$digest" ]]; then
    gh release upload "$tag" "$apk" --clobber --repo "$GITHUB_REPOSITORY"
  fi
  gh api "$api/releases/$id" | jq -e --arg sha "$RELEASE_SHA" --arg name "${apk##*/}" --arg digest "$digest" '
    .draft and .prerelease == false and .target_commitish == $sha and
    any(.assets[]; .name == $name and .state == "uploaded" and .digest == $digest)
  ' >/dev/null
  gh api --method PATCH "$api/releases/$id" -F draft=false -f make_latest=true |
    jq -er --arg tag "$tag" 'select(.draft == false and .prerelease == false and .tag_name == $tag) | .html_url'
  [[ "$(tag_sha "$tag")" == "$RELEASE_SHA" ]]
  if [[ "$RELEASE_VERSION" != 0.1.0 ]]; then
    pr=$(find_merged_pr "$RELEASE_SHA" "$RELEASE_VERSION")
    mark_tagged "$pr"
  fi
}

case "${1:?}" in
  pending) pending_release ;;
  merge) merge_release_pr ;;
  version)
    metadata=$(version_metadata HEAD)
    read -r version code <<< "$metadata"
    printf 'value=%s\ncode=%s\n' "$version" "$code" >> "$GITHUB_OUTPUT"
    ;;
  draft) reserve_draft ;;
  publish) publish_release ;;
  *) exit 2 ;;
esac
