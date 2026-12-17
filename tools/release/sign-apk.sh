set -euo pipefail

tools="${ANDROID_HOME:?}/build-tools/36.1.0"
work_dir=$(mktemp -d)
trap 'rm -rf "$work_dir"' EXIT
keystore="$work_dir/release.p12"
artifact_dir=app/build/outputs/apk/release
unsigned_apk="$artifact_dir/app-release-unsigned.apk"
signed_apk="${RUNNER_TEMP:?}/global-search-${RELEASE_VERSION:?}.apk"

umask 077
printf '%s' "${ANDROID_KEYSTORE_BASE64:?}" | base64 --decode > "$keystore"
unset ANDROID_KEYSTORE_BASE64
"$tools/zipalign" -P 16 -f 4 "$unsigned_apk" "$work_dir/aligned.apk"
sign_arguments=(sign --ks "$keystore" --ks-type PKCS12)
if [[ -n "${ANDROID_KEY_ALIAS:-}" ]]; then
  sign_arguments+=(--ks-key-alias "$ANDROID_KEY_ALIAS")
fi
export ANDROID_KEY_PASSWORD="${ANDROID_KEY_PASSWORD:-$ANDROID_KEYSTORE_PASSWORD}"
"$tools/apksigner" "${sign_arguments[@]}" \
  --ks-pass env:ANDROID_KEYSTORE_PASSWORD --key-pass env:ANDROID_KEY_PASSWORD \
  --out "$signed_apk" "$work_dir/aligned.apk"

certificate=$("$tools/apksigner" verify --print-certs "$signed_apk" |
  sed -n 's/^Signer #[0-9][0-9]* certificate SHA-256 digest: //p')
expected_certificate=145c949619cf9dd86d62054daeab469b0abba1945ef52664671aa8bac4c536eb
if [[ "$certificate" != "$expected_certificate" ]]; then
  echo "The APK signer does not match the signing certificate of Global Search." >&2
  exit 1
fi

version_code="${RELEASE_VERSION_CODE:?}"
if [[ ! "$version_code" =~ ^[1-9][0-9]{0,9}$ ]] || ((version_code > 2100000000)); then
  echo "The expected Android version code is out of range." >&2
  exit 1
fi
jq -e --argjson code "$version_code" --arg version "$RELEASE_VERSION" '
  .elements | length == 1 and
  .[0].versionCode == $code and .[0].versionName == $version
' "$artifact_dir/output-metadata.json" >/dev/null
"$tools/aapt" dump badging "$signed_apk" |
  awk -v expected="package: name='com.simad.global_search' versionCode='$version_code' versionName='$RELEASE_VERSION'" \
    'index($0, expected " ") == 1 { matched = 1 } END { exit !matched }'
echo "path=$signed_apk" >> "${GITHUB_OUTPUT:?}"
