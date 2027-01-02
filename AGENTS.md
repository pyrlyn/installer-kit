# Agent rules for installer-kit

Canonical Pyrlyn guidance: https://github.com/pyrlyn/.github/blob/main/AGENTS.md
and https://github.com/pyrlyn/.github/blob/main/docs/installers.md. Follow the
repository-specific ownership rules below when they are stricter.

- This is a build-time JVM renderer, not an installer runtime or package manager.
  Generated entry points must work without Java, Gradle, Maven, or an installed CLI.
- Keep one deterministic set of templates with typed, validated metadata. Do not add
  arbitrary shell code, user-controlled paths, executable hooks or hidden profile changes.
- Preserve verification, exact archive member and architecture checks, stable release
  policy, script ownership, atomic replacement/rollback, and no-op/refusal semantics.
  Never delete a shared directory, other installation, or user data.
- Report only actual successful PATH edits. A child cannot alter its parent; use explicit
  caller commands without evaluation of installer output or sourcing unrelated settings.
- Use pinned tools via mise. Run the renderer proof, hermetic shell fixtures, and CUE
  workflow parity before ordinary review; never count a skipped test as passed.
  No source change should be made solely to turn a test green. Publication graph
  checks must remain offline dry-runs, never real staging or signing.
- Work in an isolated checkout, never force-push or merge main directly.
  No Maven Central or other publication until license and namespace are approved
  and exact end-to-end checks have passed. Ordinary CI must not deploy, publish
  or use Central/signing secrets. The separate manual stage-only workflow requires
  an exact reviewed current-main SHA, successful native CI, explicit authorization
  and reviewed artifact manifest; never trigger it from a PR or release tag.
- Documentation and code are English. Obsidian notes use frontmatter and relative links,
  lowercase Markdown filenames except technical AGENTS.md. Before changing public
  behavior update the corresponding note and test. See [docs/home.md](docs/home.md).
