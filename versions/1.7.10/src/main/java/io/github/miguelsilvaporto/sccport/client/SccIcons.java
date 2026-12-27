package io.github.miguelsilvaporto.sccport.client;

import java.util.HashMap;
import java.util.Map;

/**
 * Pixel icons of the Storage Connector buttons as drawn by the original window. Art, shape and
 * dark theme colours are from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * de/scc/calculator/client/screen/SccIcons.java.
 */
public final class SccIcons {

    private static final Map<String, String[]> ART = new HashMap<String, String[]>();

    static {
        put(
            "rs_ignore",
            "............",
            "............",
            "............",
            ".......oo...",
            "..oo..orRo..",
            ".orRoorpRro.",
            "orpRroorRo..",
            ".orRooooo...",
            "..ooorRro...",
            "..orrpRRro..",
            "...orRRro...",
            "....oooo....");
        put(
            "rs_high",
            "............",
            ".*...**...*.",
            "..*.oooo.*..",
            "...oppppo...",
            "...oprrpo...",
            "...oRrrRo...",
            "....oBbo....",
            "....oBbo....",
            "....oBbo....",
            "....oBbo....",
            "....oBbo....",
            ".....oo.....");
        put(
            "rs_low",
            "............",
            "............",
            "....oooo....",
            "...oRRRRo...",
            "...oRSSRo...",
            "...oRRRRo...",
            "....oBbo....",
            "....oBbo....",
            "....oBbo....",
            "....oBbo....",
            "....oBbo....",
            ".....oo.....");
        put(
            "dir_in",
            ".....oo.....",
            "....o+#o....",
            "....o+#o....",
            "...oo+#oo...",
            "..o+####-o..",
            ".o.o+##-o.o.",
            "oto.o##o.oto",
            "oto..oo..oto",
            "otooooooooto",
            "osssssssssso",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "dir_out",
            ".....oo.....",
            "....o##o....",
            "...o+##-o...",
            "..o+####-o..",
            ".o.oo+#oo.o.",
            "oto.o+#o.oto",
            "oto.o+#o.oto",
            "oto.o+#o.oto",
            "otooooooooto",
            "osssssssssso",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "dir_both",
            "...o....o...",
            "..o#o..o#o..",
            "..o#o.o###o.",
            ".oo#oo#####o",
            "o#####oo#oo.",
            ".o###o.o#oo.",
            "oto#o..o#oto",
            "otoo....ooto",
            "otooooooooto",
            "osssssssssso",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "list_white",
            ".oooooooooo.",
            "owwwwwwwwwwo",
            "owwwwwwwKwwo",
            "owwwwwwKKwwo",
            "owKwwwKKwwwo",
            "owKKwKKwwwwo",
            "owwKKKwwwwwo",
            "owwwKwwwwwwo",
            "owwwwwwwwwwo",
            "owttttttwwwo",
            "owwwwwwwwwwo",
            ".oooooooooo.");
        put(
            "list_black",
            ".oooooooooo.",
            "oSSSSSSSSSSo",
            "oSrSSSSSSrSo",
            "oSSrSSSSrSSo",
            "oSSSrSSrSSSo",
            "oSSSSrrSSSSo",
            "oSSSSrrSSSSo",
            "oSSSrSSrSSSo",
            "oSSrSSSSrSSo",
            "oSrSSSSSSrSo",
            "oSSSSSSSSSSo",
            ".oooooooooo.");
        put(
            "craft",
            ".oooooooo...",
            "osssssssso..",
            "osttttttSo..",
            "oSSSSSSSSo..",
            ".ooobBooo...",
            "...obBo.oo..",
            "...obBooggo.",
            "...obBoggggo",
            "...obBoggggo",
            "...obBooggo.",
            "....oo..oo..",
            "............");
        put(
            "energy",
            "......ooo...",
            ".....oyygo..",
            "....oyggo...",
            "...oyggoo...",
            "..oygggggo..",
            "...oogggo...",
            "...oggGo....",
            "..oggGo.....",
            ".ogGGo......",
            ".oGoo.......",
            "..o.........",
            "............");
        put(
            "keep_tool",
            "..ooooo.....",
            ".ossssso....",
            "osoooooso...",
            ".o..oBooso..",
            "...oBooosoo.",
            "..oBoo#####o",
            ".oBo.o#+##-o",
            "oBo..o#+##-o",
            ".o...o#+##-o",
            "......o##-o.",
            ".......o#o..",
            "........o...");
        put(
            "void",
            "....oooo....",
            "..oovvvvoo..",
            ".ovvVVVVvvo.",
            ".ovVVooVVvo.",
            "ovVVooooVVvo",
            "ovVoooooVVvo",
            "ovVVoooooVvo",
            "ovVVooooVVvo",
            ".ovVVooVVvo.",
            ".ovvVVVVvvo.",
            "..oovvvvoo..",
            "....oooo....");
        put(
            "lock",
            "....oooo....",
            "...otttto...",
            "..otooooto..",
            "..oto..oto..",
            "..otooooto..",
            ".oggggggggo.",
            ".ogyyyyyygo.",
            ".ogGGooGGgo.",
            ".ogGGooGGgo.",
            ".ogGGGGGGgo.",
            ".oGGGGGGGGo.",
            "..oooooooo..");
        put(
            "lock_open",
            "......oooo..",
            ".....otttto.",
            "....otooooto",
            "....oto..oto",
            ".ooootooo.o.",
            "oggggggggo..",
            "ogyyyyyygo..",
            "ogGGooGGgo..",
            "ogGGooGGgo..",
            "ogGGGGGGgo..",
            "oGGGGGGGGo..",
            ".oooooooo...");
        put(
            "lock_result",
            "......oo....",
            "...ooouuo...",
            "..otttuUuo..",
            ".otooouUuo..",
            ".otoooouo...",
            "oggggggggo..",
            "ogyyyyyygo..",
            "ogGGooGGgo..",
            "ogGGooGGgo..",
            "ogGGGGGGgo..",
            "oGGGGGGGGo..",
            ".oooooooo...");
        put(
            "lock_empty",
            ".....oooooo.",
            "...ootttttto",
            "..ottttoooto",
            ".otoootoooto",
            ".otoootttto.",
            "oggggggggo..",
            "ogyyyyyygo..",
            "ogGGooGGgo..",
            "ogGGooGGgo..",
            "ogGGGGGGgo..",
            "oGGGGGGGGo..",
            ".oooooooo...");
        put(
            "lock_signal",
            "...oooo.....",
            "..otttto.oo.",
            ".otooootoppo",
            ".oto..otprro",
            ".otooootoRRo",
            "oggggggggoo.",
            "ogyyyyyygo..",
            "ogGGooGGgo..",
            "ogGGooGGgo..",
            "ogGGGGGGgo..",
            "oGGGGGGGGo..",
            ".oooooooo...");
        put(
            "bucket",
            ".oooooooooo.",
            "osssssssssso",
            "otuuuuuuuuto",
            "otUuuuuuuUto",
            ".osttttttSo.",
            ".osttttttSo.",
            ".osttttttSo.",
            "..osttttSo..",
            "..osttttSo..",
            "..ossSSSSo..",
            "...oooooo...",
            "............");
        put(
            "unlock",
            ".oo......oo.",
            "orro....orro",
            "orrro..orrro",
            ".orrroorrro.",
            "..orrrrrro..",
            "...orRRro...",
            "...orRRro...",
            "..orrrrrro..",
            ".orrroorrro.",
            "orrro..orrro",
            "orro....orro",
            ".oo......oo.");
        put(
            "drain",
            ".oooooooooo.",
            "otttttttttto",
            "otuuuuuuuuto",
            "otuuuuuuuuto",
            "otttt##tttto",
            ".oooo##oooo.",
            "...oo##oo...",
            "..o######o..",
            "...o####o...",
            "....o##o....",
            ".....oo.....",
            "............");
        put("plus", "........", "...##...", "...##...", ".######.", ".######.", "...##...", "...##...", "........");
        put("minus", "........", ".######.", ".######.", "........");
        put("equal", "........", ".######.", ".######.", "........", ".######.", ".######.", "........");
        put("zero", "........", "..####..", ".##..##.", ".##..##.", ".##..##.", ".##..##.", "..####..", "........");
        put(
            "arrow_left",
            "..........",
            "....#.....",
            "...##.....",
            "..#######.",
            ".########.",
            "..#######.",
            "...##.....",
            "....#.....",
            "..........");
        put(
            "arrow_right",
            "..........",
            ".....#....",
            ".....##...",
            ".#######..",
            ".########.",
            ".#######..",
            ".....##...",
            ".....#....",
            "..........");
        put(
            "close",
            ".oo......oo.",
            "otto....otto",
            "ottto..ottto",
            ".otttoottto.",
            "..otttttto..",
            "...otttto...",
            "...otttto...",
            "..otttttto..",
            ".otttoottto.",
            "ottto..ottto",
            "otto....otto",
            ".oo......oo.");
        put(
            "check",
            ".........oo.",
            "........okko",
            ".......okkKo",
            ".oo...okkKo.",
            "okko.okkKo..",
            "okkKokkKo...",
            ".okkkkKo....",
            "..okkKo.....",
            "...oKo......",
            "....o.......");
        put(
            "copy",
            ".oooooo.....",
            "osssssso....",
            "osssssso....",
            "ossoooooooo.",
            "ossowwwwwwo.",
            "ossowttttwo.",
            "ossowwwwwwo.",
            "ossowttttwo.",
            ".ooowwwwwwo.",
            "...owttwwwo.",
            "...oooooooo.",
            "............");
        put(
            "warning",
            ".....oo.....",
            "....oggo....",
            "....ogGo....",
            "...oggGGo...",
            "...ogooGo...",
            "..oggoGGGo..",
            "..oggoGGGo..",
            ".ogggGGGGGo.",
            ".ogggoGGGGo.",
            "ogggggGGGGGo",
            "oGGGGGGGGGGo",
            ".oooooooooo.");
        put(
            "cycle",
            "....oooo.o..",
            "..oo####o#o.",
            ".o##oooo##o.",
            ".o#o..o###o.",
            "o#o....ooo..",
            "o#o.......o.",
            ".o.......o#o",
            "..ooo....o#o",
            ".o###o..o#o.",
            ".o##oooo##o.",
            ".o#o####oo..",
            "..o.oooo....");
        put(
            "tree_expand",
            ".ooooooooo.",
            "ossssssssso",
            "osSSSSSSSso",
            "osSSSwSSSso",
            "osSSSwSSSso",
            "osSwwwwwSso",
            "osSSSwSSSso",
            "osSSSwSSSso",
            "osSSSSSSSso",
            "ossssssssso",
            ".ooooooooo.");
        put(
            "tree_collapse",
            ".ooooooooo.",
            "ossssssssso",
            "osSSSSSSSso",
            "osSSSSSSSso",
            "osSSSSSSSso",
            "osSwwwwwSso",
            "osSSSSSSSso",
            "osSSSSSSSso",
            "osSSSSSSSso",
            "ossssssssso",
            ".ooooooooo.");
        put(
            "chart",
            ".........oo.",
            "........o##o",
            "......ooo##o",
            ".....o##o##o",
            "...ooo##o##o",
            "..o##o##o##o",
            "..o##o##o##o",
            "..o##o##o##o",
            "..o##o##o##o",
            ".oooooooooo.",
            "otttttttttto",
            ".oooooooooo.");
        put(
            "search",
            "...oooo.....",
            "..otttto....",
            ".ot+##-to...",
            "ot+####-to..",
            "ot######to..",
            "ot-####-to..",
            ".ot-##-to...",
            "..otttttBo..",
            "...ooooBBbo.",
            ".......oBBbo",
            "........oBbo",
            ".........oo.");
        put(
            "chest",
            ".oooooooooo.",
            "obbbbbbbbbbo",
            "obBBBBBBBBbo",
            "obbbbbbbbbbo",
            "oBBBBggBBBBo",
            "obbbbGgbbbbo",
            "obBBBBBBBBbo",
            "obbbbbbbbbbo",
            "oBBBBBBBBBBo",
            ".oooooooooo.");
        put(
            "link",
            "............",
            "..oooo......",
            ".osssso.....",
            "osoooosooo..",
            "oso..otttto.",
            "oso.ostoooto",
            "osooosto.oto",
            ".osssso..oto",
            "..oootooooto",
            ".....otttto.",
            "......oooo..",
            "............");
        put(
            "unlink",
            "..ooo.......",
            ".ossso......",
            "osoooso.o...",
            "oso.osoopo..",
            "osooosopo...",
            ".ossso.ooo..",
            "..ooo.ottto.",
            "..opootoooto",
            ".opo.otoooto",
            "..o...ottto.",
            ".......ooo..",
            "............");
        put(
            "eye",
            "....oooo....",
            "..oowwwwoo..",
            ".owwwuuwwwo.",
            "owwwuoouwwwo",
            "owwwuoouwwwo",
            ".owwwuuwwwo.",
            "..oowwwwoo..",
            "....oooo....");
        put(
            "place",
            ".....oo.....",
            "....o+#o....",
            "...oo+#oo...",
            "..o+####-o..",
            "...o+##-o...",
            "....o##o....",
            ".oooooooooo.",
            "okkkkkkkkkko",
            "obKkbbbKkbbo",
            "obbbBbbbbBbo",
            "oBbbbbBbbbBo",
            ".oooooooooo.");
        put(
            "drop",
            ".....oo.....",
            "....o+#o....",
            "...oo+#oo...",
            "..o+####-o..",
            "...o+##-o...",
            "....o##o....",
            "....ooooo...",
            "...oyyyyyo..",
            "..oygggggGo.",
            ".oygggggGGo.",
            "oGGGGGGGGo..",
            ".oooooooo...");
        put(
            "order_first",
            "............",
            ".oo..oo..oo.",
            "oggoottootto",
            "oggoottootto",
            ".oo..ooo.oo.",
            "......o#o...",
            ".oooooo##o..",
            "o#########o.",
            ".oooooo##o..",
            "......o#o...",
            ".......o....",
            "............");
        put(
            "order_random",
            "..ooooooo..",
            ".owwwwwwwo.",
            "owwwwwwwwso",
            "owwowwwowso",
            "owwwwwwwwso",
            "owwwwowwwso",
            "owwwwwwwwso",
            "owwowwwowso",
            "owwwwwwwwso",
            ".ossssssso.",
            "..ooooooo..");
        put(
            "at_least",
            ".oo.......",
            "o##oo.....",
            ".oo##oo...",
            "...oo##oo.",
            ".....oo##o",
            "...oo##oo.",
            ".oo##oo...",
            "o##oo.....",
            ".oooooooo.",
            "o########o",
            ".oooooooo.");
        put(
            "at_most",
            ".......oo.",
            ".....oo##o",
            "...oo##oo.",
            ".oo##oo...",
            "o##oo.....",
            ".oo##oo...",
            "...oo##oo.",
            ".....oo##o",
            ".oooooooo.",
            "o########o",
            ".oooooooo.");
        put(
            "pour",
            ".oo.........",
            "ossoo.......",
            "ostssoo.....",
            ".osttsso....",
            "..ostttsoo..",
            "...ostttsuo.",
            "....ossuuuo.",
            ".....ooouo..",
            ".......ouo..",
            ".....oouUuo.",
            "....ouuuuuuo",
            ".....oooooo.");
        put(
            "battery",
            "....oo....",
            "..oottoo..",
            ".otttttto.",
            ".otkkkkto.",
            ".otkkkkto.",
            ".otkyykto.",
            ".otkkkkto.",
            ".otkkkkto.",
            ".otKKKKto.",
            ".otttttto.",
            "..oooooo..");
        put(
            "xp",
            "...oooo...",
            "..okkkko..",
            ".okyykkko.",
            "okywykkkKo",
            "okyykkkkKo",
            "okkkkkkKKo",
            "okkkkkKKKo",
            ".okkKKKKo.",
            "..oKKKKo..",
            "...oooo...");
        put(
            "quest",
            ".ooooooooo.",
            "oBBBBBBBBwo",
            "oBbbbbbbBwo",
            "oBbbbgbbBwo",
            "oBbbgggbBwo",
            "oBbbbgbbBwo",
            "oBbbbbbbBwo",
            "oBbbbbbbBwo",
            "oBBBBBBBBwo",
            ".ooooooooo.");
        put(
            "magnet",
            ".oo....oo.",
            "osso..osso",
            "osso..osso",
            "orro..orro",
            "orro..orro",
            "orro..orro",
            "orrroorrro",
            ".orrrrrRo.",
            "..oRRRRo..",
            "...oooo...");
        put(
            "heart",
            "..ooo..ooo..",
            ".orrro.orRo.",
            "orwrrrorrrRo",
            "orwrrrrrrrRo",
            "orrrrrrrrrRo",
            ".orrrrrrrRo.",
            "..orrrrrRo..",
            "...orrrRo...",
            "....orRo....",
            ".....oo.....");
        put(
            "food",
            ".....ooo....",
            "....obbbo...",
            "...obbbbbo..",
            "..obbbbbbBo.",
            "..obbbbbbBo.",
            "..obbbbbBBo.",
            "...obbBBBo..",
            "...owBBBo...",
            ".oowwooo....",
            "owowo.......",
            "owwo........",
            ".oo.........");
        put(
            "reverse_order",
            "..oo....oo..",
            ".o##o..o--o.",
            "o####o.o--o.",
            ".o##oo.o--o.",
            ".o##o..o--o.",
            ".o##o..o--o.",
            ".o##o..o--o.",
            ".o##o..o--o.",
            ".o##o.oo--o.",
            ".o##o.o----o",
            ".o##o..o--o.",
            "..oo....oo..");
        put(
            "clock",
            "....oooo....",
            "..ooggggoo..",
            ".oggyyyyGGo.",
            ".ogyyyoyyGo.",
            "ogyyyyoyyyGo",
            "ogyyyyooooGo",
            "ogyyyyyyyyGo",
            "ogyyyyyyyyGo",
            ".oGyyyyyyGo.",
            ".oGGyyyyGGo.",
            "..ooGGGGoo..",
            "....oooo....");
        put(
            "fuel",
            ".....o....",
            "....oro...",
            "...orro...",
            "...orgro..",
            "..orggro..",
            ".orrgygro.",
            ".orgyyyro.",
            "orrgyyygro",
            "orggyyygro",
            ".orgyyyro.",
            "..orrrro..",
            "...oooo...");
        put(
            "wand",
            "............",
            "........^...",
            ".......^^^..",
            "......oo^...",
            ".....owwo...",
            "....owwSo...",
            "...oSSoo....",
            "..oSSo......",
            ".oSSo.......",
            "oSSo........",
            ".oo.........",
            "............");
        put(
            "sides_none",
            "...oooooo...",
            "..otttttto..",
            ".otooooooto.",
            "oto....oroto",
            "oto...orooto",
            "oto..oro.oto",
            "oto.oro..oto",
            "otooro...oto",
            "otoro....oto",
            ".otooooooto.",
            "..otttttto..",
            "...oooooo...");
        put(
            "pattern",
            ".ooooooooo.",
            "owwwwwwwwwo",
            "ow#w#w#wwwo",
            "owwwwwwwwwo",
            "ow#w#w#w+wo",
            "owwwwwww+wo",
            "ow#w#w#wwwo",
            "owwwwwwwwwo",
            "owttttttwwo",
            "owwwwwwwwwo",
            ".ooooooooo.");
        put(
            "play",
            ".oo.......",
            "okkoo.....",
            "okkkkoo...",
            "okkkkkkoo.",
            "okkkkkkkko",
            "okkkkkkKKo",
            "okkkkKKoo.",
            "okkKKoo...",
            "oKKoo.....",
            ".oo.......");
        put(
            "pause",
            ".ooo.ooo.",
            "oggo.oggo",
            "oggo.oggo",
            "oggo.oggo",
            "oggo.oggo",
            "oggo.oggo",
            "oGGo.oGGo",
            "oGGo.oGGo",
            ".ooo.ooo.");
        put(
            "stop",
            ".ooooooo.",
            "orrrrrrro",
            "orrrrrrro",
            "orrrrrrro",
            "orrrrrrRo",
            "orrrrrRRo",
            "orrrrRRRo",
            "oRRRRRRRo",
            ".ooooooo.");
        put(
            "trash",
            "....oo....",
            ".ooottooo.",
            "osssssssso",
            ".otttttto.",
            ".otSttSto.",
            ".otSttSto.",
            ".otSttSto.",
            ".otSttSto.",
            ".otSttSto.",
            "..otttto..",
            "...oooo...");
        put("add", "...o...", "..oko..", ".ookoo.", "okkkkko", ".ooKoo.", "..oKo..", "...o...");
        put(
            "flag",
            ".oooooooo..",
            "osgggggggo.",
            "osgyyyggGo.",
            "osggyggGGo.",
            "osgggggGGo.",
            "osGGGGGGGo.",
            "osooooooo..",
            "oso........",
            "oso........",
            "oSo........",
            ".o.........");
        put(
            "sound",
            ".....o......",
            "....oso.*...",
            ".ooosso..*..",
            "ossss*.*..*.",
            "osttso.*..*.",
            "osttso.*..*.",
            "ossss*.*..*.",
            ".ooosso..*..",
            "....oso.*...",
            ".....o......");
        put(
            "sound_off",
            ".....o......",
            "....oso.....",
            ".ooosso.....",
            "ossss*.r...r",
            "osttso..r.r.",
            "osttso...r..",
            "ossss*..r.r.",
            ".ooossor...r",
            "....oso.....",
            ".....o......");
        put(
            "matter",
            ".....oo.....",
            "....orro....",
            "...orppro...",
            "..orppprro..",
            ".orpprrrRro.",
            "orpprrrrRRro",
            ".orprrrRRro.",
            "..orrrRRro..",
            "...orRRro...",
            "....oRRo....",
            ".....oo.....",
            "............");
        put(
            "moon",
            "............",
            "....oooo....",
            "..oowwso....",
            ".owwso......",
            ".owso.......",
            "owwso.......",
            "owwso.......",
            "owwsso....o.",
            ".owwsso..oso",
            ".owwwsssssso",
            "..oowwwwsoo.",
            "....oooooo..");
        put(
            "rain",
            "....oooo....",
            "..oo++++oo..",
            ".o+++##+##o.",
            "o++###--###o",
            "o#########-o",
            ".oooooooooo.",
            "..o..o..o...",
            ".ou.ou.ou...",
            ".u..u..u....",
            "...o..o..o..",
            "..ou.ou.ou..",
            "..u..u..u...");
        put(
            "tier_up",
            "......oo......",
            ".....owwo.....",
            "....oywwyo....",
            "...oyggggGo...",
            "..oyggooggGo..",
            ".oyggo..oggGo.",
            "oyggo.oo.oggGo",
            "ooooooyyoooooo",
            "....oyggGo....",
            "...oyggggGo...",
            "..oyggooGGGo..",
            ".oyggo..oGGGo.",
            "oyggo....oGGGo",
            "ooooo....ooooo");
        put(
            "bolt",
            "...oooooo...",
            ".oossssssoo.",
            "osssssssssso",
            "otttttttttto",
            ".oooogyoooo.",
            "....ogyo....",
            "...ogyyooo..",
            "..ogyyyyyo..",
            "..oooogyo...",
            "....ogyo....",
            "....oyo.....",
            "....oo......");
        put(
            "photon",
            "............",
            ".....^^.....",
            "..^.oooo.^..",
            "...oggggo...",
            "..ogyyyygo..",
            ".^ogyyyyGo^.",
            ".^ogyyygGo^.",
            "..ogyyggGo..",
            "...ogGGGo...",
            "..^.oooo.^..",
            ".....^^.....",
            "............");
        put(
            "rename",
            ".........oo.",
            "........opRo",
            ".......opRRo",
            "......ogyRo.",
            ".....ogyGo..",
            "....ogyGo...",
            "...ogyGo....",
            "..ogyGo.....",
            ".ossGo......",
            ".oSso.......",
            "oSoo........",
            ".o..........");
        put(
            "sort_near",
            "....oooo....",
            "...o####o...",
            "..o#++++#o..",
            ".o#+#gg#+#o.",
            ".o#+gyyg+#o.",
            ".o#+#gg#+#o.",
            "..o#+++-#o..",
            "...o#+-#o...",
            "....o#-o....",
            "....o-o.....",
            ".....o......");
        put(
            "sort_name",
            "..oo........",
            ".o##o.......",
            "o#oo#ooooo..",
            "o####oggggo.",
            "o#oo#ooogo..",
            "o#oo#oogoo..",
            ".o..ooggggo.",
            "......oooo..");
        put(
            "area",
            ".ooo....ooo.",
            "o###o..o###o",
            "o#oo....oo#o",
            "o#o..oo..o#o",
            ".o..oggo..o.",
            "...ogyygo...",
            "...ogyyGo...",
            ".o..ogGo..o.",
            "o#o..oo..o#o",
            "o#oo....oo#o",
            "o###o..o###o",
            ".ooo....ooo.");
        put(
            "beams",
            ".o...o...o..",
            "o#o.o#o.o#o.",
            ".o#oo#oo#o..",
            "..o#o#o#o...",
            ".ooogggooo..",
            "o###gyg###o.",
            ".ooogGgooo..",
            "..o#o#o#o...",
            ".o#oo#oo#o..",
            "o#o.o#o.o#o.",
            ".o...o...o..");
    }

