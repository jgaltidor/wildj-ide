# Eclipse Marketplace listing

The text for the listing at https://marketplace.eclipse.org/ ("Add Content" after signing in with an Eclipse account). Submit it once https://jgaltidor.github.io/wildj-ide-updates/ serves the signed 1.0.0 site (`RELEASING.md`). The Marketplace team reviews new listings before they appear.

**Status:** submitted 2026-12-08 as https://marketplace.eclipse.org/content/wildj (name `wildj`: the form asks for product names only, no taglines); live since 2026-12-09 (its page and the Marketplace's search API show it without signing in, with the three screenshots). The support URL below was left out until the repositories were public, and added 2026-12-08 (the form has a Support URL field but no source code field, so it's the repository's page; saving the edit resubmits the listing for moderation). The Solution URL is the update site's page.

**Install checks from the Marketplace** (in a fresh Eclipse IDE for Java Developers, which includes the Marketplace Client, and a new workspace, with no wildj installed from the update site; **Help > Eclipse Marketplace...**, `wildj` in **Find** on the **Search** tab, **Install** on its result, the two trust windows (**Trust Authorities** for github.io, then **Trust Artifacts** with the key), restart, then **Refactor > Generalize Types in Project with Wildcards...** on a Java project):

- Eclipse 2026-12 R (4.42), the newest supported: installs and works (2026-12-09, 1.1.2).
- Eclipse 2023-12 R (4.30), the oldest supported: installs and works (2026-12-09, 1.1.2). Two messages on the way, neither wildj's problem:
  - Opening the Marketplace window failed with "MarketplaceDiscoveryStrategy failed with an error ... An invalid XML character (Unicode: 0xdea8) was found in the CDATA section", from `https://marketplace.eclipse.org/featured/api/p`. The **Featured** feed had another listing (OSGi.fx) whose description has emoji (0xdea8 is the second half of 🚨, U+1F6A8), which 2023-12's Marketplace Client can't parse; 2026-12's can. wildj's listing has none, and **Search** still finds it. It lasts while such a listing is featured; only the Eclipse Foundation or that listing can fix it.
  - The license page said "There are no licenses to review": that Eclipse already had wildj's license (Apache 2.0, in the feature and the site's metadata) accepted, from the update-site install of 2026-12-08. p2 doesn't ask again for a license it has recorded as accepted.

**Name:** wildj: Generalize Types with Wildcards

**Short description (teaser):** A refactoring that generalizes your Java generics with wildcards (`? extends`, `? super` and `?`) where that makes methods more reusable, without breaking compilation.

**Description:**

> Generic code is easier to reuse when its parameter types use wildcards: a method that only reads from a `List<Number>` can take a `List<? extends Number>`, and so accept a `List<Integer>` too. A method that only calls `size()` on a `List<String>` can take any `List<?>`. Writing those wildcards by hand is tedious and easy to get wrong.
>
> **Refactor > Generalize Types in Project with Wildcards...** (or **Generalize Types in Selection with Wildcards...**, for part of a project or one declaration) infers them for you. It analyzes how each generic type's parameters are used (its *variance*), finds the declarations whose types can be generalized, and checks that every change keeps the program compiling and calling the same methods. It works on a project, package, file, type or member, previews every edit with an explanation, and is undoable like any Eclipse refactoring. With **Analyze method bodies** checked, it also infers from how each method uses its parameters, not only from the generic types' declarations. Run Eclipse's **Infer Generic Type Arguments** first on code that still uses raw types.
>
> It is based on the OOPSLA 2014 paper *Refactoring Java Generics by Inferring Wildcards, In Practice* (John Altidor and Yannis Smaragdakis, https://doi.org/10.1145/2660193.2660203) and its tool VarJ (https://github.com/jgaltidor/VarJ), with the eighteen kinds of unsafe rewrite found since then fixed or guarded against. It refactors the generics of Java 5 to 7 fully, and reads code using newer Java features conservatively: it leaves declarations those features touch unchanged rather than risk a change that doesn't compile.

**Categories:** Tools; Programming Languages; Code Management

**Tags:** java, generics, wildcards, refactoring, jdt

**Update site URL:** https://jgaltidor.github.io/wildj-ide-updates/

**Feature to install:** `io.github.jgaltidor.wildj.ide.feature` (wildj: Generalize Types with Wildcards)

**Supported Eclipse versions:** 2023-12 (4.30) and later. **Java:** 17 or later (Eclipse's own requirement). **Platforms:** all.

**License:** Apache 2.0 (free, open source)

**Support URL:** https://github.com/jgaltidor/wildj-ide (the code and its issues)

**Screenshots** (to take in a clean Eclipse with `examples/sample-project`): the Refactor menu with the item; the options page; the preview with an edit and its explanation. Submitted: from Eclipse 2026-12 RC1, the Package Explorer's context menu, the options page, and the preview. Updated 2026-12-08 for 1.1.2, in one edit (back in moderation): the menu (the Package Explorer's Refactor submenu with **Generalize Types in Project with Wildcards...** and **Generalize Types in Selection with Wildcards...**) and the options page ("Generalizes the declarations in the project 'wildj-sample'.", "(? extends, ? super, ?)"), retaken in Eclipse 2026-12 RC1; the preview kept; the description's item names; the listing's version number 1.1.2.

**Logo:** [`docs/logo/wildj-logo.svg`](logo/wildj-logo.svg), `<?>` in monospace, white and amber on dark blue. The Marketplace shows logos at 110x80; the listing has `wildj-logo-440x320.png`, which it scales down. Original: no Java or Eclipse marks or colors copied. To change it, edit the SVG and render both PNGs (headless Chrome: `--screenshot` of a page showing the SVG at each size). The VS Code extension's icon is a square version, [`docs/logo/wildj-logo-square.svg`](logo/wildj-logo-square.svg) (VS Code shows square icons, at least 128x128), rendered the same way at 256x256 to `vscode/images/icon.png` (`package.json`'s `icon`); keep the two SVGs alike.
