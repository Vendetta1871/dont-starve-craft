# 10 — Glossary & Mod Mapping

Canonical DS term → canonical prefab/component id → our mod name. **Rule:** when our
content is a 1:1 port, our registry id copies the DS prefab id verbatim (`snake_case`,
no extra underscores). When it's our own invention, the id must not collide with a DS
id and the docs must say it's ours.

## Terms

| DS term | Canonical id(s) | Our mod |
|---|---|---|
| World / surface level | `forest` level | `dontstarve:islands` dimension, one island per run |
| Run wipe ("new world") | [DS1] game-over → new world | `IslandState.advance()` (index++, new island) |
| Codex Umbra | `waxwelljournal` (Maxwell's book) | **our entry**: reading it outside the islands drops the player's belongings on the spot and sends them to the current island; consumed. One free copy on first join; recipe book + wither rose (ours) |
| Sky (post-death limbo) [DS1] | — | our planned ghost-hold state, not a dimension |
| Moon Portal | `multiplayer_portal_moonrock` (tag `moonportal`) | **Sky Portal** (escape, one-way) |
| Moon Rock Idol | `moonrockidol` (key: `moonrocknugget` + `purplegem`) | escape key item — keep ids |
| Moon Rock shard | `moonrocknugget` | our `moonrocknugget` |
| Meat Effigy | `resurrectionstatue` | `resurrectionstatue` block (in-run revive; builder linked free, others −5 HP = 40 × 2/15; consumed on use) |
| Telltale Heart | `reviver` | `reviver` item (revive at 50/150 of max health) |
| Ghost | `playerghost` tag, `ghost.lua` | ghost state in islands dim |
| Charlie / darkness killer | `grue` component | the grue in `survive/Survival.java` with `survive/DSLight.java`: in darkness (light below 0.05) the first hit lands after 5–10 s, then every 5–11 s for 100 DS health and −20 sanity; light above 0.075 ends the hunt |
| Sanity | `sanity` component | DST sanity (Wilson 200) with DST rates in `survive/DSStats.java`/`survive/Survival.java`: dusk/night light loss, monster auras within 10 blocks, dead-teammate drain, sanity HUD badge |
| Hunger | `hunger` component | DST hunger (Wilson 150, 75/480 per DS s) and starvation at 1.25 health per DS s in `survive/DSStats.java`/`survive/Survival.java`; vanilla hunger held still, only DS foods edible |
| Spoilage | `perishable` component | DST freshness in `item/Perishable.java`: counts down in DS seconds on players and ground (×1.5), stale/spoiled edible values, rot at 0, freshness-averaged stacks, fridge ×0.5, cold/heat ×0.75/×1.25 |
| Science tiers | `researchlab`/`researchlab2`/`researchlab4`/`researchlab3` | the four DST prototypers (`craft/PrototyperBlock.java`, `craft/TechTrees.java`): Science Machine (`researchlab`, SCIENCE 1/MAGIC 1), Alchemy Engine (`researchlab2`, SCIENCE 2/MAGIC 1), Prestihatitator (`researchlab4`, MAGIC 2), Shadow Manipulator (`researchlab3`, MAGIC 3); tech from the closest one within 4 blocks, prototyping teaches the recipe (+15 sanity), vanilla crafting off on the islands (`craft/Builder.java`) |
| Werepig full moon | `moonphase` clock + `werepig` | future |
| Hound waves | `hounded` component (`hounded.lua:54-57`) | `survive/HoundWave` — compressed schedule, 120 s warning, clock runs only while living run members are on the island; `/ds hound now` for tests |
| Hound | `hound` (150 HP / 20 dmg, `tuning.lua:1490-1491`) | own `hound` mob (`entity/Hound`, placeholder wolf-shaped model); loot monstermeat 100 % + houndstooth 12.5 % (`hound.lua:110-114`). No hound drops beardhair — see `content/mechanics-cheatsheet.md` |
| Grass tuft | `grass` (`grass.lua:248-254`) | `grass` block (`world/PickableBlock.java`), picked by hand for 1 cutgrass: wild plants regrow every 1440 DS s with no cycle limit; a dug and replanted one starts barren (fertilizer hook only) and then has 20 cycles; shovel dig drops cutgrass if ripe + `dug_grass` |
| Sapling | `sapling` (twig bush, `sapling.lua:141`) | `sapling` block (`world/PickableBlock.java`), picked for twigs every 1920 DS s, unlimited while wild; dug and replanted it starts barren; shovel dig drops twigs if ripe + `dug_sapling` |
| Evergreen | `evergreen`, `evergreen_sparse` (`evergreens.lua`) | `evergreen`/`evergreen_sparse` trees (`world/EvergreenBlock.java`, `world/EvergreenTree.java`): trunk column with the short/normal/tall/old stage, crown, stump and burnt tree; CHOP 5/10/15/1 hits, logs and pinecones, pinecones plant saplings, burning leaves a charcoal-dropping burnt tree that decays; worldgen places random stages; placeholder spruce textures; Leif not ported |
| Boulder | `rock1`, `rock2` (`rocks.lua:65-85`) | `rock1`/`rock2` blocks (`world/BoulderBlock.java`): MINE 6 pickaxe hits, rocks ×3 plus nitre/gold and flint with DST chance rolls |
| Moon rock boulder | `rock_moon` (`rocks.lua:111-118`) | `rock_moon` block on the island's meteorite (`world/BoulderBlock.java`, `world/IslandChunkGenerator.java`): MINE 6 pickaxe hits, rocks, flint and 2–4 `moonrocknugget` |
| Spider den | `spiderden` (`spiderden.lua`) | `spider_den` tier 1 (`world/SpiderDenBlock.java`): childspawner, 3 spiders, regen 90 DS s, releases one per 5 s outside day (dusk/night), hit → 2 defenders, destroyed → all out; loot silk ×2. Tiers 2-3/queen not ported |
| Spider | `spider` (`spider.lua`) | own `spider` mob (placeholder vanilla look): 100→13.3 HP, 20→2.7 dmg, 3 s period, target radius 4, homeless sleep by day, den spiders go home at dawn |
| Spider loot | one item: monstermeat 50 %, silk 25 %, spidergland 25 % (`spider.lua:645-650`) | `dontstarve:entities/spider` loot table |
| Boards | `boards` = 4 logs (`recipes.lua:459`) | `boards` item + shapeless recipe (logs tag) |
| Torch | `torch` = 2 cutgrass + 2 twigs (`recipes.lua:425`); TORCH_FUEL 75 s | the **vanilla torch** (`item/DSTorch.java`): on the islands it cannot be placed, burns in hand (durability = 75 DS s fuel), lights the head block, ignites on hit and lights burnables (`DSFire.light`); vanilla stick+coal recipe locked on the islands (`not_in_islands_shaped`) |
| DST work / tools | `workable`/`finiteuses` components; `axe`, `goldenaxe`, `pickaxe`, `goldenpickaxe`, `shovel`, `goldenshovel`, `hammer`, `pitchfork`, `goldenpitchfork`, `razor` | `work/DSWork.java` and `item/DSToolItem.java`: one filled mining bar is one hit with the right tool, targets take their DST hits (boulders MINE 6, prototypers HAMMER 4, plants DIG 1, evergreens CHOP by size); tools wear per use and per attack, golden 1/4, pitchfork 1/8, and break when used up |
| Hammer recipe loot | `lootdropper` GetRecipeLoot (`HAMMER_LOOT_PERCENT` 0.5) | `work/DSWork.dropRecipeLoot`: half of each recipe ingredient back (a quarter when burnt, plus 40 % charcoal), character ingredients not returned |
| Berry bush | `berrybush`, `berrybush2` | `berrybush`/`berrybush2` pickables (`world/PickableBlock.java`): berries, regrow 1440 + 240 per cycle + up to 960 s, 3 + random(2) cycles when transplanted, large burnable/medium propagator; dig → `dug_berrybush` (twigs when barren) |
| Carrot | `carrot_planted` | `carrot_planted` pickable (`world/PickableBlock.java`, `world/FloraRegrowth.java`): carrot, removed when picked, small burnable; regrows by day outside winter |
| Flower | `flower` (`flower_rose`) | `flower` pickable (`world/FlowerBlock.java`): petals, ten looks plus the 1 % rose that pricks for 1 DS health, +5 sanity on pick, removed when picked, small burnable; regrows only on wet ground (weather not ported) |
| Reeds | `reeds` | `reeds` pickable (`world/PickableBlock.java`, `world/FloraRegrowth.java`): cutreeds every 1440 DS s, unlimited, not diggable, small burnable; regrows only in spring |
| Regrowth manager | `regrowthmanager` component (`carrot_planted`, `flower`, `reeds`) | `world/FloraRegrowth.java`: a removed plant starts a timer; when due it grows a new one within 20 blocks, away from players (76.8) and structures, on the same ground, with no crowding; the type's clock follows season/weather; failed tries restart the timer |
| Ground flint | `flint` ground item | `world/GroundFlint.java`: loose flint items on meadow columns at chunk load, never despawn |
| Fire engine | `burnable`, `propagator` components | `fire/DSFire.java`, `fire/DSBurnable.java`, `fire/DSPropagator.java`: ignite, smoulder, heat spread, decay, extinguish, fire damage, fire fx light and the heater |
| Campfire / fire pit | `campfire`, `firepit` | `fire/FueledFireBlock.java` with `fire/FuelValues.java`: DST fuel values, four fuel sections, light and warmth; the campfire burns out (ash, or charcoal when fed to the top) and the fire pit is hammered in 4 hits |
| Ash and charcoal | `ash`, `charcoal` | `fire/DSBurnable.defaultBurnt` leaves `ash`; `world/BurntEvergreenBlock.java` and campfires give `charcoal` |
| Cooking on fire | `cooker`, `cookable` (`berries_cooked`, `carrot_cooked`, `cookedmonstermeat`) | `fire/Cooking.java`: right-click a cookable on a burning campfire/fire pit, one item cooks instantly and the product keeps half the lost freshness |
| Crock Pot | `cookpot` (`stewer`, `cooking`) | `cook/CookpotBlock.java`, `cook/CookpotBlockEntity.java`: four ingredient slots, the DST recipe resolver (`cook/Cooking.java`): every ingredient value, recipe test, priority and weight, `wetgoop` fallback, `BASE_COOK_TIME`, the finished dish spoils in the pot; hammer and burning |
| Prepared foods | `preparedfoods.lua` prefabs (`meatballs`, `wetgoop`, …) | `cook/CookInit.java`, `cook/CookRecipeData.java`: every base cookpot dish as `dontstarve:<prefab>` with DST hunger/health/sanity, perish time and warm/cold belly temperature |
| Drying Rack | `meatrack` (`dryingrack`) | `storage/DryingRackBlock.java`, `storage/DryingRackBlockEntity.java`: three slots, dryables dry for their DST time and do not perish while drying, dried items resume when taken off; medium burnable, hammer 4 hits |
| Ice Box | `icebox` | `storage/IceboxBlock.java`, `storage/IceboxBlockEntity.java`: nine food-only slots, `PERISH_FRIDGE_MULT` 0.5, hammered in 2 hits |

## Naming rules for our registry

1. Ported 1:1 → DS prefab id: `moonrocknugget`, `moonrockidol`, `resurrectionstatue`,
   `reviver`, `monstermeat`, `smallmeat`, `spoiled_food`, `beefalowool`, `pigskin`,
   `blowdart_sleep`, `armor_sanity`, `footballhat`, `minerhat`, `cane`, `bugnet`,
   `spider_eggs`, `caged_bird`.
2. Our inventions get DS-flavored but distinct ids: `islands`
   (dimension), `sky_portal` (escape), `ghost` state (internal).
3. Display strings copy DS `STRINGS.NAMES` wording ("Moon Rock", "Telltale Heart",
   "Meat Effigy") so players recognize them; en_us + ru_ru.
4. Never reuse a DS id for non-DS behavior (e.g. don't name our sacrifice mechanic
   `sacrificer` — it would imply a ported component that doesn't exist).

## Design-decision provenance (what is NOT from DS)

- 120 s all-ghost wipe timer — ours (blend of DS1 permadeath + DST ghost window).
- Codex Umbra as the entry (belongings dropped where the book is read) — ours (MC
  adaptation of "you arrive with nothing"); DS seconds are scaled ×2.5 to the MC day.
- Islands-in-one-dimension-at-fixed-X trick — ours (engineering choice, see
  `world/IslandState.java`).
