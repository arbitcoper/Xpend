---
name: update-readme
description: >-
  Manually invokable skill (/update-readme) that analyzes the repository and
  recent Git changes to synchronize README.md with the current implementation
  and maintain .gitignore for the repository's technology stack.
---

# Update README & Maintain `.gitignore`

Synchronize `README.md` with the current state of the repository and maintain
`.gitignore` when explicitly invoked via `/update-readme`.

> **Manual invocation only:** Execute only when explicitly invoked by the user.
> Do not configure background execution, scheduling, or automatic triggers for
> this skill.

## Workflow

### 1. Analyze the Repository and Recent Git Changes

1. Inspect Git state, recent history, and working-tree files:
   - Run `git status --short --untracked-files=all` and `git log -n 10 --stat`
   - Run `git ls-files` to inspect all tracked files, and scan the workspace
     for untracked and newly created files and directories
   - Inspect recent diffs (`git diff` / `git diff --cached` / `git show` on
     relevant recent commits)
2. Survey the repository structure and technology stack:
   - Read package/dependency manifests (e.g., `package.json`, `pyproject.toml`,
     `requirements.txt`, `Cargo.toml`, `go.mod`, `Dockerfile`,
     `docker-compose.yml`, `.env.example`)
   - Inspect entry points, CLI commands, API routes, UI pages/components, and
     configuration modules to verify implemented behavior
3. Read `README.md` in full and inspect `.gitignore` (if it exists).

### 2. Identify README Drift and Update `README.md`

Compare the current implementation against `README.md` across:

- **Features:** Newly added capabilities, changed behaviors, or removed
  features.
- **Technology Stack:** Added, upgraded, or removed frameworks, libraries,
  databases, and runtimes.
- **Architecture:** Updated directory layout, module responsibilities, or data
  flow.
- **Setup Instructions:** Prerequisites, environment variables (use
  placeholder names or `.env.example` keys, never real values), installation
  commands, and build/test steps.
- **Usage Documentation:** CLI flags, scripts, API endpoints, or UI workflows.

If `README.md` already accurately reflects the current codebase, **skip all
edits** to `README.md`.

When updates are needed:

- Keep features, technology stack, architecture, setup instructions, and usage
  documentation accurate and synchronized with the codebase.
- Preserve existing badges, screenshots/images, valid links, section ordering,
  and existing formatting.
- Remove or update broken links or references to deleted files, commands, or
  features.
- Verify that every documented file path, script name, command, and environment
  variable name actually exists in the repository.

### 3. Inspect and Maintain `.gitignore`

Analyze tracked, untracked, and newly created files and directories alongside the
repository's technology stack, and inspect the existing `.gitignore` before making
changes:

1. **Create if missing:** Create `.gitignore` if it does not already exist.
2. **Add appropriate missing ignore patterns** tailored to the actual
   technology stack of the repository across these categories:
   - Build outputs and generated artifacts (e.g., `dist/`, `build/`, `out/`,
     `.next/`, `target/`, `*.egg-info/`).
   - Dependencies and package caches (e.g., `node_modules/`, `.venv/`,
     `__pycache__/`, `.pytest_cache/`, `.mypy_cache/`, `.ruff_cache/`).
   - IDE-specific and machine-specific files (e.g., `.vscode/*` excluding
     shared config if tracked, `.idea/`, `*.swp`, `*.swo`).
   - Temporary files, logs, and debugging artifacts (e.g., `*.log`, `tmp/`,
     `temp/`, `coverage/`, `.nyc_output/`).
   - Environment files containing secrets (e.g., `.env`, `.env.local`,
     `.env.*.local`, while keeping `.env.example` / templates unignored).
   - Credentials, private keys, and signing keystores (e.g., `*.pem`, `*.key`,
     `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, service-account JSONs).
   - OS-generated files (e.g., `.DS_Store`, `Thumbs.db`, `Desktop.ini`).
   - Local configuration files (e.g., `*.local.*`, local overrides).
   - Framework- and language-specific generated files relevant to the repo's
     actual stack.
3. **Preserve and keep clean:**
   - Preserve existing valid ignore patterns and comments.
   - Avoid duplicate, redundant, or overly broad patterns.
   - Never ignore essential source code, dependency lock files (e.g.,
     `package-lock.json`, `pnpm-lock.yaml`, `yarn.lock`, `uv.lock`,
     `poetry.lock`, `Cargo.lock`), configuration templates (e.g.,
     `.env.example`), or required project assets.
4. **Skip if up to date:** If no changes are required, leave `.gitignore`
   untouched.
5. **Report tracked sensitive or unnecessary files:** If sensitive files (such
   as `.env`, credentials, or private keys) or unnecessary generated/cache files
   are already tracked by Git, report them separately. **Do not**
   automatically untrack (`git rm --cached`) or delete them.

### 4. Verify and Summarize

1. Run `git status --short` and `git diff README.md .gitignore` to confirm:
   - Only `README.md` and `.gitignore` were modified (or created in the case of
     `.gitignore`).
   - No application source code or other files were modified.
   - No secrets, tokens, or unverified claims were introduced into `README.md`.
2. Provide a concise final summary covering:
   - `README.md` changes made (or confirmation that it was already up to date).
   - Newly added `.gitignore` patterns (or confirmation that `.gitignore` was
     already up to date).
   - Any potentially unnecessary tracked files.
   - Any security concerns (such as tracked secrets, env files, keys, or
     credentials).

## Guardrails

- **Modify only `README.md` and `.gitignore`:** Never create, edit, or delete
  any other file, and never modify application source code.
- **Never invent features:** Document only functionality verified in the
  codebase.
- **Never expose secrets:** Never read or copy real secrets, API keys,
  credentials, or private `.env` values into `README.md`.
- **Never stage, commit, push, or delete:** Never automatically run `git add`,
  `git commit`, `git push`, `git rm`, or delete files.
- **Manual invocation only:** Execute only when explicitly invoked by the user.
- **Skip unnecessary edits:** Leave `README.md` and/or `.gitignore` untouched
  when no updates are required.
