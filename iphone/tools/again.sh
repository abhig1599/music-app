#!/bin/bash
# again.sh: when GitHub has no free Mac it cancels a job after 15 minutes. This starts such jobs again, until the app
# for a real iPhone is there. It stops at a real error, and after five hours. Needs GH_TOKEN, REPO and BRANCH.
set -euo pipefail
until_time=$(( $(date +%s) + ${PATIENCE:-18000} ))
run=$(gh api "repos/$REPO/actions/workflows/iphone.yml/runs?branch=$BRANCH&per_page=1" --jq '.workflow_runs[0].id')
echo "Watching https://github.com/$REPO/actions/runs/$run"
while [ "$(date +%s)" -lt "$until_time" ]; do
  files=$(gh api "repos/$REPO/actions/runs/$run/artifacts" --jq '[.artifacts[].name | select(startswith("JustMusic-iPhone"))] | length' || echo 0)
  if [ "$files" -gt 0 ]; then echo "::notice title=iPhone app::It is there."; exit 0; fi
  # a phone job that ran and failed is a real error; one without a single step never got a Mac
  broken=$(gh api "repos/$REPO/actions/runs/$run/jobs?filter=latest" --jq '[.jobs[] | select((.name | startswith("phone")) and .conclusion == "failure" and (.steps | length) > 0)] | length' || echo 0)
  if [ "$broken" -gt 0 ]; then echo "::error title=iPhone app::The build itself failed."; exit 1; fi
  if [ "$(gh api "repos/$REPO/actions/runs/$run" --jq .status || true)" = completed ]; then
    echo "$(date -u +%H:%M) no free Mac, asking again"
    gh api -X POST "repos/$REPO/actions/runs/$run/rerun-failed-jobs" > /dev/null || true
  fi
  sleep "${PAUSE:-60}"
done
echo "::error title=iPhone app::No free Mac for five hours."; exit 1
