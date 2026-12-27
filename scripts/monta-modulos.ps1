$e="$([Environment]::GetFolderPath('MyDocuments'))\Projetos\SCC-original-estudo"; $p="$env:APPDATA\PrismLauncher"; $t=[IO.File]::ReadAllText("$e\robo\src\sccfotos\Fotos.java")
function Troca($a,$b){ if(!$script:t.Contains($a)){ throw "nao achei: $($a.Substring(0,[Math]::Min(70,$a.Length)))" }; $script:t=$script:t.Replace($a,$b) }
Troca '    static void listar() {' '    static final Map<String, String[]> MODULOS = new LinkedHashMap<>();
    static final boolean MODO = !System.getProperty("fotos.modulos", "").isEmpty();
    static {
        MODULOS.put("processing_calculator", new String[] { "routing_module", "supply_module", "pattern_module" });
        MODULOS.put("stellar_distributor", new String[] { "charging_module", "fe_module", "source_module", "range_upgrade" });
        MODULOS.put("star_forge", new String[] { "forge_overclock", "forge_regulator" });
        MODULOS.put("star_quarry_singularity", new String[] { "quarry_card_filter", "quarry_card_fill", "quarry_card_fluids", "quarry_card_fortune", "quarry_card_ores", "quarry_card_void" });
        MODULOS.put("star_quarry_neutron_star", new String[] { "quarry_card_orbital", "quarry_card_silk" });
        MODULOS.put("network_antenna", new String[] { "range_upgrade", "infinite_range_upgrade", "dimensional_upgrade" });
        MODULOS.put("wireless_transmitter", new String[] { "range_upgrade", "infinite_range_upgrade", "dimensional_upgrade" });
        MODULOS.put("star_anvil", new String[] { "stellar_drill", "stellar_module_speed", "stellar_module_fortune", "stellar_module_efficiency" });
        MODULOS.put("constellation_pedestal", new String[] { "stellar_pocket", "constellation_expansion_i", "constellation_expansion_ii" });
    }
    /** Puts each module into the first free slot of the open machine that takes it, never into the player inventory. */
    static void encaixar(String[] ids) {
        var m = jogador().containerMenu;
        for (String id : ids) {
            ItemStack s = new ItemStack(it(id)); boolean ok = false;
            for (var v : m.slots) if (v.container != jogador().getInventory() && !v.hasItem() && v.mayPlace(s)) { v.set(s.copy()); ok = true; break; }
            diz("modulo " + id + (ok ? " encaixado" : " NAO coube em " + m.getClass().getSimpleName()));
        }
        m.broadcastChanges();
    }
    static void vira(Vec3 olho, Vec3 alvo) { Vec3 d = alvo.subtract(olho); mc().player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z))); mc().player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)))); mc().player.yRotO = mc().player.getYRot(); mc().player.xRotO = mc().player.getXRot(); }
    static void voar(Vec3 p) { servidor(() -> { jogador().getAbilities().flying = true; jogador().onUpdateAbilities(); jogador().teleportTo(mundo(), p.x, p.y, p.z, 0F, 0F); }); }
    /** Several pictures without any window: the bent beam and the quarry at work. */
    static void cenas() {
        fila.add(fechar()); fila.add(faz(() -> { mc().options.hideGui = true; servidor(() -> comando("time set 18000")); }));
        Alvo h = alvoPor("sky_harvester"); fila.add(new Passo("feixe", () -> servidor(h.montar), () -> chegou(h), 10, 3000, 15000));
        double turno = 18000 / 24000.0; Vec3 dir = de.scc.calculator.star.SkyObject.SINGULARITY.direction(turno), lente = new Vec3(CX + 0.5, Y + 3.15, CZ + 0.5), lado = dir.cross(new Vec3(0, 1, 0)).normalize();
        filme("cena-feixe-base", lente.add(dir.scale(-7)).add(lado.scale(2.5)).add(0, 1.5, 0), lente.add(dir.scale(60)), 6, 600);
        filme("cena-feixe-lado", lente.add(dir.scale(70)).add(lado.scale(-70)), lente.add(dir.scale(100)), 6, 1200);
        fila.add(faz(() -> servidor(() -> comando("time set 6000"))));
        for (String n : new String[] { "star_quarry_yellow_star", "star_quarry_singularity" }) {
            Alvo q = alvoPor(n); fila.add(new Passo("pedreira " + n, () -> servidor(q.montar), () -> chegou(q), 8, 900, 15000)); fila.add(abrir(q));
            fila.add(new Passo("", () -> { for (SccButton k : botoes(mc().screen)) if (rotulo(k).startsWith("Iniciar")) { k.click(k.x + 2, k.y + 2); break; } }, () -> true, 5, 700, 3000)); fila.add(fechar());
            fila.add(faz(() -> { var be = mc().level.getBlockEntity(NUCLEO); if (be instanceof de.scc.calculator.network.StarQuarryBlockEntity s) { Vec3 c = de.scc.calculator.client.star.StarQuarryRenderer.starPos(s).add(Vec3.atLowerCornerOf(NUCLEO)); Deque<Passo> resto = new ArrayDeque<>(fila); fila.clear(); filme("cena-" + n, c.add(-9, 1.5, -5), c.add(0, -3, 0), 14, 120); fila.addAll(resto); } else diz("pedreira sem dados: " + be); }));
        }
    }
    static void filme(String nome, Vec3 olho, Vec3 alvo, int n, int ms) {
        fila.add(new Passo("ir " + nome, () -> voar(olho), () -> mc().player.position().distanceTo(olho) < 3, 10, 1500, 20000));
        for (int i = 0; i < n; i++) { int q = i; fila.add(new Passo("", () -> vira(mc().player.getEyePosition(), alvo), () -> true, 2, ms, 5000)); fila.add(faz(() -> imagem(nome + "-" + (q < 10 ? "0" : "") + q, false))); }
    }
    static Alvo alvoPor(String n) { List<Alvo> antes = new ArrayList<>(alvos); alvos.clear(); so = n; listar(); Alvo a = alvos.poll(); alvos.clear(); alvos.addAll(antes); return a; }
    static String so = System.getProperty("fotos.so", "");

    static void listar() {'
Troca '        String so = System.getProperty("fotos.so", "");
' ''
Troca 'for (String n : ordem) {' 'if (MODO && !so.isEmpty()) { ordem.clear(); ordem.addAll(Arrays.asList(so.split(","))); }
        for (String n : ordem) {'
Troca 'if (!montado) { montado = true; listar(); preparar(); }' 'if (!montado) { montado = true; preparar(); if (MODO) { so = String.join(",", MODULOS.keySet()); listar(); } else listar(); }'
Troca 'if (alvos.isEmpty()) fim("completo"); abrirAlvo(alvos.poll());' 'if (alvos.isEmpty()) { if (MODO && !cenasFeitas) { cenasFeitas = true; cenas(); } else fim("completo"); } else abrirAlvo(alvos.poll());'
Troca 'static int[] base;' 'static boolean cenasFeitas; static int[] base;'
Troca '            List<SccButton> l = botoes(s); int n = Math.min(l.size(), MAX_BOTOES);' '            if (MODO) {
                for (SccButton k : botoes(s)) repetido(s, k);
                String[] ids = MODULOS.get(a.nome.substring(6)); Deque<Passo> resto = new ArrayDeque<>(fila); fila.clear();
                fila.add(new Passo("", () -> servidor(() -> encaixar(ids)), () -> true, 6, 900, 4000)); fila.add(fechar()); fila.add(abrir(a));
                fila.add(faz(() -> { base = null; imagem(a.nome + "+modulos", false); relata(a.nome + "+modulos", mc().screen); botoesDe(a, mc().screen); })); fila.addAll(resto); return;
            }
            botoesDe(a, s);
        }));
    }
    static void botoesDe(Alvo a, Screen s) {
            if (s == null) return;
            List<SccButton> l = botoes(s); int n = Math.min(l.size(), MAX_BOTOES);'
Troca 'return null; }); }
        }));
    }' 'return null; }); }
    }'

New-Item -ItemType Directory -Force "$e\robo\src2\sccfotos","$e\robo\out2\META-INF" | Out-Null; [IO.File]::WriteAllText("$e\robo\src2\sccfotos\Fotos.java",$t); Copy-Item "$e\robo\out\META-INF\*" "$e\robo\out2\META-INF" -Force
& "$p\java\java-runtime-delta\bin\javac.exe" -nowarn -encoding UTF-8 -proc:none "@$e\robo\cp.txt" -d "$e\robo\out2" "$e\robo\src2\sccfotos\Fotos.java" 2>&1 | Select-Object -Last 40; "javac $LASTEXITCODE"