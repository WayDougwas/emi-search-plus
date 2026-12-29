<p align="center"><img src="common/src/main/resources/emisearchplus_logo.png" width="96" alt="EMI Search Plus"></p>

<h1 align="center">EMI Search Plus (EMIS+)</h1>

<p align="center">A client-side add-on for <a href="https://github.com/emilyploszaj/emi">EMI</a> that turns its search bar into a real query language and adds a search bar to the recipe screen.<br>Minecraft 26.1.2 · 26.2 · 26.3 · Fabric &amp; NeoForge · requires <a href="https://www.curseforge.com/minecraft/mc-mods/semi-seasonal-emi">SEMI (Seasonal EMI)</a> 1.1.24+</p>

---

## Features

- **Extended+ syntax** (from GT New Horizons' NEI): `{ }` groups, `|` OR, `-` NOT, `r/regex/`, `"quotes"`, and an optional explicit `&` AND mode.
- **Recipe search bar**: `<inputs`, `>outputs`, `^catalysts`, `!category`, `?inv`. Matching slots are highlighted.
- **More prefixes**: `&id`, `%tab`, `~type`, `=whole word`, `$tooltip>number`, and `*` wildcards.
- **Smarter matching**: ignores accents, also searches English names, understands initials, and tolerates typos.
- **Quality of life**: autocomplete for mods, tags, ids, tabs and item names, scrollable and pinned history, result counter, a "search by" menu for the hovered item, a calculator, and an in-game help screen (F1).
- **Configurable** from EMI's own config screen.

## Quick reference

```
iron ingot              both words (space = AND)
{iron|gold} -@minecraft iron or gold, not from Minecraft
=tar                    the whole word "tar" (not Mortar)
@=create                exactly this mod, without its add-ons
tar*  /  *tar           a word starting / ending with "tar"
$"attack damage">=10    a number in the tooltip
<#c:ingots >@create     recipe bar: an input tagged c:ingots, an output from Create
!smelting | !crafting    recipe bar: either category
-iron                   recipe bar: iron nowhere in the recipe
```

Press **F1** in game for the full list, with clickable examples.

## Requirements

| Minecraft | Fabric | NeoForge |
|---|---|---|
| 26.1.2 | Fabric Loader 0.19.5+, Fabric API | NeoForge 26.1.2+ |
| 26.2 | Fabric Loader 0.19.5+, Fabric API | NeoForge 26.2+ |
| 26.3 | Fabric Loader 0.19.5+, Fabric API | NeoForge 26.3+ |

All need [SEMI (Seasonal EMI)](https://www.curseforge.com/minecraft/mc-mods/semi-seasonal-emi) 1.1.24+, the continuation of EMI for Minecraft 26.x ([source](https://github.com/Pandaismyname1/SEMI)). It keeps EMI's `emi` mod id, so this add-on hooks into it exactly as it did into EMI. On Fabric, [Mod Menu](https://modrinth.com/mod/modmenu) is optional and adds a "Config" button.

The Minecraft 1.21.1 version (Fabric and NeoForge) is on the [`main`](https://github.com/WayDougwas/emi-search-plus/tree/main) branch.

## Building

A multi-loader [Architectury](https://docs.architectury.dev/) project (Loom, no remapping: Minecraft 26.x ships Mojang names). Requires JDK 25; Gradle downloads one if it is missing.

```
common/     shared code, mixins, assets (about everything)
fabric/     Fabric entrypoint (key mappings, screen events, Mod Menu)
neoforge/   NeoForge entrypoint (key mappings, screen events, mod list config button)
versions/   one .properties file per Minecraft version: loader, Fabric API, SEMI and metadata versions
common/src/mc26_1, mc26_2   the few vanilla calls that differ between 26.1 and 26.2+
```

```sh
./gradlew build -Pmc=26.3      # or 26.2, 26.1.2 (default: mc= in gradle.properties)
./gradlew :fabric:runClient -Pmc=26.3
./gradlew :neoforge:runClient -Pmc=26.3
```

## Testing

```sh
./gradlew build -Pmc=26.3                         # build + unit tests for one version
./gradlew :fabric:runClient -Pmc=26.3 -Pselftest  # in-game self-test on one loader; the game closes by itself
./gradlew :neoforge:runClient -Pmc=26.3 -Pselftest
```

- **Unit tests** (`common/src/test`): the Extended+ parser, the calculator and text normalization, compiled and run against each version.
- **In-game self-test** (`SelfTest.java`): `-Pselftest` starts a dev client that runs the checks on the title screen:
  - that every mixin applied, with `mixin.debug.countInjections` on, so a missed injection fails instead of being silently skipped
  - that Extended+ replaces EMI's query
  - the highlight type (Tuple on 26.1 / Pair on 26.2+)
  - the default keys F1 and Y (key codes changed from GLFW to SDL in 26.3)
  - key mappings, translations, the EMI config group and the help screen

  It writes `<loader>/run/<version>/selftest-report.txt` (a `RESULT PASS` or `RESULT FAIL` line at the end) and closes the game, about a minute per run. The first run of a version also downloads the game assets.

The self-test does not join a world, so recipe-screen search, item highlighting and the hover menu still need a quick look in game.

The jars to ship are `fabric/build/libs/emi-search-plus-<version>+<mc>-fabric.jar` and `neoforge/build/libs/emi-search-plus-<version>+<mc>-neoforge.jar` (not the `-dev` ones).

SEMI is pulled from CurseForge through [CurseMaven](https://www.cursemaven.com/); its file ids per Minecraft version are in `versions/*.properties`.

GitHub Actions builds every version on every push. Releases are started by hand, see below.

## Publishing a release

Releases are started by hand only: **Actions > Release > Run workflow**, on the branch (`.github/workflows/release.yml`; the **Build** workflow only builds every push and pull request and keeps the jars as run artifacts). It creates the tag `v<mod_version>+<branch>` (for example `v2.1.0+26.x`: this branch ships several Minecraft versions in one release) on the commit it built, and stops if that tag already exists. Pushing a tag yourself starts nothing.

The release builds every version, creates a GitHub release with the six jars, and uploads them to CurseForge with `./gradlew publishMods`, one file per Minecraft version and loader. Each file is tagged with its Minecraft version, loader, Java 25 and Client, and is linked to SEMI (required). The Fabric files are also linked to Fabric API (required) and Mod Menu (optional).

One-time setup, in the GitHub repository under **Settings > Secrets and variables > Actions**:

| Kind | Name | Value |
|---|---|---|
| Secret | `CURSEFORGE_TOKEN` | an API token from <https://legacy.curseforge.com/account/api-tokens> |
| Variable | `CURSEFORGE_PROJECT_ID` | the project id from the "About Project" box on the CurseForge page |

Without `CURSEFORGE_PROJECT_ID`, the GitHub release is still made and the CurseForge upload is skipped. If the variable is set but the token is missing, the upload fails instead of being skipped.

**If a CurseForge upload fails**, fix the cause and use **Re-run failed jobs** on that run. Each file has its own job, so only the missing ones are sent, from the jars already built. If it failed with a timeout, first check on CurseForge that the file did not arrive. Do not start a new run: the version is already released on GitHub, so it stops.

Before releasing, set `mod_version` in `gradle.properties` and put the release notes in `CHANGELOG.md`. Its first heading must contain the version, or the release stops before publishing anything. A version with `beta` or `alpha` in it is uploaded as a Beta or Alpha file, and is a pre-release on GitHub.

Uploads use [Mod Publish Plugin](https://modmuss50.github.io/mod-publish-plugin/), set up in `fabric/build.gradle` and `neoforge/build.gradle`. To check what would be uploaded without sending anything, run it without `CURSEFORGE_TOKEN`. It then only does a dry run and prints the file, name and dependencies:

```
./gradlew publishMods -Pmc=26.3
```

## License

[MIT](LICENSE). The search syntax is inspired by the Extended+ mode of GT New Horizons' NotEnoughItems. Built on top of EMI by Emi, and SEMI (Seasonal EMI) by pandaismyname1 for Minecraft 26.x.
