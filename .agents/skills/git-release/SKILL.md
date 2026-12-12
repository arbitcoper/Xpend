---
name: git-release
description: >-
  Manually invokable unified release pipeline (/git-release) for the arbitcoper
  account on origin/main that authenticates, analyzes repository changes,
  synchronizes README.md and .gitignore with the current codebase, runs security
  checks, stages, commits with Conventional Commits, pushes, selects the next
  semantic version tag (vx.y.z), creates and pushes the release tag, and reports
  the consolidated outcome.
---

# Git Maintenance, Commit, Push and Release Pipeline

Act as an intelligent repository maintenance, Git, and version management agent for the current repository.

> **Manual invocation only:** Execute only when explicitly invoked by the user via `/git-release`.
> Do not configure background execution, scheduling, or automatic triggers for this skill.

## Fixed Configuration

- **GitHub account:** `arbitcoper`
- **Remote:** `origin`
- **Target branch:** `main`
- **Invocation command:** `/git-release`

## Unified Execution Sequence

Whenever explicitly invoked, perform the following steps sequentially:

1. Verify repository, authentication (`arbitcoper`), `origin` remote, `main` branch, commit author configuration, and network connectivity (Step 0 & Step 1).
2. Fetch remote branch information (`origin/main`) and existing version tags (Step 1).
3. Analyze repository structure, staged, unstaged, untracked, and previously committed but unreleased changes (Step 2).
4. Update `README.md` using the README maintenance instructions (Step 3).
5. Update `.gitignore` using the intelligent `.gitignore` maintenance instructions (Step 4).
6. Perform security checks for secrets, credentials, signing keys, sensitive files, and unnecessary artifacts (Step 5).
7. Execute `git add .` from the repository root when there are changes to commit (Step 6).
8. Inspect all staged changes and verify that they are safe to commit (Step 6).
9. Generate a concise and descriptive one or two-line commit message based on the complete set of staged changes (Step 7).
10. Commit the staged changes, or skip the empty commit if only previously committed changes require release (Step 8).
11. Execute `git push origin main` (Step 9).
12. Determine the next version using the intelligent modular versioning logic (Step 10).
13. Execute `git tag vx.y.z` against the exact successfully pushed commit (Step 11).
14. Execute `git push origin vx.y.z` (Step 12).
15. Verify the remote commit and tag on `origin` (Step 12).
16. Provide a consolidated execution summary (Step 13).

---

## Step 0: Automatic Authentication & Network Connectivity

Before performing any Git operations:

- Inspect the existing `origin` remote URL and Git credential helper configuration.
- Automatically select the GitHub account `arbitcoper` for all authenticated Git operations.
- Do not prompt the user to choose between logged-in accounts.
- If Git Credential Manager is being used with HTTPS, configure repository-specific authentication using:

  ```sh
  git config --local credential.https://github.com.username arbitcoper
  ```

- If necessary, use the username-qualified HTTPS remote URL while preserving the existing repository owner and repository name.
- If GitHub CLI is being used, securely use the stored authentication credentials associated with `arbitcoper` and ensure Git uses the correct credential helper.
- Prefer authentication scoped to this repository or skill execution rather than changing the globally active account.
- If SSH authentication is being used, verify that the configured SSH identity belongs to `arbitcoper`.
- Use non-interactive authentication for automated Git operations.
- Verify network connectivity to `origin` without bypassing TLS. Never disable SSL certificate verification (`http.sslVerify=false` is strictly forbidden); if an SSL/TLS error occurs, only use secure certificate/CA recovery or stop and report the issue.
- Never silently fall back to another GitHub account.
- Never log out or remove other authenticated accounts.
- Never expose, print, hardcode, or commit authentication tokens.
- If authentication for `arbitcoper` is unavailable or cannot be verified, stop and report the issue.

## Step 1: Repository, Branch & Remote Verification

### Repository & Author Verification

- Verify that the current directory is a valid Git repository.
- Verify that the `origin` remote is configured.
- Verify commit author configuration (`user.name` and `user.email`) separately from authentication. Do not invent an email address; if commit author configuration is missing, stop and report the issue.
- Stop and report any unresolved merge conflicts or detached HEAD state.

### Branch Management & Remote Sync

