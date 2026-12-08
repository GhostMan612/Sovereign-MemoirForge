#!/bin/bash
for r in "$@"; do
  echo "=== $r ==="
  gh api "repos/$r" --jq '{name: .full_name, license: (.license.spdx_id // .license.name // "NONE"), pushed: .pushed_at, archived: .archived, stars: .stargazers_count, desc: .description}' 2>&1
  gh api "repos/$r/commits?per_page=1" --jq '.[0] | {date: .commit.committer.date, sha: .sha[0:7], msg: (.commit.message | split("\n")[0])}' 2>&1
  gh api "repos/$r/releases?per_page=1" --jq '.[0] | {tag: .tag_name, published: .published_at}' 2>&1
done
