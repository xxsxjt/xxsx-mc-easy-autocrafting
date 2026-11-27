# Easy Autocrafting Acceptance Matrix (MC 26.1.2 / NeoForge 26.1.2.124)

## Build & Packaging
- `./gradlew clean check build --no-daemon` succeeds cleanly on JDK 25.
- `engine` JUnit 6 test suite (`CraftingPlannerTest` + `StorageAndHostCatalogTest`, 15 tests) passes 100%.
- Output JAR `xxsx-easy-autocrafting-neoforge-26.1.2-0.1.0.jar` includes `com/xxsx/easyautocrafting/engine/**`, `META-INF/neoforge.mods.toml` (`license="AGPL-3.0-only"`), `META-INF/LICENSE`, bilingual `zh_cn.json` & `en_us.json`, all textures/models/recipes/loot tables, and zero `mezz/` JEI shaded classes.

## Core Functional Guarantees
1. **Recursive Multi-Step Tree & Tool Preservation**: Ingot -> Plate (with Hammer) -> Wire (with Wire Cutters) -> Insulated Wire -> Circuit -> Machine Casing resolves in a single click while returning reusable tools.
2. **Exact Missing Leaf Reporting**: Shortfalls accumulate across all missing ingredient slots and report exact leaf quantities.
3. **Storage Interop**: Unified `ContainerNetwork` bridges Temple of Nihility Void Vault (`templenihility:nihility_vault`), AE2, Refined Storage, Tom's Simple Storage, drawers, and vanilla containers via transactional `Capabilities.Item.BLOCK` + reflective fallback.
4. **Multi-Station Expansion**: Adjacent/wired Crafting Table, Stonecutter, Smithing Table, Furnace/Blast Furnace/Smoker, and Artisan Worktables automatically unlock in the crafting tree and light up the terminal's top station chips.
5. **JEI Transfer**: Clicking JEI `[+]` inside `AutocraftingTerminalScreen` pulls ingredients from the connected network & inventory into the 3x3 crafting grid without bundling JEI.
