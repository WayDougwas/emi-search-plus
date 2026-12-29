# EMI Search Plus (EMIS+) 2.1.0

For Minecraft 26.1.2 · 26.2 · 26.3 · Fabric and NeoForge · client-side only

## New
- **Scrollable suggestions and history**: the list holds every match. Use the mouse wheel, the arrows or Page Up/Down.
- **`@=create`** finds exactly that mod, without its add-ons (`@create` also finds Create Aeronautics and others).
- **Item name suggestions** in the recipe bar: type `iron in`, press Tab and get `"Iron Ingot"`. Also after `<`, `>` and `^`. "Suggest item names" turns it on for the main bar too, or off.
- **Mods without items are hidden** from the `@` suggestions (libraries, the mod loader, EMI itself). Turn "Hide mods without items" off to see them again.
- **Faster number searches** such as `$"attack damage">10`: tooltips are read once, not again for every change to the number, and the recipe screen no longer freezes while it looks for slots to highlight.
- Each search is prepared once instead of up to three times, and the history file is only written when it changed.
- Every Minecraft version now shares the same EMI Search Plus version number.

## Fixed
- The "Search hovered item" key (Y) works on inventory, chest and recipe slots, and no longer opens while you type in a search box.
- Recipe bar: `!smelting | !crafting` finds both categories, and `-iron` hides every recipe that has iron in it.
- Recipe bar: the cursor and the page stay where they were when the results refresh.
- Variants of the same item (different data) are no longer mixed up.
- Tooltip numbers such as `1,000` and `10k` are read correctly, and `64k` or `3x3` is no longer taken for a sum.
- Changing two search settings quickly no longer turns off EMI's own options.
- The help screen shows its tooltips, and recipe tooltips are no longer covered by the highlights.
- NeoForge: Ctrl, Shift and Alt on the mod's keys are respected.

## Older versions
- The same version is available for Minecraft 1.21.1 and 1.20.1.
