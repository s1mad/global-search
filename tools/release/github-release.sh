set -euo pipefail

api="repos/${GITHUB_REPOSITORY:?}"
release_branch=release-please--branches--master
stable_version='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
commit_sha='^[a-f0-9]{40}$'
max_code=2100000000
source_version=0.0.1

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

nightly_version_code() {
  local release codes published pending
  release=$(find_release nightly) || return
  if [[ "$release" == null ]]; then
    printf '0\n'
    return
  fi
  codes=$(jq -er --arg actor "${APP_SLUG:?}[bot]" '
    def code($kind):
      ("<!-- global-search-nightly" + $kind + ":") as $prefix |
      ($prefix + "[0-9a-f]{40}:(?<code>[1-9][0-9]{0,9}) -->$") as $pattern |
      map(select(contains($prefix))) |
      if length == 0 then null
      elif length == 1 and (.[0] | test("^" + $pattern)) then .[0] | capture($pattern).code
      else error("Invalid Nightly release marker")
      end;
    select(.prerelease == true and .author.login == $actor) |
    if .draft == true then "0"
    elif .draft == false then
      (.body // "") | split("\n") |
      [code(""), code("-pending")] | select(.[0] != null) | @tsv
    else empty
    end
  ' <<< "$release") || fail "The Nightly release has invalid version metadata."
  if [[ "$codes" == 0 ]]; then
    printf '0\n'
    return
  fi
  read -r published pending <<< "$codes"
  published=$(version_code "$published") || return
  if [[ -n "$pending" ]]; then
    pending=$(version_code "$pending") || return
    ((pending > published)) || fail "The Nightly reservation must advance the published code."
    printf '%s\n' "$pending"
  else
    printf '%s\n' "$published"
  fi
}

next_version_code() {
  local stable=$1 nightly
  nightly=$(nightly_version_code) || return
  version_code "$(( (stable > nightly ? stable : nightly) + 1 ))"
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

release_identity() {
  printf '<!-- global-search-stable:v%s:%s -->\n' "$1" "$2"
}

release_marker() {
  [[ "${GITHUB_RUN_ID:?}" =~ ^[1-9][0-9]*$ ]] || fail "Invalid workflow run ID."
  printf '<!-- release-run:%s -->\n' "$GITHUB_RUN_ID"
}

pending_release() {
  local metadata version code current_release release_commit pr marker
  local retry=false bound=false
  marker=$(release_marker)
  metadata=$(version_metadata HEAD)
  read -r version code <<< "$metadata"
  current_release=$(find_release "v$version")
  if [[ "${GITHUB_RUN_ATTEMPT:-1}" != 1 ]]; then
    retry=true
    local completed
    completed=$(gh api "$api/releases" --paginate --slurp |
      jq -r --arg marker "$marker" --arg actor "${APP_SLUG:?}[bot]" '
        flatten | any(.draft == false and .prerelease == false and
          .author.login == $actor and ((.body // "") | contains($marker)))
      ')
    if [[ "$completed" == true ]] &&
        ! jq -e --arg marker "$marker" '(.body // "") | contains($marker)' <<< "$current_release" >/dev/null; then
      echo "complete=true" >> "$GITHUB_OUTPUT"
      return
    fi
  fi
  if [[ "$version" == "$source_version" ]]; then
    local source_tag
    source_tag=$(tag_sha "v$version")
    [[ "$code" == 1 && "$current_release" == null && -z "$source_tag" ]] ||
      fail "The source version must have code 1 and no release or tag."
    if [[ "$retry" == true && "${GITHUB_SHA:?}" != "$(git rev-parse HEAD)" ]]; then
      fail "Master has advanced since this run started. Start a new Release Android run."
    fi
    return
  fi

  if [[ "$current_release" != null ]]; then
    release_commit=$(jq -er '.target_commitish | select(test("^[a-f0-9]{40}$"))' <<< "$current_release")
    RELEASE_VERSION="$version" RELEASE_SHA="$release_commit" stable_release_id <<< "$current_release" >/dev/null
    git merge-base --is-ancestor "$release_commit" HEAD ||
      fail "The release commit must be in master history."
    [[ "$(version_metadata "$release_commit")" == "$metadata" ]] ||
      fail "The release commit has different Android version metadata."
  else
    release_commit=$(git log --first-parent -1 --format=%H -- version.txt version-code.txt)
  fi

  if jq -e --arg marker "$marker" '(.body // "") | contains($marker)' <<< "$current_release" >/dev/null ||
      [[ "$(git show -s --format=%b "$release_commit")" == "$marker" ]]; then
    bound=true
  fi
  if [[ "$retry" == true && "$bound" == false && "${GITHUB_SHA:?}" != "$(git rev-parse HEAD)" ]]; then
    fail "This run started from an older master and has no current release. Start a new Release Android run."
  fi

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
  ((code > previous_code)) || fail "The merged release must advance version-code.txt."

  if jq -e 'type == "object" and .draft == false' <<< "$current_release" >/dev/null; then
    [[ "$(tag_sha "v$version")" == "$release_commit" ]]
    if [[ -n "${pr:-}" ]] && jq -e 'any(.labels[]; .name == "autorelease: pending")' <<< "$pr" >/dev/null; then
      mark_tagged "$pr"
    fi
    if [[ "$bound" == true ]]; then
      echo "complete=true" >> "$GITHUB_OUTPUT"
    fi
    return
  fi

  [[ "$code" == "$(next_version_code "$previous_code")" ]] ||
    fail "The merged stable release code does not follow the latest published Android code."
  verify_tag "v$version" "$release_commit"
  echo "sha=$release_commit" >> "$GITHUB_OUTPUT"
}

read_remote_file() {
  gh api "$api/contents/$2?ref=$1" --jq '.content' | base64 --decode
}

write_release_code() {
  local head=$1 code=$2 changelog=$3 payload
  payload=$(jq -n --arg repo "$GITHUB_REPOSITORY" --arg branch "$release_branch" \
    --arg head "$head" --arg contents "$(printf '%s\n' "$code" | base64)" --arg changelog "$changelog" '
    {
      query: "mutation($input: CreateCommitOnBranchInput!) { createCommitOnBranch(input: $input) { commit { oid } } }",
      variables: {input: {
        branch: {repositoryNameWithOwner: $repo, branchName: $branch},
        expectedHeadOid: $head,
        message: {headline: "build: increment Android version code"},
        fileChanges: {additions: ([{path: "version-code.txt", contents: $contents}] +
          if $changelog == "" then [] else [{path: "CHANGELOG.md", contents: $changelog}] end)}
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
  if [[ "${GITHUB_RUN_ATTEMPT:-1}" != 1 && "$base" != "${GITHUB_SHA:?}" ]]; then
    fail "Master has advanced since this run started. Start a new Release Android run."
  fi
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
  next_code=$(next_version_code "$old_code")
  code=$old_code
  if [[ "$(jq length <<< "$files")" == 4 ]]; then
    code=$(read_remote_file "$head" version-code.txt)
    code=$(version_code "$code")
    ((code > old_code && code <= next_code)) ||
      fail "The release PR has an invalid Android version code."
  fi
  local changelog="" original normalized comparison
  if [[ "$old_version" == "$source_version" ]]; then
    comparison="## [$version](https://github.com/$GITHUB_REPOSITORY/compare/v$source_version...v$version)"
    original=$(read_remote_file "$head" CHANGELOG.md | jq -Rs .)
    normalized=$(jq -c --arg link "$comparison" --arg title "## $version" '
      split("\n") | (map(startswith("## ")) | index(true)) as $first |
      if $first != null and (.[$first] | startswith($link)) then
        .[$first] |= ($title + ltrimstr($link))
      else . end | join("\n")
    ' <<< "$original")
    if [[ "$normalized" != "$original" ]]; then
      changelog=$(jq -r '@base64' <<< "$normalized")
    fi
  fi
  if ((code < next_code)) || [[ -n "$changelog" ]]; then
    head=$(write_release_code "$head" "$next_code" "$changelog")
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
    fail "The release PR must use the next Android version code."

  for ((attempt = 0; attempt < 120; attempt++)); do
    pr=$(gh api "$api/pulls/$number")
    jq -e --arg head "$head" --arg base "$base" --arg version "$version" '
      .state == "open" and .draft == false and .head.sha == $head and .base.sha == $base and
      .title == ("chore(master): release " + $version) and
      any(.labels[]; .name == "autorelease: pending")
    ' <<< "$pr" >/dev/null
    if checks=$(GH_TOKEN="${CHECKS_TOKEN:?}" gh pr checks "$number" --repo "$GITHUB_REPOSITORY" \
      --required --json name,state); then
      if jq -e '
        any(.[]; .name == "check" and .state == "SUCCESS") and
        any(.[]; .name == "img" and .state == "SUCCESS")
      ' <<< "$checks" >/dev/null; then
        local marker
        marker=$(release_marker)
        merged=$(gh api --method PUT "$api/pulls/$number/merge" -f merge_method=squash -f sha="$head" \
          -f commit_title="chore(master): release $version" -f commit_message="$marker")
        local sha
        sha=$(jq -er 'select(.merged == true) | .sha | select(test("^[a-f0-9]{40}$"))' <<< "$merged")
        gh api "$api/git/commits/$sha" |
          jq -e --arg tree "$tree" --arg base "$base" --arg marker "$marker" '
            .tree.sha == $tree and [.parents[].sha] == [$base] and
            (.message | split("\n") | index($marker) != null)
          ' >/dev/null ||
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

stable_release_id() {
  local asset="global-search-${RELEASE_VERSION:?}.apk" identity
  identity=$(release_identity "$RELEASE_VERSION" "${RELEASE_SHA:?}")
  jq -er --arg sha "$RELEASE_SHA" --arg tag "v$RELEASE_VERSION" --arg actor "${APP_SLUG:?}[bot]" \
    --arg identity "$identity" --arg asset "$asset" --argjson draft "${1:-null}" '
      select(.prerelease == false and .target_commitish == $sha and .tag_name == $tag and
        .author.login == $actor and ($draft == null or .draft == $draft) and
        ((.body // "") | split("\n") | index($identity) != null) and
        (.assets | type == "array" and length <= 1 and all(.[]; .name == $asset))) | .id
    '
}

stable_notes_base() {
  local metadata version release sha
  metadata=$(version_metadata "$RELEASE_SHA^") || return
  version=${metadata% *}
  if [[ "$version" == "$source_version" ]]; then
    return
  fi
  release=$(find_release "v$version") || return
  sha=$(jq -er '.target_commitish | select(test("^[a-f0-9]{40}$"))' <<< "$release") ||
    fail "The previous stable release v$version is missing."
  RELEASE_VERSION="$version" RELEASE_SHA="$sha" stable_release_id false <<< "$release" >/dev/null ||
    fail "The previous stable release v$version has invalid metadata."
  [[ "$(tag_sha "v$version")" == "$sha" ]] && git merge-base --is-ancestor "$sha" "$RELEASE_SHA^" &&
    [[ "$(version_metadata "$sha")" == "$metadata" ]] ||
    fail "The previous stable release v$version does not match the release history."
  printf '%s\n' "$sha"
}

reserve_draft() {
  local tag release id notes body marker identity base_sha script_dir
  tag="v${RELEASE_VERSION:?}"
  [[ "$RELEASE_VERSION" != "$source_version" ]] || fail "The source version cannot be published."
  [[ "$(git rev-parse HEAD)" == "${RELEASE_SHA:?}" ]]
  verify_tag "$tag" "$RELEASE_SHA"
  release=$(find_release "$tag")
  marker=$(release_marker)
  identity=$(release_identity "$RELEASE_VERSION" "$RELEASE_SHA")
  if [[ "$release" != null ]]; then
    id=$(stable_release_id true <<< "$release")
    body=$(jq -r '.body // ""' <<< "$release")
    if [[ "$body" != *"$marker"* ]]; then
      gh api --method PATCH "$api/releases/$id" -f body="$body"$'\n\n'"$marker" |
        stable_release_id true >/dev/null
    fi
    return
  fi
  notes=$(awk -v version="$RELEASE_VERSION" '
    /^## / {
      if (matched) exit
      matched = $0 == "## " version || index($0, "## " version " (") == 1 ||
        index($0, "## [" version "](") == 1
      next
    }
    matched { print }
  ' CHANGELOG.md)
  [[ -n "${notes//[[:space:]]/}" ]] || fail "Release notes are missing for $RELEASE_VERSION."
  base_sha=$(stable_notes_base)
  script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
  notes=$(python3 "$script_dir/stable_notes.py" "https://github.com/$GITHUB_REPOSITORY" \
    "$RELEASE_SHA" "$base_sha" "global-search-$RELEASE_VERSION.apk" "$tag")
  gh api --method POST "$api/releases" -f tag_name="$tag" -f target_commitish="$RELEASE_SHA" \
    -f name="Global Search $RELEASE_VERSION" -F draft=true -F prerelease=false \
    -f body="$notes"$'\n\n'"$identity"$'\n'"$marker" |
    stable_release_id true >/dev/null
}

publish_release() {
  local tag apk release id digest asset_digest pr metadata version code nightly
  tag="v${RELEASE_VERSION:?}"
  [[ "$RELEASE_VERSION" != "$source_version" ]] || fail "The source version cannot be published."
  metadata=$(version_metadata "${RELEASE_SHA:?}")
  read -r version code <<< "$metadata"
  [[ "$version" == "$RELEASE_VERSION" ]] || fail "The release version differs from the commit metadata."
  pr=$(find_merged_pr "$RELEASE_SHA" "$RELEASE_VERSION")
  nightly=$(nightly_version_code)
  ((code > nightly)) || fail "The stable release code must exceed the published Nightly code."
  apk="${APK_PATH:?}"
  [[ "${apk##*/}" == "global-search-$RELEASE_VERSION.apk" ]] ||
    fail "The signed APK has an unexpected file name."
  release=$(find_release "$tag")
  id=$(stable_release_id true <<< "$release")
  verify_tag "$tag" "$RELEASE_SHA"

  digest="sha256:$(sha256sum "$apk" | cut -d ' ' -f 1)"
  asset_digest=$(jq -r --arg name "${apk##*/}" '.assets[] | select(.name == $name) | .digest // empty' <<< "$release")
  if [[ "$asset_digest" != "$digest" ]]; then
    gh release upload "$tag" "$apk" --clobber --repo "$GITHUB_REPOSITORY"
  fi
  release=$(gh api "$api/releases/$id")
  [[ "$(stable_release_id true <<< "$release")" == "$id" ]] ||
    fail "The release draft changed after uploading the APK."
  jq -e --arg digest "$digest" '
    .assets | length == 1 and .[0].state == "uploaded" and .[0].digest == $digest
  ' <<< "$release" >/dev/null
  release=$(gh api --method PATCH "$api/releases/$id" -F draft=false -f make_latest=true)
  [[ "$(stable_release_id false <<< "$release")" == "$id" ]]
  jq -er .html_url <<< "$release"
  [[ "$(tag_sha "$tag")" == "$RELEASE_SHA" ]]
  mark_tagged "$pr"
}

case "${1:?}" in
  pending) pending_release ;;
  nightly-code) nightly_version_code ;;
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
