#!/usr/bin/env bash
# Termux, at a completed milestone only. No remote key storage.
set -euo pipefail
umask 077
die() { echo "$*" >&2; exit 1; }
cd "$(git rev-parse --show-toplevel)"
[[ "$(git branch --show-current)" == main ]] || die 'Use the main checkout.'
for c in keytool apksigner gh unzip sha256sum timeout; do
  command -v "$c" >/dev/null || die "Missing $c. See README.md."
done
sha=$(git rev-parse HEAD)
v=$(git show "$sha:VERSION")
[[ "$v" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || die 'Invalid VERSION.'
kind=dev
if [[ "$v" != 0.* ]]; then kind=release; fi
name="SimpleTag-v$v.apk"
dest="$HOME/storage/downloads/SimpleTag"
[[ -d "$HOME/storage/downloads" ]] || die 'Run termux-setup-storage first.'
mkdir -p "$dest"
tmp=$(mktemp -d)
partial=''
cleanup() {
  if [[ -n "$partial" ]]; then rm -f -- "$partial"; fi
  rm -rf -- "$tmp"
}
trap cleanup EXIT
repo=$(gh repo view --json nameWithOwner --jq .nameWithOwner)
[[ "${repo,,}" == */simpletaggame ]] || die 'Wrong GitHub repo.'
export GH_REPO="$repo"
run=''
for ((i=0;i<36;i++)); do
  if run=$(gh run list --branch main --workflow android.yml --commit "$sha" \
       --limit 1 --json databaseId --jq '.[0].databaseId // empty') && [[ "$run" =~ ^[0-9]+$ ]]; then break; fi
  sleep 5
done
[[ "$run" =~ ^[0-9]+$ ]] || die 'No run for HEAD. Verify the push and Actions access.'
echo "https://github.com/$repo/actions/runs/$run"
if ! timeout 65m gh run watch "$run" --interval 12 --exit-status >"$tmp/watch" 2>&1; then
  tail -12 "$tmp/watch" >&2
  die "Inspect gh run view $run --log-failed. No APK installed or saved."
fi
[[ "$(gh run view "$run" --json headSha,conclusion --jq '.headSha+" "+.conclusion')" == "$sha success" ]] || die 'Commit or CI mismatch.'
gh run download "$run" --name "SimpleTag-$sha" --dir "$tmp/art"
cd "$tmp/art"
for f in "$name" SHA256SUMS commit.txt; do [[ -s "$f" && -f "$f" && ! -L "$f" ]] || die "Invalid $f"; done
[[ "$(cat commit.txt)" == "$sha" && "$(sha256sum "$name")" == "$(cat SHA256SUMS)" ]] || die 'Artifact checksum or commit mismatch.'
unzip -tqq "$name" AndroidManifest.xml
apksigner verify "$name"
keys="$HOME/.simpletag-signing/$kind"
if [[ ! -d "$keys" ]]; then
  mkdir -p "$keys"
  head -c 36 /dev/urandom | base64 > "$keys/password"
  keytool -genkeypair -noprompt -alias simpletag -keystore "$keys/key.p12" -storetype PKCS12 \
    -storepass:file "$keys/password" -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=SimpleTag $kind"
  echo "Back up $keys securely outside this checkout."
fi
[[ -s "$keys/password" && -s "$keys/key.p12" ]] || die 'Restore the original signing files before retrying.'
# PKCS12 uses the store password for the key. Pass the one-line file once.
apksigner sign --ks "$keys/key.p12" --ks-type PKCS12 --ks-key-alias simpletag \
  --ks-pass "file:$keys/password" \
  --v4-signing-enabled false --out "$tmp/final.apk" "$name"
apksigner verify --print-certs "$tmp/final.apk" > "$tmp/certs"
cert=$(keytool -exportcert -alias simpletag -keystore "$keys/key.p12" -storepass:file "$keys/password" | sha256sum | cut -d' ' -f1)
grep -Fqi "certificate SHA-256 digest: $cert" "$tmp/certs" || die 'Signing identity mismatch.'
# Keep previous downloads. Place repeated versions in separate directories.
if [[ -e "$dest/$name" ]]; then
  dest=$(mktemp -d "$dest/run-$run-XXXXXXXX")
fi
partial=$(mktemp "$dest/.incoming.XXXXXXXX")
cp "$tmp/final.apk" "$partial"
cmp "$tmp/final.apk" "$partial"
mv -n "$partial" "$dest/$name"
[[ ! -e "$partial" ]] || die 'File appeared concurrently. Retry.'
partial=''
echo "Saved $dest/$name"
sha256sum "$dest/$name"
