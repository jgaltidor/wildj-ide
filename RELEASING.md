# Releasing

How a version reaches users: for VS Code, the VS Code Marketplace ([below](#the-vs-code-extension)); for Eclipse, a PGP-signed p2 update site, served by GitHub Pages from the public repository [`jgaltidor/wildj-ide-updates`](https://github.com/jgaltidor/wildj-ide-updates) (branch `gh-pages`), at **https://jgaltidor.github.io/wildj-ide-updates/**. That URL is what users paste into **Help > Install New Software...** and what the Eclipse Marketplace listing points to. Each release has its own folder (`releases/1.0.0/`); the root holds a composite index (`compositeContent.xml`, `compositeArtifacts.xml`, `p2.index`) listing every release, so Eclipse offers the newest and keeps the older ones installable. A released folder is never replaced: a fix is a new version.

## Once

- **A signing key.** `gpg --quick-generate-key "John Altidor <email>" ed25519 sign 3y` (the email is public: it is in every signed release). `gpg --list-secret-keys --keyid-format long` shows its ID. Back up the key (`gpg --export-secret-keys --armor ID`) somewhere safe: a later release signed with another key makes Eclipse ask users to trust the new one.
- **The site repository**, public, with a `gh-pages` branch and GitHub Pages serving it (Settings > Pages > Deploy from a branch > `gh-pages`, `/ (root)`).

## Which parts a release publishes

The repository has one version for the Eclipse plugin and the VS Code extension (decided 2026-12-10), but a release publishes only the parts that changed for their users. If the Eclipse feature's bundles (`core`, `ui`, wildj) are the same as the last released version's, the update site and the Eclipse Marketplace listing stay at that version: skip steps 4 to 6 below, and say so in the CHANGELOG's entry. 1.2.0 was the first such release: VS Code only, with Eclipse at 1.1.2. If only Eclipse changed, skip the VS Code steps. Step 7's tag marks the release's code either way.

## Each release

1. **Versions.** wildj's `build.gradle` (`version`), and the plugin's with `mvn org.eclipse.tycho:tycho-versions-plugin:5.0.4:set-version -DnewVersion=X.Y.Z-SNAPSHOT`, then the `Require-Bundle` ranges between the bundles and the wildj version in the three `.target` files, and `vscode/package.json`'s `version` (X.Y.Z, without `-SNAPSHOT`: `npm run copy-server` refuses a mismatch). Move each repository's `[Unreleased]` CHANGELOG entries under `[X.Y.Z] - date`.
2. **wildj:** `./gradlew build libraryTest` (with `JDK7_RT` and `JDK8_HOME`), then `./gradlew publishToMavenLocal`.
3. **The plugin:** `mvn clean verify` and `mvn clean verify -Peclipse-2023-12`, each also with `-Plibraries`.
4. **The signed site:** `mvn clean verify -Psign -Dgpg.keyname=<key ID>`. gpg asks for the passphrase. `unzip -p releng/io.github.jgaltidor.wildj.ide.site/target/repository/artifacts.jar artifacts.xml | grep -c pgp.signatures` should count every bundle and the feature.
5. **Publish:** clone the site repository's `gh-pages`, run `scripts/publish-site.sh X.Y.Z <clone>` (it refuses an unsigned site or a version already there), review, commit and push `gh-pages`. Pages updates within a minute or two.
6. **Check the install** in a clean Eclipse 2023-12 and the latest: **Help > Install New Software... > Add...**, the URL above. Two trust windows should open: **Trust Authorities**, for the site `https://jgaltidor.github.io` (its `*.github.io` certificate), then **Trust Artifacts**, with the signing key's fingerprint and no unsigned row (`docs/eclipse-guide.md`, step 3, item 9, describes both: keep it current if the key changes). Then run the refactoring on `examples/sample-project` and take back its change (`git checkout examples/sample-project`). Eclipse's packages page offers the current release and, near a release date, its release candidates: either counts as the latest.
7. **Tag** both repositories `vX.Y.Z` on the commits that built the site.

## The VS Code extension

Published on the VS Code Marketplace (publisher `jgaltidor`, since 1.2.0, 2026-12-10: https://marketplace.visualstudio.com/items?itemName=jgaltidor.wildj); not yet on Open VSX. Each CI run of the **test** workflow uploads the `.vsix` as the artifact **vsix**; or build it locally: `mvn package`, then `npm ci` and `npm run package` in `vscode/` ([`docs/vscode-guide.md`](docs/vscode-guide.md), step 3). Before a release with the extension: `npm test` and `npm run test:e2e` in `vscode/`, then install the `.vsix` into a clean VS Code and run both commands on `examples/sample-project` ([`docs/vscode-guide.md`](docs/vscode-guide.md), step 3, then steps 4 to 6).

Publishing: either upload the `.vsix` on the publisher's page (https://marketplace.visualstudio.com/manage/publishers/jgaltidor, **...** next to the extension > **Update**; 1.2.0 was uploaded there, with **New extension > Visual Studio Code**), or `vsce publish --packagePath wildj-X.Y.Z.vsix` with an Azure DevOps token (all accessible organizations, scope **Marketplace > Manage**). The Marketplace verifies the package for a few minutes before the version goes live. Open VSX, when decided: `ovsx publish wildj-X.Y.Z.vsix` with an Open VSX token. Publish the `.vsix` that was tested, not a rebuild. A published version can't be replaced: a fix is a new version.
