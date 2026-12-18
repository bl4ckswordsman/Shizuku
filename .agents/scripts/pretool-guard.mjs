#!/usr/bin/env node
import fs from "node:fs";

function deny(reason) {
  process.stdout.write(JSON.stringify({ decision: "deny", reason }) + "\n");
  process.exit(0);
}

function allow() {
  process.stdout.write(JSON.stringify({ decision: "allow" }) + "\n");
  process.exit(0);
}

try {
  const raw = fs.readFileSync(0, "utf8");
  const payload = JSON.parse(raw);
  const name = payload?.toolCall?.name ?? "";
  const args = payload?.toolCall?.args ?? {};

  // 1. Block reading/writing signing secrets, keystores, or release-please manifest
  if (["read_file", "write_file", "edit_file"].includes(name)) {
    const p = String(args.Path ?? args.path ?? "");
    if (/(signing\.properties|\.(jks|keystore|p12|pem|key)$)/i.test(p)) {
      deny(`Blocked access to sensitive signing file: ${p}`);
    }
    if (["write_file", "edit_file"].includes(name) && /(^|\/)\.release-please-manifest\.json$/.test(p)) {
      deny("Do not edit .release-please-manifest.json manually; let release-please manage versions.");
    }
  }

  // 2. Block unsafe git/gh commands and enforce Conventional Commits
  if (name === "run_command") {
    const cmd = String(args.CommandLine ?? args.command ?? "");

    if (/git\s+push\b.*(\s--force\b|\s-f\b|\s--force-with-lease\b)/.test(cmd)) {
      deny("Force-pushing is blocked by repository safety gate.");
    }
    if (/git\s+push\b.*\b(origin\s+)?(HEAD:)?master\b/.test(cmd)) {
      deny("Direct pushes to master are blocked; push to a feature branch and open a PR.");
    }
    if (/gh\s+release\s+(create|delete|edit)\b/.test(cmd)) {
      deny("Direct gh release mutations are blocked; use release-please or gh workflow run release.yml.");
    }
    if (/(signing\.properties|\.(jks|keystore|p12)\b)/i.test(cmd)) {
      deny("Shell command references signing keystore or properties material.");
    }
    const commitMatch = cmd.match(/git\s+commit\b.*?-m\s+["']([^"']+)["']/);
    if (commitMatch) {
      const msg = commitMatch[1];
      if (!/^(feat|fix|perf|revert|deps|docs|chore|ci|refactor|test|build)(\([a-z0-9_-]+\))?!?: .+/.test(msg)) {
        deny(`Commit message must follow Conventional Commits for release-please: "${msg}"`);
      }
    }
  }

  allow();
} catch (err) {
  // Fail-closed: exit 0 with explicit deny JSON so Antigravity never fails open
  deny(`Safety gate encountered an internal parse error and failed closed: ${err?.message ?? err}`);
}