    private SccIcons() {}

    private static void put(String name, String... rows) {
        ART.put(name, rows);
    }

    public static boolean has(String name) {
        return name != null && ART.containsKey(name);
    }

    private static int colour(char c) {
        switch (c) {
            case '#':
                return SccGui.ACCENT;
            case '*':
            case 'p':
                return -30080;
            case '+':
                return -3870977;
            case '-':
                return -13858636;
            case ':':
            case 'n':
                return -9734777;
            case 'B':
                return -9747168;
            case 'G':
                return -4689396;
            case 'K':
                return -14452173;
            case 'R':
                return -8515563;
            case 'S':
                return -10787466;
            case 'U':
                return -14725208;
            case 'V':
                return -8770640;
            case '^':
            case 'y':
                return -1834;
            case 'b':
                return -5736898;
            case 'g':
                return -14802;
            case 'k':
                return -10695830;
            case 'o':
                return -16381682;
            case 'r':
                return -2087893;
            case 's':
                return -2695962;
            case 't':
                return -6774093;
            case 'u':
                return -11887120;
            case 'v':
                return -3118081;
            case 'w':
                return -1;
            default:
                return 0;
        }
    }

    public static void draw(String name, int x, int y, int width, int height) {
        draw(name, x, y, width, height, Look.NORMAL);
    }

