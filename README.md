<p align="center"><img src="common/src/main/resources/emisearchplus_logo.png" width="96" alt="EMI Search Plus"></p>

<h1 align="center">EMI Search Plus (EMIS+)</h1>

<p align="center">A client-side add-on for <a href="https://github.com/emilyploszaj/emi">EMI</a> that turns its search bar into a real query language and adds a search bar to the recipe screen.<br>Minecraft 1.21.1 · Fabric &amp; NeoForge · EMI 1.1.24+</p>

[![Download on CurseForge](https://imgur.com/wIslPUC.png)](https://www.curseforge.com/minecraft/mc-mods/emisp) [![Download on Modrinth](https://imgur.com/nDUrOfm.png)](https://modrinth.com/mod/emisp)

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

| Loader | Needs |
|---|---|
| Fabric | Fabric Loader 0.16.14+, Fabric API, [EMI](https://modrinth.com/mod/emi) 1.1.24+ for Fabric. [Mod Menu](https://modrinth.com/mod/modmenu) is optional and adds a "Config" button. |
| NeoForge | NeoForge 21.1+, [EMI](https://modrinth.com/mod/emi) 1.1.24+ for NeoForge |

This branch is the Minecraft 1.21.1 version. The Minecraft 26.x version (which needs SEMI) is on the [`26.x`](https://github.com/WayDougwas/emi-search-plus/tree/26.x) branch.

## Building

Architectury multiloader project, JDK 21:

- `common/` has everything that doesn't depend on the loader: the search, the mixins into EMI and the screens.
- `fabric/` and `neoforge/` each hold only the entrypoint, the metadata and the build that bundles `common` into that loader's jar.

```
./gradlew build                 # jars: fabric/build/libs/ and neoforge/build/libs/
./gradlew :fabric:runClient     # dev client with EMI
./gradlew :neoforge:runClient
```

Versions (Minecraft, loaders, EMI) are in `versions/1.21.1.properties`; the mod version is in `gradle.properties`.

The mixins that hook vanilla methods (`Screen.init`, `render`, `keyPressed`...) are marked `remap = true`. Fabric runs 1.21.1 with intermediary names, and Loom rewrites those annotations when it remaps the Fabric jar.

## Testing

```sh
./gradlew build                                # build + unit tests (parser, calculator, text normalization)
./gradlew :fabric:runClient -Pselftest         # in-game self-test, dev client; the game closes by itself
./gradlew :neoforge:runClient -Pselftest
./gradlew :fabric:prodClient -Pselftest        # the same self-test on the Fabric release jar, in the real game
```

On the title screen the in-game self-test (`common/.../SelfTest.java`) checks:
- that every mixin applied, with Mixin's injection counting turned on, so a hook that misses its target fails instead of being skipped
- the Extended+ query
- the highlight styles
- the default keys
- translations
- the EMI config group
- the help screen

It then writes `selftest-report.txt` into the run folder (`fabric/run/1.21.1/`, `fabric/run/prod-1.21.1/` or `neoforge/run/1.21.1/`) and closes the game. `prodClient` matters on Fabric: the dev client runs with Mojang names, so only the real, intermediary-named game checks the remapped mixin names in the release jar.

The self-test doesn't join a world. Check the recipe search bar, slot highlighting and the hover menu by hand.

## Publishing a release

Releases are started by hand only: **Actions > Release > Run workflow**, on the branch (`.github/workflows/release.yml`; the **Build** workflow only builds every push and pull request and keeps the jars as run artifacts). It creates the tag `v<mod_version>+<mc>` (for example `v2.1.0+1.21.1`, with both values from `gradle.properties`) on the commit it built, and stops if that tag already exists. Pushing a tag yourself starts nothing.

The release builds every version, creates a GitHub release with the two jars, and uploads them to CurseForge with `./gradlew publishMods`, one file per Minecraft version and loader. Each file is tagged with its Minecraft version, loader, Java 21 and Client, and is linked to EMI (required). The Fabric files are also linked to Fabric API (required) and Mod Menu (optional).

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
./gradlew publishMods
```

## License

[MIT](LICENSE). The search syntax is inspired by the Extended+ mode of GT New Horizons' NotEnoughItems. Built on top of EMI by Emi.
