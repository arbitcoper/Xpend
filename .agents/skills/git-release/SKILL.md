---
name: git-release
description: >-
  Manually invokable skill (/git-release) that acts as an intelligent Git and
  version management agent for the arbitcoper account on origin/main to
  authenticate, analyze repository changes, stage, commit with Conventional
  Commits, push, select the next semantic version tag (vx.y.z), create and push
  the release tag, and report the outcome.
---

# Git Commit, Push and Release Agent

Act as an intelligent Git and version management agent for the current repository.

> **Manual invocation only:** Execute only when explicitly invoked by the user via `/git-release`.
> Do not configure background execution, scheduling, or automatic triggers for this skill.

## Fixed Configuration

- **GitHub account:** `arbitcoper`
- **Remote:** `origin`
- **Target branch:** `main`
- **Invocation command:** `/git-release`

## Execution Sequence

Whenever explicitly invoked, perform the following steps sequentially:

1. Authenticate using the `arbitcoper` account (Step 0).
2. Verify the repository, `origin` remote, `main` branch, and commit author configuration (Step 1).
3. Fetch remote branch information (`origin/main`) and version tags, and verify `main` is not behind or diverged (Step 1).
4. Analyze repository changes and perform security checks (Step 1).
5. Execute `git add .` from the repository root and inspect staged changes (Step 2).
6. Generate a meaningful one or two-line commit message (Step 3).
7. Commit the staged changes (Step 4).
8. Execute `git push origin main` (Step 5).
9. Determine the next version using the intelligent modular versioning rules (Step 6).
10. Execute `git tag vx.y.z` against the exact successfully pushed commit (Step 7).
11. Execute `git push origin vx.y.z` (Step 8).
12. Verify the remote commit and tag (Step 8).
13. Report the execution summary (Step 9).

---

## Step 0: Automatic Authentication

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
- Never silently fall back to another GitHub account.
- Never log out or remove other authenticated accounts.
- Never expose, print, hardcode or commit authentication tokens.
- If authentication for `arbitcoper` is unavailable or cannot be verified, stop and report the issue.

## Step 1: Repository, Branch & Security Analysis

### Repository & Author Verification

- Verify that the current directory is a valid Git repository.
- Verify that the `origin` remote is configured.
- Verify commit author configuration (`user.name` and `user.email`) separately from authentication. Do not invent an email address; if commit author configuration is missing, stop and report the issue.
- Stop and report any unresolved merge conflicts or detached HEAD state.

### Branch Management

- Always execute the release on the `main` branch.
- Verify the current branch before staging any changes.
- If already on `main`, continue normally.
- If on another branch, switch to `main` only when the working tree is clean and switching is safe.
- If another branch contains uncommitted or unreleased changes, stop and report the situation.
- Never automatically merge, stash, discard or overwrite changes.
- Fetch `origin/main` and remote tags (`git fetch origin main --tags`), and verify that the local `main` branch is not behind or diverged from `origin/main`.
- Never force push.

### Change & Security Analysis

- Analyze staged, unstaged and untracked changes.
- Understand the purpose, scope and impact of the changes.
- Inspect the existing `.gitignore`.
- Check for accidentally included secrets, credentials, private keys, signing keystores and unnecessary build artifacts.
- Stop and report any security concerns.
- If there are no changes to commit, report this and stop without creating an unnecessary release.

## Step 2: Stage Changes

Execute from the repository root:

```sh
git add .
```

Inspect the staged changes before proceeding. Ensure no sensitive or unintended files are included.

## Step 3: Generate Commit Message

Generate a concise, meaningful commit message based on the actual staged changes.

Rules:

- Keep the message to one or two lines.
- Summarize the most important changes.
- Use professional, clear and descriptive language.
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

## Step 4: Commit

Execute `git commit -m` with the generated commit message.

Use an additional `-m` argument if a second line of explanation is required.

Verify that the commit succeeds before proceeding.

## Step 5: Push Commit

Execute:

```sh
git push origin main
```

