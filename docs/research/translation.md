# Translations: whole mod in Brazilian Portuguese

This note records how the 1.7.10 port carries texts in English (`en_US`) and Brazilian
Portuguese (`pt_BR`), the glossary chosen for the mod, and the rules the translation test
enforces. The reference for Portuguese was the original Super Cool Calculator 1.7.3
`pt_br.json` (MIT, XxRonaldxX). Where the original left English or had no equivalent, the
Portuguese text was written here for 1.7.10 terms (for example ore dictionary names instead
of newer tags, and FE/tick where the original uses RF/tick).

## Where the language files live

Every directory below has a pair, `en_US.lang` and `pt_BR.lang`:

| Directory under `assets/` | Content | Loaded by |
|---|---|---|
| `scc_unofficial/lang` | cables, connectors, terminals, controller, commands, upgrade stones, shared execution errors | standard `assets/<domain>/lang/<lang>.lang` scan |
| `scc_unofficial/gear_lang` | Stellar Gear, modules, designs, effects | `GearLang.register()` |
| `scc_unofficial/terminal_fluid/lang` | terminal fluid tab and fluid order messages | standard `/lang/` scan |
| `scc_crafters/lang` | Calculation Crafters and multiblock | standard `/lang/` scan |
| `scc_processing/lang` | Processing Calculators, modules, status and refusal texts | standard `/lang/` scan |
| `scc_forge/lang` | Star Forge and Star Anvil | `ForgeLang.register()` (also under `/lang/`) |
| `scc_sky/lang` | lenses, Star Chart, Sky Harvester, Star Quarry and cards | `SkyLang.register()` (also under `/lang/`) |
| `scc_parts/lang` | Interface, Requester, Emitter, Destructor, Constructor, Collector, Network Tool | standard `/lang/` scan |
| `scc_transfer/lang` | Transfer Calculator | standard `/lang/` scan |
| `scc_terminals/lang` | storage terminal and monitors | standard `/lang/` scan |
| `scc_vault/lang` | item, fluid, energy, chemical storage | standard `/lang/` scan |
| `scc_order/lang` | order dialog and order result states | standard `/lang/` scan |
| `scc_window/lang` | window controls | standard `/lang/` scan |
| `scc_deco/lang` | Starlight decorative blocks | standard `/lang/` scan |

Files are UTF-8 without BOM and with LF line endings. A key is `name=value`; blank lines and
lines starting with `#` are comments. Keys stay ASCII and stable because saves and packets
refer to them. A value must not be empty. The same key may appear in more than one domain
for historical reasons, but every copy must have the same English text and the same
Portuguese text.

## Canonical names (glossary)

One thing has one name in Portuguese everywhere: item name, block name, tooltip, chat and
screen title. Parentheses around a tier follow the original Portuguese.

| English | Portuguese (`pt_BR`) |
|---|---|
| Calculation Crafter / Big / Huge | Calculador de Fabricação / Calculador de Fabricação Grande / Calculador de Fabricação Enorme |
| Crafter Lattice | Rede Crafter |
| Crafter Spire | Pilar Crafter |
| Processing Calculator | Calculadora de Processamento |
| Processing Calculator Panel (wall) | Painel Calculadora de Processamento |
| Custom Pattern Module | Módulo de Padrão Personalizado |
| Routing Module | Módulo de Roteamento |
| Supply Module | Módulo de Abastecimento |
| Interface | Interface |
| Requester | Requisitador |
| Sky Harvester / Big / Huge | Colheitadeira Celeste / Colheitadeira Celeste Grande / Colheitadeira Celeste Enorme |
| Harvester Lens | Lente da Colheitadeira |
| Harvester Mirror | Espelho da Colheitadeira |
| Star Quarry | Pedreira Estelar |
| Quarry Card | Cartão de Pedreira (for example `Cartão de Pedreira: Fortuna`) |
| Quarry Survey Tool | Ferramenta de Medição da Pedreira |
| Star Chart | Carta Celeste |
| Star Forge | Forja Estelar |
| Star Anvil | Bigorna Estelar |
| Focus Pylon | Pilar de Foco |
| Forge Overclock | Acelerador da Forja |
| Forge Regulator | Regulador da Forja |
| Stellar Gear | Equipamento Estelar |
| Stellar Module | Módulo Estelar |
| Calculator Controller | Controlador de Rede |
| Storage Connector | Conector de Armazenamento |
| Network Cable | Cabo de Rede |
| Network Terminal | Terminal de Rede |
| Transfer Calculator | Calculadora de Transferência |
| Stellar Distributor | Distribuidor Estelar |
| Basic / Red Dwarf / Yellow Star / Blue Giant / Neutron Star / Singularity | Básico / Anã Vermelha / Estrela Amarela / Gigante Azul / Estrela de Nêutrons / Singularidade |
| Chronon | Chronon (proper name) |

Family names follow the original: `Calculador de Fabricação` is masculine, while
`Calculadora de Processamento` and `Calculadora de Transferência` are feminine. This is
intentional and matches the original Portuguese.

