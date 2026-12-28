#!/usr/bin/env bash
# Run inside a fresh clone of your empty personal SimpleTagGame repository.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
for c in git gh codex apksigner keytool cmp unzip; do
  command -v "$c" >/dev/null || { echo "Install $c first. See README.md."; exit 1; }
done
gh auth status --hostname github.com
login=$(gh api user --jq .login)
uid=$(gh api user --jq .id)
repo=$(gh repo view --json nameWithOwner --jq .nameWithOwner)
[[ "${repo,,}" == "${login,,}/simpletaggame" ]] || { echo "Check origin. Saw $repo"; exit 1; }
if git rev-parse --verify HEAD >/dev/null 2>&1; then
  echo 'This bootstrap expects an empty repository. Existing commits left alone.'
  exit 1
fi
[[ -z "$(git ls-remote --heads origin)" ]] || { echo 'Remote has branches. Check the existing repository.'; exit 1; }
git symbolic-ref HEAD refs/heads/main
git config user.name >/dev/null || git config --local user.name "$login"
git config user.email >/dev/null || git config --local user.email "${uid}+${login}@users.noreply.github.com"
[[ -d "$HOME/storage/downloads" && -w "$HOME/storage/downloads" ]] || { echo 'Run termux-setup-storage first.'; exit 1; }
for f in tools/*.sh; do bash -n "$f"; done
codex --version
printf 'Ready in %s for %s. Nothing pushed.\n' "$PWD" "$repo"