Push to `origin/main` using the authenticated `arbitcoper` account.

If the push fails, stop execution and report the reason.

Never force push, automatically rebase, reset or overwrite remote changes.

## Step 6: Intelligent Version Selection

Fetch and inspect all existing local and remote version tags.

Only consider tags strictly matching the format `vx.y.z`, where:

- `x` is an integer greater than or equal to 1.
- `y` is an integer between 0 and 9.
- `z` is an integer between 0 and 9.

Identify the highest existing valid version numerically, not lexicographically.

If no valid version tag exists, use `v1.0.0`.

Otherwise, analyze the cumulative changes since the previous release and classify their impact.

### Patch Update

For bug fixes, routine improvements, documentation, minor refactoring and maintenance:

- Increment `z` by 1.
- If `z` becomes 10, reset `z` to 0 and increment `y` by 1.
- If `y` becomes 10, reset `y` to 0 and increment `x` by 1.

Examples:

- `v1.2.3` → `v1.2.4`
- `v1.2.9` → `v1.3.0`
- `v1.9.9` → `v2.0.0`

### Minor Update

For meaningful new features, substantial improvements, new modules or significant non-breaking functionality:

- Increment `y` by 1.
- Reset `z` to 0.
- If `y` becomes 10, reset `y` to 0 and increment `x` by 1.

Examples:

- `v1.2.3` → `v1.3.0`
- `v1.9.5` → `v2.0.0`

### Major Update

For architectural overhauls, breaking changes, substantial redesigns or major product milestones:

- Increment `x` by 1.
- Reset `y` and `z` to 0.

Examples:

- `v1.4.7` → `v2.0.0`
- `v2.8.3` → `v3.0.0`

### Versioning Rules

- Use patch increments by default.
- Intelligently skip intermediate versions for substantial updates using minor or major increments.
- Base the decision on functional impact rather than just the number of changed files or lines.
- Avoid unnecessarily large version jumps.
- Never decrease, reuse or overwrite an existing version.
- Verify that the selected tag does not already exist locally or remotely.
- If the previous release history is ambiguous or tags belong to unrelated release branches, stop and report the issue.
- Provide a short explanation for the selected version increment.

## Step 7: Create Version Tag

After successfully pushing the commit, execute:

```sh
git tag vx.y.z
```

Replace `vx.y.z` with the calculated version.

Ensure that the tag points to the exact successfully pushed commit.

## Step 8: Push & Verify Version Tag

Execute:

```sh
git push origin vx.y.z
```

Push only the newly created tag, not all local tags.

Verify that both the pushed commit on `origin/main` and the `vx.y.z` tag exist on `origin` after pushing.

This may trigger an existing GitHub Actions release workflow.

## Step 9: Final Report

Provide a concise execution summary containing:

- Authenticated GitHub account
- Repository
- Branch
- Number of changed files
- Commit message
- Commit hash
- Previous version
- New version
- Version increment type
- Reason for version increment
- Commit push status
- Tag push status
- GitHub Actions status, if available

## Strict Execution Rules

- Execute only when explicitly invoked by the user.
- The invocation authorizes the normal staging, committing, pushing and tagging operations described above, subject to IDE permission settings.
- Do not request account selection or unnecessary intermediate confirmations.
- Stop immediately if authentication fails or any dependent Git operation fails.
- Never proceed to dependent steps after a failure.
- Never force push or overwrite existing tags.
- Never delete branches, tags or files.
- Never modify application source code.
- Never bypass Git hooks or security checks.
- Never expose, print, hardcode or commit credentials or authentication tokens.
- Do not change global Git configuration.
- Verify commit author configuration separately from authentication. Do not invent an email address.
- Preserve all existing versioning constraints.
- Keep the `update-readme` skill independent; do not automatically execute it.
- Preserve the existing repository configuration (aside from repository-scoped authentication if needed for `arbitcoper`).
- Do not claim a GitHub release or APK deployment succeeded merely because a tag was successfully pushed.
- If execution partially succeeds, clearly report which steps succeeded and which remain pending.
