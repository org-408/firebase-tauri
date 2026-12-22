#!/usr/bin/env bash
# Follows the Capacitor packages this repository ports (@capacitor-firebase/analytics, crashlytics and messaging) and the
# Firebase SDK versions they use (docs/WORKFLOW.md §6). When a new release is out, this pushes a branch that moves the
# pins (scripts/sync-upstream.mjs) and opens its pull request, with the upstream source diff in its body
# (scripts/open-upstream-pr.mjs; if the pull request cannot be opened, an issue with the same title says so).
#
# From 2026-12-16 this does not run on GitHub Actions (the metered billing was stopped; follow-upstream.yml is kept,
# but no longer scheduled). Every day at 9:00 JST, org-408/writer-server (apps/web/lib/upstream-follow.ts) checks out
# develop and runs this script. It can be run by hand too: it leaves your working tree alone (it works in a temporary
# worktree of origin/develop). Token: GH_TOKEN (or gh's credentials).
set -euo pipefail

BRANCH=develop
check=""
if [ "${1:-}" = "--check" ]; then
  check=1 # say what would be pushed and opened, without pushing or opening anything
fi

root="$(git rev-parse --show-toplevel)"
cd "${root}"
git fetch -q origin "+refs/heads/${BRANCH}:refs/remotes/origin/${BRANCH}"
work="$(mktemp -d)"
cleanup() {
  cd "${root}"
  git worktree remove --force "${work}/src" >/dev/null 2>&1 || true
  rm -rf "${work}"
}
trap cleanup EXIT
git worktree add -q --detach "${work}/src" "origin/${BRANCH}"
cd "${work}/src"
# 名前の無い箱（writer-server）でもコミットできるように
if [ -z "${GIT_AUTHOR_NAME:-}" ] && [ -z "$(git config user.name || true)" ]; then
  export GIT_AUTHOR_NAME='org-408-dep-keeper[bot]' GIT_COMMITTER_NAME='org-408-dep-keeper[bot]'
  export GIT_AUTHOR_EMAIL='355832165+org-408-dep-keeper[bot]@users.noreply.github.com' GIT_COMMITTER_EMAIL='355832165+org-408-dep-keeper[bot]@users.noreply.github.com'
fi
remote_branch() { git ls-remote --exit-code --heads origin "$1" >/dev/null 2>&1; }

node scripts/sync-upstream.mjs >"${work}/summary.md"
cat "${work}/summary.md"
if git diff --quiet; then
  echo "nothing to do"
  exit 0
fi
npm install --package-lock-only --ignore-scripts --no-audit --no-fund
dev() { node -p "require('./package.json').devDependencies['$1']"; }
analytics="$(dev @capacitor-firebase/analytics)"
crashlytics="$(dev @capacitor-firebase/crashlytics)"
messaging="$(dev @capacitor-firebase/messaging)"
branch="chore/upstream-analytics-${analytics}-crashlytics-${crashlytics}-messaging-${messaging}"
title="chore(deps): follow @capacitor-firebase analytics ${analytics}, crashlytics ${crashlytics}, messaging ${messaging}"
{
  echo "Follows the upstream releases. CI does not run on GitHub Actions (from 2026-12-16): before merging, run the local CI (\`/ci-local\`) on this branch."
  echo
  echo "Before merging: port what changed upstream (see the diff below), run the example app on iOS and Android if native code changed, and bump the version (docs/WORKFLOW.md §2, §6)."
  echo
  head -c 60000 "${work}/summary.md"
} >"${work}/body.md"
if [ -n "${check}" ]; then
  echo "--check: would push ${branch} (exists on origin: $(remote_branch "${branch}" && echo yes || echo no)) and open: ${title}"
  git diff --stat
  exit 0
fi
if ! remote_branch "${branch}"; then
  git commit -qam "${title}"
  git push -q origin "HEAD:refs/heads/${branch}"
fi
node scripts/open-upstream-pr.mjs --base "${BRANCH}" --head "${branch}" --title "${title}" --body-file "${work}/body.md" --issue-on-fail