- Always execute the release on the `main` branch.
- Verify the current branch before staging any changes.
- If already on `main`, continue normally.
- If on another branch, switch to `main` only when the working tree is clean and switching is safe.
- If another branch contains uncommitted or unreleased changes, stop and report the situation.
- Never automatically merge, stash, discard, or overwrite changes.
- Fetch `origin/main` and remote tags (`git fetch origin main --tags`), and verify that the local `main` branch is not behind or diverged from `origin/main`.
- Never force push.

## Step 2: Repository Structure & Change Analysis

1. Inspect Git state, recent history, and working-tree files:
   - Run `git status --short --untracked-files=all` and `git log -n 10 --stat`.
   - Run `git ls-files` to inspect all tracked files, and scan the workspace for untracked and newly created files and directories.
   - Inspect recent diffs (`git diff`, `git diff --cached`, and `git show` on relevant recent commits).
   - Identify any previously committed but unreleased changes (commits ahead of `origin/main` or commits since the latest valid release tag) and check whether a previous release execution partially succeeded.
2. Survey the repository structure and technology stack:
   - Read package/dependency manifests (e.g., `package.json`, `pyproject.toml`, `requirements.txt`, `Cargo.toml`, `go.mod`, `Dockerfile`, `docker-compose.yml`, `.env.example`, Gradle/Android manifests).
   - Inspect entry points, CLI commands, API routes, UI pages/components, and configuration modules to verify implemented behavior.
3. Read `README.md` in full and inspect `.gitignore` (if it exists).
4. **Do not stop solely because the initial working tree is clean.** First complete `README.md` maintenance (Step 3), `.gitignore` maintenance (Step 4), and check for previously committed but unreleased changes.

## Step 3: README Maintenance

Compare the current implementation against `README.md` across:

- **Features:** Newly added capabilities, changed behaviors, or removed features.
- **Technology Stack:** Added, upgraded, or removed frameworks, libraries, databases, and runtimes.
- **Architecture:** Updated directory layout, module responsibilities, or data flow.
- **Setup Instructions:** Prerequisites, environment variables (use placeholder names or `.env.example` keys, never real values), installation commands, and build/test steps.
- **Usage Documentation:** CLI flags, scripts, API endpoints, or UI workflows.

Rules:

- If `README.md` already accurately reflects the current codebase, **skip all edits** to `README.md`.
- Update documentation only when necessary.
- Preserve existing badges, screenshots/images, valid links, section ordering, and useful formatting.
- Remove or update broken links or references to deleted files, commands, or features.
- Verify that every documented file path, script name, command, and environment variable name actually exists in the repository.
- Never invent functionality or expose secrets, API keys, credentials, or private `.env` values in `README.md`.
- Do not modify application source code.

## Step 4: Intelligent `.gitignore` Maintenance

Analyze tracked, untracked, and newly created files and directories alongside the repository's technology stack, and inspect the existing `.gitignore` before making changes:

1. **Create if missing:** Create `.gitignore` if it does not already exist.
2. **Add appropriate missing ignore patterns** tailored to the actual technology stack of the repository across these categories:
   - Build outputs and generated artifacts (e.g., `dist/`, `build/`, `out/`, `.next/`, `target/`, `*.egg-info/`).
   - Dependencies and package caches (e.g., `node_modules/`, `.venv/`, `__pycache__/`, `.pytest_cache/`, `.mypy_cache/`, `.ruff_cache/`).
   - IDE-specific and machine-specific files (e.g., `.vscode/*` excluding shared config if tracked, `.idea/`, `*.swp`, `*.swo`).
   - Temporary files, logs, and debugging artifacts (e.g., `*.log`, `tmp/`, `temp/`, `coverage/`, `.nyc_output/`).
   - Environment files containing secrets (e.g., `.env`, `.env.local`, `.env.*.local`, while keeping `.env.example` / templates unignored).
   - Credentials, private keys, and signing keystores (e.g., `*.pem`, `*.key`, `*.p12`, `*.pfx`, `*.jks`, `*.keystore`, service-account JSONs).
   - OS-generated files (e.g., `.DS_Store`, `Thumbs.db`, `Desktop.ini`).
   - Local configuration files (e.g., `*.local.*`, local overrides).
   - Framework- and language-specific generated files relevant to the repo's actual stack.
