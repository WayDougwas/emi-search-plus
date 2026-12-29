# EMI Search Plus (EMIS+) 2.1.0

For Minecraft 26.1.2 · 26.2 · 26.3 · Fabric and NeoForge · client-side only

## New
- **Item name suggestions** in the recipe bar: type `iron in`, press Tab and get `"Iron Ingot"`. Works after `<`, `>` and `^` too. The new "Suggest item names" option can also turn it on for the main bar, or off.
- **Scrollable suggestions and history**: the list now holds every match. Use the mouse wheel, the arrow keys or Page Up/Down.
- **`@=create`** finds exactly that mod. `@create` still finds its add-ons too, such as Create Aeronautics.
- **Mods without items are hidden** from the `@` suggestions: libraries, the mod loader, EMI itself. Turn off "Hide mods without items" to see them again.

## Faster
- Changing the number in a search such as `$"attack damage">10` no longer reads every tooltip again.
- Filtering recipes by a tooltip number is faster, and the recipe screen does less work on the game's main thread. You will notice it most in big modpacks.

## Fixed
- The "Search hovered item" key (Y) works on inventory, chest and recipe slots, and no longer opens its menu while you type in a search box.
- Recipe bar: `!smelting | !crafting` finds both categories, and `-iron` hides every recipe that has iron in it.
- Recipe bar: the cursor and the page stay where they were when the results refresh.
- Variants of the same item (different data) are no longer mixed up.
- Tooltip numbers such as `1,000` and `10k` are read correctly, and `64k` or `3x3` is no longer taken for a sum.
- Changing two search settings quickly no longer turns off one of EMI's own options.
- The help screen shows its tooltips, and recipe tooltips are no longer covered by the highlights.
- NeoForge: Ctrl, Shift and Alt on the mod's keys are respected.

From now on every Minecraft version shares the same EMIS+ version number: 2.1.0 is also out for 1.21.1 and 1.20.1.
