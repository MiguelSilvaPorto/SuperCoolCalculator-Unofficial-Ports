# ProvaFabricaCircuito - estagios (corrente por elo)

Metodo pedido: provar a cadeia maquina por maquina. Cada estagio roda em primeiro plano
(`fabrica.ps1`), com limite curto. Estoque = materia-prima bruta + ferramentas de jogador
(sem intermediarios). O estagio N contem todas as maquinas dos estagios anteriores + exatamente
1 maquina nova; o ultimo passo do pedido e a maquina nova. Quando N falha, olhar so a maquina
nova / transferencia para ela.

Selecao: constante `STAGE` em `docs/research/robots/ProvaFabricaCircuito.java`.

## Tabela

| Estagio | Maquinas (cumulativo) | Alvo (ultimo passo) | Querido | Feito | Ticks | Resultado / motivo |
|---:|---|---|---:|---:|---:|---|
| 1 | EBF (multibloco) | checagem de estrutura | formada | formada | 922 | PASSOU (alto-forno formado em 14,10,0; fix: camadas invertidas -> bobinas no meio, casings no topo) |
| 2 | Freezer (multibloco) | checagem de estrutura | formada | formada | 705 | PASSOU (freezer formado em 14,10,0) |
| 3 | arc furnace | 7x Copper Ingot (`gregtech:gt.recipe.arcfurnace`) | 7 | 2 entregue / 0 runs concluidos (progresso 37/78 no 1o run) | 8881 | FALHOU (sem movimento efetivo 60s; `WAITING_POWER/WAITING_OUTPUT`, maquina progredia 1 tick/200 game ticks; gerador embaixo voltado DOWN nao alimentava; injecao direta 1A taken=0 no 1o log) |
| 4+ | descoberto do plano de referencia (`Circuit_Basic`) em runtime; cada fronteira = primeiro passo de um tipo de maquina novo | saida desse passo | passo.times * saida | - | - | pendente (tabela real impressa pelo robo) |
| 999 | fabrica completa (planos reais) | Vacuum Tube + Electronic Circuit + Good Electronic Circuit | 1+1+1 | - | - | pendente |

Notas:
- Estagios 1-2 provam estrutura antes de qualquer receita multibloco.
- Estagio 3 e o caso que travava (1/7 antes da correcao de energia): precisa chegar a 7/7.
- O robo imprime `ESTAGIO n ... MAQUINAS=...` e por passo `PASSO ... querido=... feito=...`, e termina com `STAGE n PASSED/FAILED motivo=...`.
- Estagios >=3 usam o plano real do circuito de referencia; o alvo do estagio e a saida do passo-fronteira (quantidade completa do passo).