3. **Preserve and keep clean:**
   - Preserve existing valid ignore patterns and comments.
   - Avoid duplicate, redundant, or overly broad patterns.
   - Never ignore essential source code, dependency lock files (e.g., `package-lock.json`, `pnpm-lock.yaml`, `yarn.lock`, `uv.lock`, `poetry.lock`, `Cargo.lock`), configuration templates (e.g., `.env.example`), or required project assets.
4. **Skip if up to date:** If no changes are required, leave `.gitignore` untouched.
5. **Report tracked sensitive or unnecessary files:** If sensitive files (such as `.env`, credentials, or private keys) or unnecessary generated/cache files are already tracked by Git, record them for reporting. **Do not** automatically untrack (`git rm --cached`) or delete them.

## Step 5: Security Checks & Release Readiness

- Check all tracked, staged, unstaged, and untracked files for accidentally included secrets, credentials, API tokens, private keys, signing keystores, and unnecessary build artifacts.
- If sensitive files that are already tracked by Git or untracked sensitive files present a security risk, **stop the release and report the issue**.
- Evaluate whether there are any changes to commit (including any `README.md` or `.gitignore` updates) or previously committed but unreleased changes on `main`.
- If there are **no** uncommitted changes and **no** unreleased commits (and no partial release to resume), report this and stop without creating an unnecessary release.

## Step 6: Stage & Inspect Changes

If there are working-tree changes to commit (including `README.md` or `.gitignore` updates):

Execute from the repository root:

```sh
git add .
```

Inspect all staged changes (`git status --short` and `git diff --cached --stat`) before proceeding. Verify that all staged changes are safe to commit and no sensitive or unintended files are included.

If there are no changes to commit, **skip Steps 6–8** (do not create an empty commit) and proceed safely to Step 9 if unreleased commits require pushing/tagging.

## Step 7: Generate Commit Message

Generate a concise, meaningful commit message based **only** on the currently staged changes (version increment selection in Step 10 uses the entire unreleased change history since the latest valid release tag).

Rules:

- Keep the message to one or two lines.
- Summarize the most important changes.
- Use professional, clear, and descriptive language.
- Prefer Conventional Commits prefixes wherever appropriate:
  - `feat`: New features
  - `fix`: Bug fixes
  - `refactor`: Code restructuring
  - `docs`: Documentation changes
  - `perf`: Performance improvements
  - `chore`: Maintenance tasks
  - `build`: Build configuration changes
  - `ci`: CI/CD changes
  - `test`: Testing changes
  - `security`: Security improvements
- Avoid vague messages such as "updated code" or "minor changes".
- Do not include AI-generated attribution.

## Step 8: Commit

Execute `git commit -m` with the generated commit message.

Use an additional `-m` argument if a second line of explanation is required.

Verify that the commit succeeds before proceeding.

## Step 9: Push Commit

If local `main` has commits ahead of `origin/main` (including a newly created commit or previously committed unreleased commits):

Execute:

```sh
git push origin main
```

Push to `origin/main` using the authenticated `arbitcoper` account.

If the push fails, stop execution and report the reason.

Never force push, automatically rebase, reset, or overwrite remote changes.

If `origin/main` is already up to date with local `main` and a previous execution only left tagging/pushing incomplete, verify the commit state and proceed safely without duplicating commits.

## Step 10: Intelligent Version Selection

Fetch and inspect all existing local and remote version tags.

Only consider tags strictly matching the format `vx.y.z`, where:

- `x` is an integer greater than or equal to 1.
- `y` is an integer between 0 and 9.
- `z` is an integer between 0 and 9.

Identify the highest existing valid version numerically, not lexicographically.

If no valid version tag exists, use `v1.0.0`.

Otherwise:

1. Verify that `<previous-release-tag>` is an ancestor of `HEAD` (`git merge-base --is-ancestor <previous-release-tag> HEAD`) before using it as the comparison baseline. If it is not an ancestor of `HEAD`, stop and report that the release history is ambiguous or belongs to an unrelated branch.
2. After committing the current changes, inspect **all cumulative changes since `<previous-release-tag>`**—including previously committed, pushed, unpushed, and newly committed changes—rather than only the latest commit or current working tree:

   ```sh
   git log <previous-release-tag>..HEAD --oneline
   git diff <previous-release-tag> HEAD --stat
   git diff <previous-release-tag> HEAD
   ```