Other wording choices:

- `tick` / `ticks` in counts is written `tique` / `tiques` (plural after numbers). `FE/t`
  stays an abbreviated unit.
- `buffer` is `reserva` (for example `Reserva: %s / %s FE`).
- `slots` is kept as `slot`/`slots` inside prose where the original Portuguese does; the
  short counter labels use `Espaços %s / %s`.
- `Slots` is not used as an English-only value; all standalone English values are either
  translated or listed as intentional exceptions (proper names, units, symbols and layout
  codes such as `AUT`, `IN`, `OUT`, `BTH`, `FUL`, `OFF` and `Singul.`).
- `Just Transformation Calculator` is written `Calculadora de Just Transformation` when a
  sentence needs the machine name.
- The port keeps `Redstone` as the material name and `Chronon` as the item name.
- `itemGroup.*` keys, `tile.interface.name`, `tile.requester.name` and the shared
  `SccPort` configuration comments are owned by other work and were not renamed here.
- `ControllerConfig.show()` output (`power = on/off`), `EnergyPolicy` /
  `DistributorClassifier` reason codes and `RecipePreparer` diagnostic/log lines stay
  machine- or log-oriented English; player screens show them through language keys instead.

## Keys for player-visible messages

Hardcoded Java sentences shown to a player live in the paired language files:

- Commands under `/scc` use `scc.cmd.*` keys. `CommandNetwork` sends
  `ChatComponentTranslation` components so the client translates them. Operator failures
  from `ControllerCommandLogic` carry a key and arguments alongside the old `message()`
  field.
- Processing messages and GregTech refusals use `scc_processing.msg.*` and
  `scc_processing.refusal.*`. Engines and NBT store `Localized.key(key, args...)` strings.
  `ProcessingCalculatorScreen` and `ProcessingOrders` call `Localized.translate` or
  `Localized.chat`, so the client chooses the language and the argument order is kept.
- Craft execution failures use `scc.craft.msg.*` through the same `Localized` helper.
  `CrafterJob.statusFor` recognises the key as well as old English saves; requester rows
  translate their `lastFail` text when it is set.
- Requester failures use `scc_parts.requester.fail.*`. `RequesterOrders` resolves them when
  it stores `row.lastFail` with `Localized.translate`; on a dedicated server the server's
  language applies until the Requester window (owned by another work) translates the key
  itself.
- Monitor chat lines use `scc.msg.monitor.calculator_report` and
  `scc.msg.monitor.calculator_entry` directly as `ChatComponentTranslation` keys.
- Fluid tooltip amounts use `scc.gui.terminal.fluid.amount` with the formatted amount and
  bucket count as arguments.
- Container display names use `container.*` keys (`container.star_forge`,
  `container.star_anvil`, `container.scc_interface`, `container.scc_subnet`,
  `container.scc_destructor`, `container.scc_sky.harvester`, `container.scc_sky.quarry`).
- Star Quarry's default filler label uses `scc.gui.quarry.fill.default`.

`Localized` stores the key, then a U+001F separator for each argument, in the existing
`String` fields (NBT, sync tags, chat strings). It recognises keys by the `scc.` / `scc_`
prefix and returns legacy raw text unchanged, so old worlds keep their saved messages.
Arguments that are themselves keys are translated recursively.

## Test rules

`TranslationTest` (under `src/test/java/io/github/miguelsilvaporto/sccport/lang/`)
checks the whole mod:

1. Every language directory has both files, and every directory is either under `lang/`
   (Forge's automatic scan) or the known `gear_lang` loader path.
2. No BOM, no CR/CRLF, strict UTF-8, well-formed `key=value` lines, non-empty values, no
   duplicate key inside one file.
3. `en_US` and `pt_BR` have exactly the same keys in both directions, and every key has the
   same placeholder sequence (`%s`, `%d`, `%%`, ...) in both languages.
4. Copies of a key in several domain files never disagree within a language.
5. Portuguese values are not left equal to English unless listed with a reason (proper
   names, units/formats, symbols, layout abbreviations/codes); canonical block and item
   names match this glossary; known old names and English leftovers are rejected.
6. Every key literal found in `src/main/java` exists in both languages; dynamic key
   prefixes have backing keys; runtime enum values (tiers, sky objects, cards, categories,
   modules, effects, statuses, and the dynamic UI/status families) have every generated
   key in both languages.
7. `WindowLayoutTest` remains the visual check that the longer Portuguese names still fit
   and do not overlap in the tested windows.

Not covered by unit tests: a real Minecraft client/server run and screenshots. The task
forbids starting the game; language loading and screen fonts were checked statically and
through the font-width layout test only. `ControllerConfig.show()` keeps its machine-readable
operator format (`power = on/off`) and internal diagnostic strings (`RecipePreparer` status,
`EnergyPolicy`/`DistributorClassifier` reason codes, `TierItems.noCraftingTableReason`, log
lines and config comments) stay English; no player window renders those strings as prose.