    public enum Look {
        NORMAL,
        DIM,
        DISABLED
    }

    private static int grey(int color, float keep, int toward) {
        int result = color & 0xFF000000;
        int light = ((color >> 16 & 0xFF) * 30 + (color >> 8 & 0xFF) * 59 + (color & 0xFF) * 11) / 100;
        for (int shift = 16; shift >= 0; shift -= 8) {
            result |= (int) (light + ((toward >> shift & 0xFF) - light) * keep) << shift;
        }
        return result;
    }

    public static void draw(String name, int x, int y, int width, int height, Look look) {
        String[] rows = ART.get(name);
        if (rows == null || rows.length == 0) {
            return;
        }
        int startX = x + (width - rows[0].length()) / 2;
        int startY = y + (height - rows.length) / 2;
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            for (int col = 0; col < line.length(); col++) {
                char pixel = line.charAt(col);
                int color = colour(pixel);
                if (color != 0) {
                    if (look == Look.DISABLED) {
                        if (pixel == 'o') {
                            continue;
                        }
                        color = io.github.miguelsilvaporto.sccport.terminal.client.SccGui.GLYPH_OFF;
                    } else if (look == Look.DIM && pixel != 'o') {
                        color = grey(color, 0.45F, -14011579);
                    }
                    SccGui.rect(startX + col, startY + row, startX + col + 1, startY + row + 1, color);
                }
            }
        }
    }
}
