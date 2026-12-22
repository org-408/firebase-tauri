#!/usr/bin/env bash
# 版の印 v<版>（annotated）を打って push する。2026-12-16 から GitHub Actions の auto-tag.yml を使わない
# （Actions の従量課金を止めたため）。版を上げる変更を develop にマージしたセッションが、この機械で手で打つ。
# docs/WORKFLOW.md
#
#   scripts/tag.sh          origin/develop の先頭に、その版の印を打つ
#   scripts/tag.sh <sha>    指定のコミットに打つ（版を上げる前の変更に付け直すとき）
#
# 版（下の PKGS の package.json と、Cargo.toml の workspace.package.version）が揃っていなければ止める。
# 印がもうあれば何もしない（何度打ってもよい）。
set -euo pipefail

BRANCH=develop
# 版を揃える package.json（先頭の版が印になる）
PKGS="package.json crates/tauri-plugin-firebase-analytics/package.json crates/tauri-plugin-firebase-crashlytics/package.json"
# 印を打ったあと（もうあったときも）にすること
after_tag() { :; }

say() { printf '%s\n' "tag: $*"; }
die() {
  printf '%s\n' "tag: $*" >&2
  exit 1
}

root="$(git rev-parse --show-toplevel)"
cd "${root}"
git fetch -q origin "${BRANCH}" --tags --force
sha="$(git rev-parse "${1:-origin/${BRANCH}}^{commit}")"

field() { git show "${sha}:$1" | node -e 'let s="";process.stdin.on("data",(d)=>(s+=d)).on("end",()=>console.log(JSON.parse(s).version))'; }
version=""
for pkg in ${PKGS}; do
  v="$(field "${pkg}")"
  [ -n "${version}" ] || version="${v}"
  [ "${v}" = "${version}" ] || die "${pkg} の版 (${v}) が ${PKGS%% *} の版 (${version}) と違います"
done
if git cat-file -e "${sha}:Cargo.toml" 2>/dev/null; then
  cargo="$(git show "${sha}:Cargo.toml" | sed -n '/^\[workspace.package\]/,/^\[/{s/^version = "\(.*\)"$/\1/p;}')"
  if [ -n "${cargo}" ] && [ "${cargo}" != "${version}" ]; then
    die "Cargo.toml の版 (${cargo}) と package.json の版 (${version}) が違います"
  fi
fi

tag="v${version}"
if git ls-remote --exit-code --tags origin "refs/tags/${tag}" >/dev/null 2>&1; then
  say "印 ${tag} はもうあるので打ちません（$(git rev-parse --short "refs/tags/${tag}^{commit}") を指している）"
else
  git rev-parse -q --verify "refs/tags/${tag}" >/dev/null || git tag -a "${tag}" -m "${tag}" "${sha}"
  [ "$(git rev-parse "refs/tags/${tag}^{commit}")" = "${sha}" ] || die "手元の印 ${tag} が ${sha:0:8} を指していません"
  git push -q origin "refs/tags/${tag}"
  say "印 ${tag} を ${sha:0:8} に打って push しました"
fi
after_tag "${tag}"
