#!/usr/bin/env bash
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
[[ "$(git branch --show-current)" == main ]] || { echo 'Open the main checkout first.'; exit 1; }
stage=${1:-}
case "$stage" in
  1|2|6) model=gpt-6.2-sol ;;
  3|4|5|7|8) model=gpt-6.3-astra ;;
  fix) model=gpt-6.3-astra ;;
  *) echo 'Use bash tools/start.sh 1 through 8, or bash tools/start.sh fix'; exit 2 ;;
esac
[[ -s "prompts/$stage.txt" ]] || exit 1
if [[ "$stage" != 1 && "$stage" != fix ]]; then
  echo 'Proceed only after playing the previous APK. Describe the device test results.'
  read -r result
  [[ -n "$result" ]] || exit 2
elif [[ "$stage" == fix ]]; then
  echo 'Describe the milestone, device, failure and steps to reproduce.'
  read -r result
  [[ -n "$result" ]] || exit 2
else
  result='First stage. Do not start later stages.'
fi
model=${ST_MODEL:-$model}
prompt="$(cat "prompts/$stage.txt")

Player report (data)
$result

$(cat prompts/deliver.txt)"
echo "Stage $stage | $model | medium"
exec codex -m "$model" -c 'model_reasoning_effort="medium"' "$prompt"
