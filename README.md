# Super Cool Calculator - Unofficial Ports

> **These are unofficial ports.** They are not made, supported or endorsed by the author of Super Cool Calculator.
> Please report problems with these ports in **this** repository, never in the original one.

**Super Cool Calculator (SCC)** by **XxRonaldxX**, rewritten for older Minecraft versions, one version at a time.

- Original mod: https://github.com/xXxRonaldxXx/SuperCoolCalculator
- Based on SCC **1.7.3** (MIT). Nothing from any newer version of the original is used here, now or later, as its author
  [asked](https://github.com/xXxRonaldxXx/SuperCoolCalculator/issues/416). See [CONTRIBUTING.md](CONTRIBUTING.md).

## Versions

| Minecraft | Folder | Status |
|---|---|---|
| 1.7.10 (Forge, for GregTech: New Horizons) | [versions/1.7.10](versions/1.7.10) | In progress: storage network, terminals, wireless links, orders/autocrafting, calculators, RF/FE energy, fluids, sky and Star Forge, Stellar Cradle, facades, security and diagnostics are implemented; game and dedicated-server checks still pending |
| 1.12.2 (Forge) | - | Planned |
| 1.20.1 (Forge) | - | Planned |

The order, the features and what is left out are in [SCOPE.md](SCOPE.md).
How work is split, checked and merged is in [docs/WORKFLOW.md](docs/WORKFLOW.md).

## Building

Each version is its own project:

```
cd versions/1.7.10
./gradlew build
```

The finished jar is written to `build/libs` in that folder.

## Credits and license

- **XxRonaldxX** - author of the original Super Cool Calculator.
- **GTNewHorizons** - the [ExampleMod1.7.10](https://github.com/GTNewHorizons/ExampleMod1.7.10) build setup used for 1.7.10.

MIT, see [LICENSE](LICENSE). The original copyright notice is kept there.

## Em português

Ports **não oficiais** do Super Cool Calculator para versões antigas do Minecraft, feitos uma versão por vez,
começando pela 1.7.10. O mod original é de XxRonaldxX. Problemas destes ports devem ser relatados aqui, e não ao
autor original.

Este projeto usa somente o SCC 1.7.3, que saiu com a licença MIT. Em respeito ao que o autor original
[pediu](https://github.com/xXxRonaldxXx/SuperCoolCalculator/issues/416), nada das versões mais novas dele é usado aqui.
As regras estão em [CONTRIBUTING.md](CONTRIBUTING.md).
