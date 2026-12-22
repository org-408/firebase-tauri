#!/usr/bin/env node
// 上流を追う PR を開く（scripts/follow-upstream.sh から呼ぶ）。gh の無い箱（writer-server の定時）でも動くように、
// GitHub の API を fetch で叩く。鍵は GH_TOKEN（無ければ `gh auth token`）。値は出さない。
//
//   node scripts/open-upstream-pr.mjs --head <branch> --title <title> --body-file <file> [--base develop] [--issue-on-fail]
//
// そのブランチの PR がもうあれば（閉じたものも）何もしない。PR を開けなかったとき --issue-on-fail なら、
// 同じ題の Issue（無ければ）を開き、開くためのリンクを書く（Issue が知らせなので、そのときは成功で終わる）。
import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';

const opts = { base: 'develop', issueOnFail: false };
const argv = process.argv.slice(2);
for (let i = 0; i < argv.length; i++) {
  const a = argv[i];
  if (a === '--head') opts.head = argv[++i];
  else if (a === '--title') opts.title = argv[++i];
  else if (a === '--body-file') opts.bodyFile = argv[++i];
  else if (a === '--base') opts.base = argv[++i];
  else if (a === '--issue-on-fail') opts.issueOnFail = true;
  else throw new Error(`unknown argument: ${a}`);
}
if (!opts.head || !opts.title || !opts.bodyFile) throw new Error('--head, --title and --body-file are required');

const token =
  process.env.GH_TOKEN ||
  process.env.GITHUB_TOKEN ||
  execFileSync('gh', ['auth', 'token'], { encoding: 'utf8' }).trim();
const remote = execFileSync('git', ['remote', 'get-url', 'origin'], { encoding: 'utf8' }).trim();
const repo = /github\.com[:/]([^/]+\/[^/]+?)(?:\.git)?$/.exec(remote)?.[1];
if (!repo) throw new Error('origin is not a GitHub repository');
const owner = repo.split('/')[0];
// GitHub rejects a body over 65536 characters
const body = readFileSync(opts.bodyFile, 'utf8').slice(0, 60000);

async function api(path, init = {}) {
  const res = await fetch(`https://api.github.com${path}`, {
    method: init.method ?? 'GET',
    headers: {
      authorization: `Bearer ${token}`,
      accept: 'application/vnd.github+json',
      'x-github-api-version': '2022-11-28',
      'user-agent': `${repo.split('/')[1]}-follow-upstream`,
      ...(init.body ? { 'content-type': 'application/json' } : {}),
    },
    body: init.body ? JSON.stringify(init.body) : undefined,
  });
  if (!res.ok)
    throw new Error(
      `GitHub ${res.status} ${init.method ?? 'GET'} ${path.split('?')[0]}: ${(await res.text()).slice(0, 300)}`,
    );
  return res.json();
}

const prs = await api(`/repos/${repo}/pulls?state=all&head=${encodeURIComponent(`${owner}:${opts.head}`)}`);
if (prs.length) {
  console.log(`${opts.head} has its pull request: ${prs[0].html_url}`);
  process.exit(0);
}
try {
  const pr = await api(`/repos/${repo}/pulls`, {
    method: 'POST',
    body: { title: opts.title, head: opts.head, base: opts.base, body },
  });
  console.log(`opened ${pr.html_url}`);
} catch (e) {
  if (!opts.issueOnFail) throw e;
  console.log(`could not open the pull request (${e.message})`);
  const issues = await api(`/repos/${repo}/issues?state=all&per_page=100`);
  if (issues.some((i) => i.title === opts.title)) {
    console.log('an issue with the same title exists');
    process.exit(0);
  }
  const issue = await api(`/repos/${repo}/issues`, {
    method: 'POST',
    body: {
      title: opts.title,
      body: `The branch \`${opts.head}\` was pushed, but its pull request could not be opened.\nOpen it here: https://github.com/${repo}/compare/${opts.base}...${opts.head}?expand=1\n\n${body.slice(0, 55000)}`,
    },
  });
  console.log(`opened issue ${issue.html_url}`);
}
