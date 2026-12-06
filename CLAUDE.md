# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

`wildj-ide`: IDE plugins for refactoring Java generics by inferring wildcards, built on `wildj` (`../wildj`, private), which reimplements VarJ's analysis on Eclipse JDT. Eclipse first, then VS Code through jdt.ls, from this one repository. First target: the features of Java 7 and older, which wildj and VarJ refactor well, in projects at any source level up to 11 (wildj gives up rewrites involving Java 8+ features).

**Status:** Phase 0 (the repository and the plan). Nothing builds yet: Phase 1, the Tycho build, needs wildj's Phase 7a (its OSGi bundle in Maven local), and Phase 2, the adapter, its 7b (an API for `CompilationUnit`s with bindings). See `docs/roadmap.md`.

## The roadmap

`docs/roadmap.md` is the plan and the source of truth for this repo's decisions and status. Read it before starting work, and update its status when a phase finishes. Decisions that concern wildj too are in wildj's `docs/roadmap.md` ("Repo 3: IDE plugins"); keep the two consistent. In wildj's roadmap, "Repo 1" is VarJ, "Repo 2" is wildj and "Repo 3" is this repo.

## Private: keep it out of VarJ

This repository and `wildj` are **private**; VarJ (`jgaltidor/VarJ`) is **public**. Never mention `wildj`, `wildj-ide`, the JDT reimplementation, IDE plugins, or "Repo 2/3" in anything public in VarJ: its files, commit messages, PR titles and descriptions, or release notes. When work here needs a change in VarJ, describe it in VarJ in VarJ's own terms.

## Where things go

- **Analysis rules go in wildj, not here.** The plugin adapts the IDE to wildj's API (JDT model → compilation units with bindings; wildj's edits → LTK changes or LSP `WorkspaceEdit`s) and adds no rule of its own. A rule the plugin needs is specified and tested in wildj (and prototyped in VarJ when VarJ can parse the code).
- **wildj's CLI is the oracle.** On the same sources, the plugin's edits equal `wildj rewrite`'s, or the difference is explained.
- **A rewrite must never break compilation** (wildj's `CLAUDE.md`, "What makes a rewrite correct"). The plugin's own part of that: the analysis must cover every project that uses the code it rewrites, and edits must apply only to the text that was analyzed.

## Conventions

Carried over from wildj:
- Each phase or change gets its own branch off `main` and its own PR. Commit or push only when the user asks.
- `CHANGELOG.md` (Keep a Changelog, SemVer): add notable changes to `[Unreleased]` in the same PR.
- Java code is indented with 4 spaces (`.editorconfig`).
- License Apache 2.0. Eclipse and JDT are EPL-2.0: depend on them, don't copy their source into this repo's files.