3. Analyze the entire unreleased change history and classify its functional impact. **Determine release significance based on actual cumulative functional changes rather than the volume of `README.md` or `.gitignore` edits.**

### Patch Update

For bug fixes, routine improvements, documentation, minor refactoring, and maintenance:

- Increment `z` by 1.
- If `z` becomes 10, reset `z` to 0 and increment `y` by 1.
- If `y` becomes 10, reset `y` to 0 and increment `x` by 1.

Examples:

- `v1.2.3` → `v1.2.4`
- `v1.2.9` → `v1.3.0`
- `v1.9.9` → `v2.0.0`

### Minor Update

For meaningful new features, substantial improvements, new modules, or significant non-breaking functionality:

- Increment `y` by 1.
- Reset `z` to 0.
- If `y` becomes 10, reset `y` to 0 and increment `x` by 1.

Examples:

- `v1.2.3` → `v1.3.0`
- `v1.9.5` → `v2.0.0`

### Major Update

For architectural overhauls, breaking changes, substantial redesigns, or major product milestones:

- Increment `x` by 1.
- Reset `y` and `z` to 0.

Examples:

- `v1.4.7` → `v2.0.0`
- `v2.8.3` → `v3.0.0`

### Versioning Rules

- Use patch increments by default.
- Intelligently skip intermediate versions for substantial updates using minor or major increments.
- Base the decision on functional impact rather than just the number of changed files or lines (or volume of `README.md`/`.gitignore` edits).
- Avoid unnecessarily large version jumps.
- Never decrease, reuse, or overwrite an existing version.
- Verify that the selected tag does not already exist locally or remotely (unless resuming a partial execution where the exact target commit already has the matching local tag unpushed).
- If the previous release history is ambiguous or tags belong to unrelated release branches, stop and report the issue.
- Provide a short explanation for the selected version increment.

## Step 11: Create Version Tag

After `origin/main` contains the target commit, execute:

```sh
git tag vx.y.z
```

Replace `vx.y.z` with the calculated version.

Ensure that the tag points to the exact successfully pushed commit.

## Step 12: Push & Verify Version Tag

Execute:

```sh
git push origin vx.y.z
```

Push only the newly created tag, not all local tags.

Verify that both the pushed commit on `origin/main` and the `vx.y.z` tag exist on `origin` after pushing.

This may trigger an existing GitHub Actions release workflow.

## Step 13: Consolidated Final Summary

Provide a concise execution summary containing:

- Authenticated GitHub account
- Repository and branch
- `README.md` sections updated (or confirmation it was already up to date)
- `.gitignore` patterns added (or confirmation it was already up to date)
- Security check results (including any tracked sensitive or unnecessary files)
- Number of changed files
- Commit message and hash (or note if commit was skipped for existing unreleased commits)
- Previous and new version
- Version increment type and reason
- Commit push status
- Tag push status
- GitHub Actions status, if available
- Any warnings or incomplete operations

## Strict Execution Rules

- Execute only when explicitly invoked by the user via `/git-release`.
- The invocation authorizes repository maintenance (`README.md` and `.gitignore`) and the normal staging, committing, pushing, and tagging operations described above, subject to IDE permission settings.
- Do not request account selection or unnecessary intermediate confirmations.
- Stop on failures except for explicitly defined secure recovery procedures.
- Never proceed to dependent steps after a failure.
- Never disable SSL certificate verification.
- Never force push or overwrite existing tags.
- Never delete branches, tags, or repository files, and never automatically untrack tracked files.
- Never modify application source code.
- Never bypass Git hooks or security checks.
- Never expose, print, hardcode, or commit credentials or authentication tokens.
- Do not change global Git configuration.
- Verify commit author configuration separately from authentication. Do not invent an email address.
- Preserve all existing versioning constraints.
- Preserve the existing repository configuration (aside from repository-scoped authentication if needed for `arbitcoper`).
- Do not claim a GitHub release or APK deployment succeeded merely because a tag was successfully pushed.
- If execution partially succeeds, clearly report which steps succeeded and which remain pending.
