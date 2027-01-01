package ch.findino.app

import android.content.Context
import org.json.JSONArray
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** An age level: how many differences, how many figures and how big, which changes, help and timer. */
class Age(
    val key: String,
    val name: String,
    val sub: String,
    val n: Int,
    val count: Int,
    val scale: ClosedFloatingPointRange<Double>,
    val ops: List<String>,
    val minR: Double,
    /** No longer used: the automatic hint delay is set in the parents' area ([Store.hintDelay]). */
    val auto: Int,
    /** Hints per picture; [Int.MAX_VALUE] means unlimited. */
    val hints: Int,
    val timer: Boolean,
    val color: Int,
    val dot: Int,
    /** Fips speaks after every find (otherwise only in the story and when playing together). */
    val talk: Boolean,
    val start: String,
) {
    val unlimitedHints get() = hints == Int.MAX_VALUE
}

class Chapter(val pair: String, val world: String, val title: String, val intro: String, val outro: String, val part: Int = 1)

/** A part of the story: its title and the band colours and names of the places it visits. */
class StoryPart(val title: String, val teaser: String)

/** One difference: where it is, how big the circle that counts as a hit, and what changed. */
class Diff(
    val x: Double, val y: Double, val r: Double, val op: String, val t: String?, val text: String? = null,
    /** For changes too big or too scattered for one circle: points spread over the changed places. */
    val spots: List<Pair<Double, Double>> = emptyList(),
) {
    /** How well a tap at [px], [py] fits, from 0 (spot on) upwards; null is a miss. The edge of a change is a little forgiving. A small difference in front of a big one wins. */
    fun fit(px: Double, py: Double): Double? {
        if (spots.isEmpty()) return (hypot(x - px, y - py) / r).takeIf { it < 1.25 }
        val near = spots.minOf { hypot(it.first - px, it.second - py) }
        return (0.6 + 0.4 * near / SPOT).takeIf { near < SPOT }
    }

    private companion object {
        /** Reach of one spot, in scene units (the pictures are 400 wide). */
        const val SPOT = 14.0
    }
}

/** A painted pair of pictures from assets/levels. */
class PairLevel(val id: String, val name: String, val w: Int, val h: Int, val a: String, val b: String, val ages: List<String>, val diffs: List<Diff>) {
    val easy get() = ages.any { it == "mini" || it == "kids" }
    val hard get() = ages.any { it == "pro" || it == "expert" || it == "profi" }
}

/** A level to play: either generated figures on both sides ([left], [right]) or a painted [pair]. */
class Level(
    val objs: List<Obj>,
    val left: List<Obj>,
    val right: List<Obj>,
    val diffs: List<Diff>,
    val pair: PairLevel? = null,
) {
    /** Height of the pictures in scene units; they are always 400 wide. */
    val height: Double get() = if (pair != null) pair.h * 400.0 / pair.w else 300.0
}

val WORDS = listOf("null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf")

fun String.cap() = replaceFirstChar { it.uppercaseChar() }

object Rules {
    val AGES = listOf(
        Age("kids", "Leicht", "Gut sichtbare Unterschiede", 5, 10, 1.05..1.4, listOf("remove", "color", "flip", "size", "detail"), 26.0, 20, Int.MAX_VALUE, false, rgb("#2fae62"), 14, true,
            "Findest du alle Unterschiede?"),
        Age("pro", "Knifflig", "Mehr und kleinere Unterschiede, mit Stoppuhr", 10, 20, 0.66..0.98, listOf("colorSubtle", "detail", "size", "rotate", "remove", "flip"), 18.0, 0, 2, true, rgb("#8b5cf6"), 9, false,
            "Viele knifflige Unterschiede. Die Zeit läuft!"),
    )

    fun age(key: String): Age = AGES.firstOrNull { it.key == key } ?: AGES[0]

    /** Every painted picture brings its own level: the easy ones play «Leicht», the hard ones «Knifflig». */
    fun pairAge(p: PairLevel): Age = if (p.easy) AGES[0] else AGES[1]

    val PARTS = listOf(
        StoryPart("Fips und die Zauberkamera", "Wer verzaubert nur Fips' Fotos?"),
        StoryPart("Fips im Wolkenland", "Wer bringt das Wolkenland durcheinander?"),
        StoryPart("Fips und der kleine Stern", "Wer hilft dem kleinen Stern nach Hause?"),
        StoryPart("Fips und die goldene Glocke", "Wer hat die Winterglocke mitgenommen?"),
        StoryPart("Fips und die verlorenen Briefe", "Wo sind die Einladungen zum Stadtfest?"),
        StoryPart("Fips und der kleine Drache", "Wer findet das verlorene Drachenfeuer?"),
        StoryPart("Fips und das Dino-Ei", "Wem gehört das Ei im Nest?"),
        StoryPart("Fips und die zerrissene Schatzkarte", "Wer hat die Karte zerrissen?"),
        StoryPart("Fips und der fliegende Zauberhut", "Wer versteckt sich unter dem Hut?"),
        StoryPart("Fips und die goldene Pfeife", "Wer hat die Pfeife der kleinen Lok?"),
        StoryPart("Fips im Riesengarten", "Wie wird der winzige Fips wieder gross?"),
    )

    /** The place names and colours of the story map. */
    val PLACES = mapOf(
        "farm" to ("Bauernhof" to rgb("#2fae62")), "sea" to ("Unterwasser" to rgb("#1e8fd0")), "space" to ("Weltraum" to rgb("#6d4bd8")),
        "clouds" to ("Wolkenland" to rgb("#5aa9e6")), "jungle" to ("Dschungel" to rgb("#2e8b57")), "alps" to ("Alpen" to rgb("#c0392b")),
        "winter" to ("Winterwelt" to rgb("#3f86b8")), "city" to ("Stadt" to rgb("#c2570c")),
        "castle" to ("Märchenland" to rgb("#a03a8f")), "dino" to ("Dinoland" to rgb("#5c7a1f")),
        "pirates" to ("Pirateninsel" to rgb("#0f7c80")), "circus" to ("Zirkus" to rgb("#c2316b")), "train" to ("Eisenbahn" to rgb("#8a4b1f")),
        "garden" to ("Riesengarten" to rgb("#3f7d20")),
    )

    /** Painted pictures by world, from the id prefix (hof/alp = Bauernhof & Alpen, meer = Meer, all = Weltraum, dsch = Dschungel, wolk = Wolkenland, stern = Sternenhimmel, winter = Winterwelt, stadt = Stadt, burg = Märchenland, dino = Dinoland, pirat = Pirateninsel, zirk = Zirkus, zug = Eisenbahn, gart = Riesengarten). */
    fun pairWorld(id: String) = when {
        id.startsWith("meer") -> "Meer"
        id.startsWith("dsch") -> "Dschungel"
        id.startsWith("all") -> "Weltraum"
        id.startsWith("wolk") -> "Wolkenland"
        id.startsWith("stern") -> "Sternenhimmel"
        id.startsWith("winter") -> "Winterwelt"
        id.startsWith("stadt") -> "Stadt"
        id.startsWith("burg") -> "Märchenland"
        id.startsWith("dino") -> "Dinoland"
        id.startsWith("pirat") -> "Pirateninsel"
        id.startsWith("zirk") -> "Zirkus"
        id.startsWith("zug") -> "Eisenbahn"
        id.startsWith("gart") -> "Riesengarten"
        else -> "Bauernhof & Alpen"
    }

    /** true: every story can be started at any time. false: a story opens when the one before is finished. */
    const val FREE_STORIES = true

    /** Index of the first and last chapter of [part]. */
    fun partRange(part: Int): IntRange = STORY.indexOfFirst { it.part == part }..STORY.indexOfLast { it.part == part }

    /** The chapter's number within its part, from 1. */
    fun chapterNo(i: Int) = i - partRange(STORY[i].part).first + 1

    fun lastOfPart(i: Int) = STORY.getOrNull(i + 1)?.part != STORY[i].part

    val STORY = listOf(
        Chapter("k1", "farm", "Die Zauberkamera",
            "Fips hat eine Zauberkamera. Sie macht immer zwei Fotos auf einmal. Doch auf dem zweiten Foto ist etwas anders! Wer war das bloss?",
            "Da kichert etwas! Eine kleine Wolke saust davon. Das ist Wusel, der Wolkenwicht. Wusel hat die Fotos verzaubert."),
        Chapter("hof1", "farm", "Auf dem Bauernhof",
            "Wusel ist zum Bauernhof geflogen. Schnell hinterher! Auch auf diesem Foto hat Wusel gezaubert.",
            "Wusel kitzelt ein Huhn an der Nase. Dann fliegt Wusel weiter, über die Hügel."),
        Chapter("k2", "farm", "Am Abend",
            "Bald geht die Sonne unter. Fips sieht Wusel hinter der Scheune. Was hat Wusel diesmal verändert?",
            "Platsch! Wusel springt in den Bach und schwimmt bis zum Meer. Fips setzt seine Taucherbrille auf."),
        Chapter("meer1", "sea", "Unter Wasser",
            "Unter Wasser ist alles blau und still. Aber auch hier hat Wusel gezaubert.",
            "Ein freundlicher Fisch blubbert: Wusel ist dort entlang geschwommen!"),
        Chapter("k3", "sea", "Bei den Krabben",
            "Die Krabben sind ganz aufgeregt. Wusel hat bei ihnen allerlei durcheinandergebracht.",
            "Die Krabben klappern fröhlich mit ihren Scheren. Danke, Fips!"),
        Chapter("k4", "sea", "Die grosse Blase",
            "Wusel versteckt sich in einer Luftblase. Die Blase steigt nach oben, immer höher.",
            "Die Blase fliegt bis zu den Sternen! Fips steigt in eine Rakete. Drei, zwei, eins, los!"),
        Chapter("all1", "space", "Im Weltraum",
            "Im Weltraum funkeln tausend Sterne. Wo ist Wusel nur?",
            "Ein Komet saust vorbei und ruft: Ich habe Wusel gesehen, beim Mond!"),
        Chapter("k5", "space", "Das Marsmännchen",
            "Ein kleines Marsmännchen winkt Fips zu. Auch hier war Wusel schon.",
            "Das Marsmännchen zeigt zum Mond. Dort versteckt sich Wusel!"),
        Chapter("k6", "space", "Hinter dem Mond",
            "Da ist Wusel, hinter dem Mond! Findest du die letzten Unterschiede?",
            "Wusel schaut ganz traurig. Wusel wollte gar nicht frech sein. Wusel war nur allein und wollte mitspielen. Jetzt sind Fips und Wusel Freunde. Und du bekommst einen ganz besonderen Sticker!"),
        // Teil 2: Fips im Wolkenland
        Chapter("wolk1", "clouds", "Die Einladung",
            "Wusel hat Fips eingeladen: Komm mich im Wolkenland besuchen! Fips fliegt mit einem Ballon hinauf. Doch im Wolkenland ist alles durcheinander!",
            "Eine kleine Regenwolke schluchzt: Brummel, der Sturmwicht, war hier! Er hat die Wolkenbilder verzaubert und ist zum Regenbogen gesaust.", 2),
        Chapter("wolk2", "clouds", "Am Regenbogen",
            "Der Regenbogen leuchtet in allen Farben. Aber Brummel hat auch hier gezaubert.",
            "Am Regenbogen liegt eine graue Wolkenfeder. Brummel ist hinunter in den Dschungel geflogen. Fips und Wusel rutschen den Regenbogen hinab!", 2),
        Chapter("dsch11", "jungle", "Bei den Papageien",
            "Fips und Wusel landen mitten im Dschungel. Die Papageien kreischen: Hier hat jemand gezaubert!",
            "Ein Papagei flattert aufgeregt: Eine graue Wolke ist zum Fluss geflogen. Dort regnet es schon!", 2),
        Chapter("dsch17", "jungle", "Im Regen",
            "Platsch, platsch! Brummel lässt es im Dschungel regnen. Fips hält ein grosses Blatt als Schirm. Was ist hier anders?",
            "Der Regen hört auf. Ein kleiner Elefant trompetet: Die Wolke ist den Fluss hinaufgeflogen!", 2),
        Chapter("dsch15", "jungle", "Die Flusspferde",
            "Die Flusspferde baden im Fluss. Brummel hat ihnen einen Streich gespielt.",
            "Das Flusspferd-Baby gähnt: Die graue Wolke wollte zu den hohen Bergen. Dort ist es kalt!", 2),
        Chapter("alp17", "alps", "Schnee im Sommer",
            "In den Bergen schneit es mitten im Sommer! Das war bestimmt Brummel. Fips baut schnell einen Schneemann.",
            "Ein Hase mit rotem Schal zeigt zum Bergsee. Dort sitzt eine graue Wolke ganz allein auf einem Stein.", 2),
        Chapter("alp19", "alps", "Am Bergsee",
            "Am Bergsee ist es still. Brummel sitzt auf einem Stein und schaut traurig ins Wasser. Als er Fips sieht, zaubert er schnell noch einmal.",
            "Brummel brummt: Lasst mich in Ruhe! Dann saust er hinauf, zurück ins Wolkenland. Schnell hinterher!", 2),
        Chapter("wolk3", "clouds", "Das Wolkenschloss",
            "Brummel hat sich im Wolkenschloss versteckt. Hier ist alles weich und flauschig, aber auch hier hat er gezaubert.",
            "Hinter einem Wolkenkissen sitzt Brummel und weint. Er schnieft: Alle feiern heute das Wolkenfest, nur mich hat niemand eingeladen.", 2),
        Chapter("wolk4", "clouds", "Das Wolkenfest",
            "Wusel nimmt Brummel an der Hand: Natürlich darfst du mitfeiern! Doch vor lauter Aufregung zaubert Brummel ein letztes Mal. Findest du die Unterschiede?",
            "Brummel strahlt. Er zaubert keine Streiche mehr, sondern lustige Wolkenfiguren für alle. Fips, Wusel und Brummel feiern zusammen bis zum Abend. Und du bekommst einen ganz besonderen Sticker!", 2),
        Chapter("stern1", "farm", "Ein Stern fällt",
            "Mitten in der Nacht saust etwas Helles vom Himmel und plumpst in den Heuhaufen. Es ist Funkel, ein kleiner Stern. Er weint: Ich habe meinen Glanz verloren und finde nicht mehr nach Hause! Findest du die Unterschiede?",
            "Fips hat eine Idee: Funkels Glanz ist bestimmt ins Meer gefallen. Wusel nimmt Funkel huckepack, und los geht es zum Leuchtturm.", 3),
        Chapter("meer11", "sea", "Am Leuchtturm",
            "Am Leuchtturm glitzert etwas im Wasser. Ist das Funkels Glanz? Doch auf dem Bild ist einiges anders. Findest du die Unterschiede?",
            "Tatsächlich, ein Stück Sternenglanz! Funkel leuchtet schon ein kleines bisschen. Der Leuchtturmwärter zeigt zum Strand: Dort glitzert noch mehr.", 3),
        Chapter("meer19", "sea", "Strand bei Nacht",
            "Am Strand ist es dunkel, nur die Wellen rauschen. Fips sucht mit seiner Lupe nach dem nächsten Glitzern.",
            "Unter einer Muschel liegt das zweite Stück Glanz. Funkel leuchtet schon heller. Da springt ein Delfin aus dem Wasser: Ich weiss, wo das letzte Stück ist!", 3),
        Chapter("meer13", "sea", "Bei den Delfinen",
            "Die Delfine spielen mit dem letzten Stück Glanz wie mit einem Ball. Fips muss ganz genau hinschauen.",
            "Die Delfine geben Funkel sein letztes Stück zurück. Jetzt leuchtet er wieder hell! Doch wie kommt er zurück in den Himmel? Mit einer Rakete!", 3),
        Chapter("all6", "space", "Raketenstart",
            "Drei, zwei, eins! Fips, Wusel und Funkel steigen in die Rakete. Bevor es losgeht, schau genau hin.",
            "Die Rakete saust hinauf, höher als alle Wolken. Brummel winkt von unten und ruft: Gute Reise!", 3),
        Chapter("all15", "space", "In der Sternwarte",
            "Unterwegs halten sie an einer Sternwarte. Dort kennt man alle Sterne. Wo wohnt Funkel nur?",
            "Die Sternenforscherin schaut durch ihr Fernrohr: Da ist eine leere Stelle am Himmel, gleich hinter dem Saturn!", 3),
        Chapter("all21", "space", "Auf dem Saturnring",
            "Auf dem Saturnring kann man rutschen wie auf einer Eisbahn. Fips rutscht an lauter bunten Steinen vorbei.",
            "Am Ende des Rings funkelt eine grosse Wiese aus Sternenstaub. Funkel jubelt: Da ist mein Zuhause!", 3),
        Chapter("stern2", "space", "Die Sternenwiese",
            "Auf der Sternenwiese spielen viele kleine Sterne. Funkels Familie sucht ihn schon überall. Findest du die Unterschiede?",
            "Funkel fliegt seiner Mama in die Arme, und alle Sterne leuchten vor Freude. Zum Dank feiern sie mit Fips und Wusel ein Sternenfest.", 3),
        Chapter("stern3", "farm", "Ein Fest unter Sternen",
            "Zurück auf dem Bauernhof feiern alle unter dem Sternenhimmel. Funkel blinkt von oben herab. Schau ein letztes Mal genau hin!",
            "Jede Nacht blinkt Funkel jetzt zu Fips herunter. Wenn du in den Himmel schaust, siehst du ihn vielleicht auch. Dafür bekommst du einen ganz besonderen Sticker!", 3),
        // Teil 4: Fips und die goldene Glocke
        Chapter("winter1", "winter", "Der erste Schnee",
            "Über Nacht hat es geschneit! Heute Abend ist das grosse Winterfest. Doch die goldene Winterglocke ist verschwunden. Und wo Zauberschnee liegt, sieht plötzlich etwas anders aus. Findest du die Unterschiede?",
            "Im Schnee entdeckt Fips winzige Fussspuren. Sie führen zur Schneeburg. Komm, Wusel, wir gehen auf Spurensuche!", 4),
        Chapter("winter2", "winter", "Die Schneeballschlacht",
            "Bei der Schneeburg fliegen die Schneebälle. Auch hier liegt Zauberschnee. Schau genau hin!",
            "Der Hase in der Burg ruft: Ich habe etwas bimmeln gehört! Es kam vom zugefrorenen See.", 4),
        Chapter("winter3", "winter", "Auf dem Eis",
            "Auf dem See laufen alle Schlittschuh. Fips rutscht aus und landet auf dem Popo. Was hat der Zauberschnee hier verändert?",
            "Unter der Bank liegt ein goldener Faden. Der ist von der Glocke! Die kleinen Spuren führen weiter, den Berg hinauf.", 4),
        Chapter("winter9", "winter", "Auf der Skipiste",
            "Hui, auf der Skipiste geht es schnell bergab! Fips hält seine Mütze fest. Findest du die Unterschiede?",
            "Der Bär sagt: Hier ist ein kleiner Schlitten vorbeigefahren, und darauf hat etwas geglänzt. Er fuhr zum Iglu!", 4),
        Chapter("winter8", "winter", "Beim Iglu",
            "Am Himmel tanzen bunte Lichter. Der Pinguin winkt vor seinem Iglu. Was ist hier anders?",
            "Der Pinguin flüstert: Heute Nacht habe ich ein feines Piepsen gehört. Es kam aus dem dunklen Wald.", 4),
        Chapter("winter7", "winter", "Im Winterwald",
            "Im Winterwald ist es ganz still. Nur der Schnee knirscht unter Fips' Füssen. Schau dich gut um!",
            "Bimmel, bimmel! Unter einer Wurzel liegt die goldene Glocke. Und darin schläft eine kleine Mäusefamilie! Der Wind hat ihr Haus umgeweht, und in der Glocke war es schön warm.", 4),
        Chapter("winter11", "winter", "Die Wichtelwerkstatt",
            "Die Mäuse brauchen ein neues Haus! Die Wichtel helfen sofort. Sie sägen, hämmern und malen. Findest du die Unterschiede in der Werkstatt?",
            "Fertig! Das neue Mäusehaus hat ein rotes Dach, einen kleinen Ofen und fünf weiche Bettchen. Die Mäuse hüpfen vor Freude.", 4),
        Chapter("winter4", "winter", "Auf dem Weihnachtsmarkt",
            "Auf dem Weihnachtsmarkt duftet es nach Lebkuchen. Hier soll das Mäusehaus stehen. Aber zuerst: Was hat der Zauberschnee verändert?",
            "Die Mäuse ziehen ein und geben Fips die Glocke zurück. Entschuldigung, piepsen sie, wir hätten fragen sollen. Jetzt aber schnell zum Winterfest!", 4),
        Chapter("winter12", "winter", "Das Winterfest",
            "Am Lagerfeuer warten schon alle. Fips hängt die goldene Glocke auf. Findest du die letzten Unterschiede?",
            "Bim, bam, bum! Die Glocke klingt durch die Nacht, und der Zauberschnee glitzert noch einmal auf. Alle singen, und die Mäuse singen am lautesten. Und du bekommst einen ganz besonderen Sticker!", 4),
        // Teil 5: Fips und die verlorenen Briefe
        Chapter("stadt1", "city", "Auf dem Markt",
            "Auf dem Marktplatz sitzt Paula, die Brieftaube, und ist ganz aufgeregt. Der Wind hat ihre Einladungen zum Stadtfest weggeweht! Sie sind mit Zaubertinte geschrieben. Wo ein Brief liegt, sieht etwas anders aus. Findest du die Unterschiede?",
            "Unter dem Gemüsestand liegt der erste Brief! Er ist für den Schaffner am Bahnhof. Fips und Wusel bringen ihn hin.", 5),
        Chapter("stadt4", "city", "Am Bahnhof",
            "Tut tut! Am Bahnhof steht der grüne Zug. Irgendwo hier muss noch ein Brief sein. Schau genau hin!",
            "Der Brief klebt am Fenster der Lokomotive. Der Schaffner freut sich über seine Einladung und sagt: Ein Brief ist zur Bäckerei geflogen!", 5),
        Chapter("stadt5", "city", "In der Bäckerei",
            "In der Bäckerei duftet es nach frischem Brot. Wusel möchte am liebsten alles probieren. Was hat die Zaubertinte hier verändert?",
            "Der Brief steckt zwischen zwei Broten. Der Bäcker lacht: Ich backe für das Fest einen riesigen Kuchen!", 5),
        Chapter("stadt8", "city", "In der Bibliothek",
            "Psst! In der Bibliothek muss man leise sein. Fips schleicht auf Zehenspitzen. Findest du die Unterschiede?",
            "In einem dicken Buch steckt der nächste Brief, wie ein Lesezeichen. Er ist für den Ritter im Museum.", 5),
        Chapter("stadt6", "city", "Im Museum",
            "Im Museum steht ein riesiger Dinosaurier. Zum Glück ist er nur aus Knochen. Was ist hier anders?",
            "Klapper, klapper! In der Ritterrüstung sitzt eine kleine Maus und winkt mit dem Brief. Sie kommt auch zum Fest.", 5),
        Chapter("stadt3", "city", "Bei der Feuerwehr",
            "Bei der Feuerwehr glänzt das rote Auto. Alle sind bereit für den nächsten Einsatz. Findest du die Unterschiede?",
            "Ein Brief hängt ganz oben auf der Leiter. Der Feuerwehrbär holt ihn herunter. Da fallen die ersten Regentropfen.", 5),
        Chapter("stadt11", "city", "Im Regen",
            "Platsch! Jetzt regnet es in der ganzen Stadt. Schnell, die Briefe dürfen nicht nass werden! Was ist hier anders?",
            "Der Brief schwimmt in der Pfütze. Wusel pustet ihn trocken. Nur ein Brief fehlt noch, und den hat der Wind auf die Dächer getragen.", 5),
        Chapter("stadt9", "city", "Über den Dächern",
            "Hier oben sieht man die ganze Stadt. Der Regen ist vorbei, und der Mond geht auf. Wo ist der letzte Brief?",
            "Der letzte Brief liegt im Storchennest! Paula liest, was darauf steht: Für Fips und Wusel. Ihr seid auch eingeladen!", 5),
        Chapter("stadt12", "city", "Das Stadtfest",
            "Alle sind zum Stadtfest gekommen. Die Bärenband spielt, und das Riesenrad dreht sich. Findest du die letzten Unterschiede?",
            "Paula fliegt eine Runde über den Platz und ruft: Danke, Fips! Danke, Wusel! Dann tanzen alle bis spät in die Nacht. Und du bekommst einen ganz besonderen Sticker!", 5),
        // Teil 6: Fips und der kleine Drache
        Chapter("burg1", "castle", "Die Märchenburg",
            "Fips und Wusel besuchen das Märchenland. Vor der Burg steht eine grosse Truhe. Da macht es plötzlich: Hatschi! Und schon ist etwas anders. Findest du die Unterschiede?",
            "Hatschi, macht es wieder! Das kommt aus der Höhle am Waldrand. Fips und Wusel schleichen hin.", 6),
        Chapter("burg2", "castle", "In der Höhle",
            "In der Höhle sitzt Fauch, ein kleiner grüner Drache. Er hat Schnupfen, und bei jedem Niesen zaubert er aus Versehen. Was hat er hier verändert?",
            "Fauch schnieft: Ich habe mein Feuer verloren! Ohne Feuer kann ich am Drachenfest die Kerzen nicht anzünden. Fips sagt: Wir helfen dir!", 6),
        Chapter("burg4", "castle", "Im Zauberwald",
            "Im Zauberwald wohnt ein Einhorn. Vielleicht weiss es, wer helfen kann. Hatschi! Findest du die Unterschiede?",
            "Das Einhorn flüstert: Geht zum Zauberer Dachs. Er kennt für alles ein Rezept.", 6),
        Chapter("burg5", "castle", "Beim Zauberer",
            "Im Kessel blubbert es grün. Der Zauberer Dachs blättert in seinem Buch. Hatschi! Was ist jetzt anders?",
            "Der Dachs liest vor: Für Drachenfeuer braucht es eine heisse Suppe, eine goldene Kugel und ein lautes Lachen.", 6),
        Chapter("burg7", "castle", "In der Burgküche",
            "In der Burgküche kocht die Gans gerade Suppe. Es duftet herrlich! Findest du die Unterschiede?",
            "Fauch schlürft einen ganzen Topf heisse Suppe leer. Aus seiner Nase kommt schon ein kleines Rauchwölkchen.", 6),
        Chapter("burg8", "castle", "Am Froschteich",
            "Am Teich sitzt der Froschkönig mit seiner Krone. Er hat eine goldene Kugel. Was ist hier anders?",
            "Der Froschkönig gibt dem Drachen die goldene Kugel. Sie ist ganz warm und wärmt ihm den Bauch.", 6),
        Chapter("burg9", "castle", "Beim Riesen",
            "Jetzt fehlt nur noch ein lautes Lachen. Und wer lacht am lautesten? Der Riese! Findest du die Unterschiede?",
            "Wusel kitzelt den Riesen am Ohr. Hahaha! Er lacht so laut, dass die Äpfel vom Baum fallen. Da muss auch Fauch lachen.", 6),
        Chapter("burg11", "castle", "Auf dem hohen Turm",
            "Fauch fliegt auf den höchsten Turm und holt tief Luft. Schafft er es? Hatschi! Findest du die Unterschiede?",
            "Fauch macht den Mund auf, und da kommt eine kleine, goldene Flamme! Alle klatschen und jubeln.", 6),
        Chapter("burg12", "castle", "Das Drachenfest",
            "Heute ist das grosse Drachenfest. Fauch zündet alle Kerzen auf der Torte an. Findest du die letzten Unterschiede?",
            "Fauch strahlt: Ohne euch hätte ich es nie geschafft! Alle essen Torte, und niemand muss mehr niesen. Und du bekommst einen ganz besonderen Sticker!", 6),
        // Teil 7: Fips und das Dino-Ei
        Chapter("dino1", "dino", "Das Dino-Tal",
            "Hinter einem Wasserfall entdecken Fips und Wusel ein geheimes Tal. Hier leben noch Dinosaurier! Und da liegt ein Ei ganz allein im Nest. Findest du die Unterschiede?",
            "Das Ei wackelt! Fips sagt: Wir müssen seine Mama finden, bevor es schlüpft.", 7),
        Chapter("dino3", "dino", "Im Forscherlager",
            "Im Forscherlager hängt eine Karte vom ganzen Tal. Aber irgendjemand hat hier Unordnung gemacht. Was ist anders?",
            "Auf der Karte ist ein Nest eingezeichnet, weit hinten beim Vulkan. Wusel trägt das Ei ganz vorsichtig.", 7),
        Chapter("dino4", "dino", "Am Wasserloch",
            "Am Wasserloch trinken die Dinosaurier. Vielleicht kennt jemand das Ei. Findest du die Unterschiede?",
            "Der Dino mit den drei Hörnern schüttelt den Kopf: Mein Ei ist das nicht. Fragt doch die Langhälse!", 7),
        Chapter("dino5", "dino", "Der Dino-Spielplatz",
            "Auf dem Spielplatz rutschen die kleinen Dinos den langen Hals hinunter. Hui! Was hat sich hier verändert?",
            "Der Langhals schaut über alle Bäume und sagt: Eine Dino-Mama sucht etwas, dort drüben im Farnwald!", 7),
        Chapter("dino9", "dino", "Im Farnwald",
            "Im Farnwald ist es schon dunkel. Die Pilze leuchten, und irgendwo knackt es. Findest du die Unterschiede?",
            "Knack! Das war das Ei. Ein kleiner Riss ist schon zu sehen. Jetzt aber schnell!", 7),
        Chapter("dino6", "dino", "In der Höhle",
            "Fips und Wusel ruhen sich in einer Höhle aus. An der Wand sind alte Bilder. Was ist hier anders?",
            "Ein Bild an der Wand zeigt eine Dino-Mama mit einem Nest am Vulkan. Dort müssen sie hin!", 7),
        Chapter("dino7", "dino", "Am Vulkan",
            "Der Vulkan brummt leise, aber er schläft nur. Hier muss das Nest sein. Findest du die Unterschiede?",
            "Da kommt die Dino-Mama gelaufen! Sie hat ihr Ei überall gesucht. Der Wind hatte es fortgerollt.", 7),
        Chapter("dino2", "dino", "Das Baby schlüpft",
            "Knack, knack, knack! Das Ei geht auf, und ein kleiner Kopf schaut heraus. Findest du die Unterschiede?",
            "Das Dino-Baby sagt sein erstes Wort: Fips! Alle lachen, und die Mama gibt Fips einen dicken Kuss.", 7),
        Chapter("dino12", "dino", "Das Geburtstagsfest",
            "Heute hat das Dino-Baby Geburtstag, seinen allerersten! Findest du die letzten Unterschiede?",
            "Das Dino-Baby pustet die Kerze aus, und alle singen dazu. Fips und Wusel dürfen immer wiederkommen. Und du bekommst einen ganz besonderen Sticker!", 7),
        // Teil 8: Fips und die zerrissene Schatzkarte
        Chapter("pirat1", "pirates", "Im Piratenhafen",
            "Im Hafen liegt ein grosses Holzschiff. Kapitän Brumm, der Bär, ist ganz verzweifelt: Jemand hat meine Schatzkarte zerrissen! Findest du die Unterschiede?",
            "Am Steg klebt ein Stück der Karte! Kapitän Brumm ruft: Alle Mann an Bord, wir suchen den Rest!", 8),
        Chapter("pirat2", "pirates", "Leinen los!",
            "Das Schiff schaukelt auf den Wellen. Wusel pustet ins Segel, und los geht die Fahrt! Was ist hier anders?",
            "Unter dem Steuerrad liegt das zweite Stück. Jetzt sieht man schon eine kleine Insel.", 8),
        Chapter("pirat3", "pirates", "In der Kajüte",
            "In der Kabine steht ein Tisch voller Karten. Hier riecht es nach Meer und nach Keksen. Findest du die Unterschiede?",
            "Fips klebt die Stücke zusammen. Eins fehlt noch, aber der Weg zur Insel ist klar.", 8),
        Chapter("pirat9", "pirates", "Im Sturm",
            "Oh nein, ein Sturm! Die Wellen sind so hoch wie Häuser. Wusel hält die Wolken fest. Was ist hier anders?",
            "Ein freundlicher Wal schiebt das Schiff aus dem Sturm. Puh! Da vorne ist die Insel.", 8),
        Chapter("pirat4", "pirates", "Land in Sicht",
            "Der Sand ist warm, und die Palmen rauschen. Wo geht es zum Schatz? Findest du die Unterschiede?",
            "In einer Flasche steckt das letzte Stück der Karte! Der Weg führt mitten durch den Dschungel.", 8),
        Chapter("pirat5", "pirates", "Im Dschungel",
            "Im Dschungel kichert es aus allen Bäumen. Wer versteckt sich da? Findest du die Unterschiede?",
            "Ein kleiner Affe springt vom Baum. Er sagt leise: Ich habe die Karte zerrissen. Ich wollte doch nur einen Papierflieger basteln.", 8),
        Chapter("pirat7", "pirates", "Die Schatzsuche",
            "Der kleine Affe hilft jetzt mit. Alle graben im Sand, bis es klopft. Findest du die Unterschiede?",
            "Unter dem Sand ist eine Treppe! Sie führt tief hinunter in eine Höhle.", 8),
        Chapter("pirat8", "pirates", "Die Schatzhöhle",
            "In der Höhle glitzert und funkelt es überall. Aber was ist hier anders?",
            "In der Schatztruhe liegt ein Zettel: Der grösste Schatz sind gute Freunde. Kapitän Brumm wischt sich eine Träne ab.", 8),
        Chapter("pirat12", "pirates", "Das Piratenfest",
            "Am Abend feiern alle ein Fest am Strand. Der kleine Affe tanzt am wildesten. Findest du die letzten Unterschiede?",
            "Fips schenkt dem Affen ein ganzes Heft voll Papier. Bald fliegen überall Papierflieger durch die Nacht! Und du bekommst einen ganz besonderen Sticker!", 8),
        // Teil 9: Fips und der fliegende Zauberhut
        Chapter("zirk1", "circus", "Vor dem Zelt",
            "Der Zirkus ist da! Doch Hops, der Zauberhase, lässt die Ohren hängen: Mein Zauberhut ist weggeflogen! Findest du die Unterschiede?",
            "Fips entdeckt Glitzer im Gras. Die Spur führt in das grosse Zelt. Schnell hinterher!", 9),
        Chapter("zirk2", "circus", "In der Manege",
            "In der Manege üben alle für den Abend. Der Bär fährt auf einem Rad. Was ist hier anders?",
            "Da oben! Der Hut saust unter dem Dach entlang. Schon ist er wieder weg.", 9),
        Chapter("zirk3", "circus", "Hinter dem Vorhang",
            "Hinter dem Vorhang hängen bunte Kleider. Versteckt sich der Hut hier? Findest du die Unterschiede?",
            "Unter dem Tisch liegt ein Stück Käse. Seltsam! Wer isst denn im Zirkus Käse?", 9),
        Chapter("zirk5", "circus", "Beim Zuckerstand",
            "Draussen duftet es nach Zuckerwatte und Popcorn. Wusel sieht selbst aus wie Zuckerwatte. Was ist hier anders?",
            "Wusel niest, und alles ist voller Zucker! Auf dem Boden sieht man jetzt ganz kleine Pfoten.", 9),
        Chapter("zirk6", "circus", "Das Karussell",
            "Die kleinen Pfoten führen zum Karussell. Die Pferde drehen sich im Kreis. Findest du die Unterschiede?",
            "Der Hut fährt auf einem Pferd mit! Als Fips winkt, hüpft er schnell davon.", 9),
        Chapter("zirk7", "circus", "Das Riesenrad",
            "Vom Riesenrad aus sieht man den ganzen Platz. Fips hält sich gut fest. Was ist hier anders?",
            "Von ganz oben sieht Fips den Hut. Er sitzt auf dem Dach vom Clownwagen!", 9),
        Chapter("zirk4", "circus", "Beim Clown",
            "Im Wagen wohnt der Clown. Hier ist alles ein bisschen schief. Findest du die Unterschiede?",
            "Fips hebt den Hut hoch. Darunter sitzt eine kleine Maus! Sie sagt leise: Ich möchte auch einmal im Zirkus auftreten.", 9),
        Chapter("zirk9", "circus", "Die Probe",
            "Hops freut sich: Eine Maus mit so viel Mut, die brauche ich! Jetzt üben alle zusammen. Was ist hier anders?",
            "Die Maus springt durch einen Ring, und der Hut fliegt hinterher. Das klappt ja prima!", 9),
        Chapter("zirk12", "circus", "Die Vorstellung",
            "Das Licht geht an, und die Musik spielt. Heute tritt die kleine Maus zum ersten Mal auf! Findest du die letzten Unterschiede?",
            "Alle klatschen und jubeln! Die Maus verbeugt sich, und Hops winkt mit dem Hut. Und du bekommst einen ganz besonderen Sticker!", 9),
        // Teil 10: Fips und die goldene Pfeife
        Chapter("zug1", "train", "Am Bahnhof",
            "Heute fährt Fips mit der kleinen Lok Lotti. Doch Lotti ist traurig: Meine goldene Pfeife ist weg! Findest du die Unterschiede?",
            "Ohne Pfeife kann Lotti nicht Tut machen. Fips steigt ein und sucht mit. Los geht die Fahrt!", 10),
        Chapter("zug2", "train", "In der Lokhalle",
            "In der Halle putzt der Dachs die Loks. Vielleicht hat er die Pfeife gesehen? Was ist hier anders?",
            "Der Dachs schüttelt den Kopf. Aber am Boden liegt eine kleine graue Feder!", 10),
        Chapter("zug3", "train", "Im Speisewagen",
            "Im Speisewagen kocht der Bär eine Suppe. Es duftet fein! Findest du die Unterschiede?",
            "Der Bär sagt: Jemand hat meine Brotkrümel aufgepickt. Wer mag denn Krümel?", 10),
        Chapter("zug4", "train", "Über die Brücke",
            "Lotti fährt über die hohe Brücke. Wusel schaut lieber nicht nach unten. Was ist hier anders?",
            "Horch! Von weit weg hört man ein leises Tut. Das ist Lottis Pfeife!", 10),
        Chapter("zug5", "train", "Am See",
            "Der Zug hält am See. War das Tut hier? Findest du die Unterschiede?",
            "Der Biber zeigt zu den Bergen. Dort ist etwas Goldenes durch die Luft geflogen!", 10),
        Chapter("zug6", "train", "Vor dem Tunnel",
            "Vor dem Tunnel ist es schon dunkel. Lotti macht ihre Lampe an. Was ist hier anders?",
            "Im Tunnel ruft es: Tut, tut, Kuckuck! Fips spitzt die Ohren.", 10),
        Chapter("zug7", "train", "Im Schlafwagen",
            "In der Nacht schlafen alle im Zug. Nur Fips ist noch wach. Findest du die Unterschiede?",
            "Am Fenster sitzt ein kleiner Kuckuck! Doch husch, schon fliegt er zum Berg hinauf.", 10),
        Chapter("zug9", "train", "Auf dem Berg",
            "Oben auf dem Berg hört Fips den Kuckuck. Er hat die goldene Pfeife! Was ist hier anders?",
            "Der Kuckuck kommt aus dem Baum und sagt leise: Ich habe keine Uhr zum Wohnen. Ich wollte nur auch einmal laut rufen.", 10),
        Chapter("zug12", "train", "Das Bahnhofsfest",
            "Lotti hat eine Idee: Der Kuckuck darf in der Bahnhofsuhr wohnen! Alle feiern ein Fest. Findest du die letzten Unterschiede?",
            "Jede Stunde ruft jetzt der Kuckuck, und Lotti macht Tut dazu. Und du bekommst einen ganz besonderen Sticker!", 10),
        // Teil 11: Fips im Riesengarten
        Chapter("gart1", "garden", "Die Zauberblume",
            "Fips schnuppert im Garten an einer Zauberblume. Hoppla! Plötzlich ist er so klein wie ein Käfer! Findest du die Unterschiede?",
            "Das Gras ist jetzt hoch wie ein Wald. Ein kleines grünes Tier ruft: Ich bin Mimi! Nur die blaue Blume macht dich wieder gross!", 11),
        Chapter("gart2", "garden", "Bei den Ameisen",
            "Mimi kommt mit. Die Ameisen haben viel zu tun. Wissen sie, wo die blaue Blume wächst? Was ist hier anders?",
            "Die Ameisen sagen: Fragt die alte Schnecke! Sie kennt jeden Weg im Garten.", 11),
        Chapter("gart3", "garden", "Im Pilzdorf",
            "Die Schnecke wohnt im Pilzdorf. Dort hat es gerade geregnet. Findest du die Unterschiede?",
            "Die Schnecke denkt lange nach. Sehr lange! Dann sagt sie: Die blaue Blume wächst weit hinter dem Teich.", 11),
        Chapter("gart4", "garden", "Am grossen Teich",
            "Für Fips ist der Teich so gross wie ein Meer. Wie kommt er hinüber? Was ist hier anders?",
            "Der Frosch hilft und schiebt das Blatt wie ein Boot. Danke, lieber Frosch!", 11),
        Chapter("gart5", "garden", "Bei den Bienen",
            "Die Bienen laden alle zu sich nach Hause ein. Es duftet nach Honig! Findest du die Unterschiede?",
            "Die Bienen zeigen den Weg: Immer geradeaus! Aber Mimi gähnt und gähnt. Sie ist sehr müde.", 11),
        Chapter("gart7", "garden", "Bei den Glühwürmchen",
            "Es ist Nacht. Mimi hat sich in eine weiche, grüne Hülle gewickelt. Findest du die Unterschiede?",
            "Fips flüstert: Schlaf gut, kleine Raupe. Die Glühwürmchen passen auf dich auf.", 11),
        Chapter("gart8", "garden", "Im Gemüsebeet",
            "Fips entdeckt die blaue Blume! Sie leuchtet hinter dem Gemüsebeet. Was ist hier anders?",
            "Doch die Blume ist viel zu hoch! Fips springt und springt, aber er kommt nicht hinauf.", 11),
        Chapter("gart10", "garden", "Der Schmetterling",
            "Am Morgen geht die Hülle auf. Und wer kommt da heraus? Was ist hier anders?",
            "Die kleine Raupe ist jetzt ein Schmetterling! Sie ruft: Steig auf, Fips! Ich fliege dich zur blauen Blume.", 11),
        Chapter("gart12", "garden", "Das Blütenfest",
            "Oben auf der blauen Blume feiern alle ein Fest. Findest du die letzten Unterschiede?",
            "Fips schnuppert an der Blume und ist wieder gross! Der Schmetterling setzt sich auf seine Nase. Und du bekommst einen ganz besonderen Sticker!", 11),
    )

    val PRAISE = listOf("Super!", "Toll!", "Genau!", "Richtig!", "Gut gesehen!", "Bravo!", "Klasse!")
    val MISS = listOf("Hier ist alles gleich. Schau noch einmal genau!", "Hmm, das sieht auf beiden Bildern gleich aus.", "Knapp daneben. Such weiter!")

    /** The fixed sentences Fips says. Each has an id; a recording in assets/audio is played for it when there is one. */
    val PHRASES: Map<String, String> = buildMap {
        put("start_kids", AGES[0].start)
        put("start_pro", AGES[1].start)
        put("start_any", "Findest du alle Unterschiede?")
        put("hello", "Hallo, ich bin Fips, der Detektiv-Fuchs. Findest du alle Unterschiede?")
        PRAISE.forEachIndexed { i, p -> put("p$i", p) }
        put("op_remove", "Da fehlt etwas!")
        put("op_add", "Da ist etwas dazugekommen!")
        put("op_swap", "Da wurde etwas ausgetauscht!")
        put("op_color", "Die Farbe ist anders!")
        put("op_flip", "Das ist gespiegelt!")
        put("op_size", "Die Grösse ist anders!")
        put("op_rotate", "Das ist gedreht!")
        put("op_detail", "Zähl mal genau nach!")
        put("left_1", "Nur noch einer!")
        for (n in 2..12) put("left_$n", "Noch ${WORDS[n]}.")
        MISS.forEachIndexed { i, m -> put("miss$i", m) }
        put("miss_pen", "Daneben! Drei Sekunden Strafe.")
        put("hint_auto", "Psst! Schau mal hier hin.")
        put("hint", "Hier versteckt sich ein Unterschied.")
        put("win", "Super gemacht! Du hast alle Unterschiede gefunden.")
        put("done", "Geschafft!")
        put("pause", "Fips ist müde und macht jetzt Pause. Morgen gibt es neue Suchbilder!")
        put("seek_go", "Hör gut zu und tippe an, was ich suche!")
        put("seek_miss0", "Das ist es nicht. Schau noch einmal!")
        put("seek_miss1", "Hmm, such weiter!")
        put("seek_hint", "Schau mal, hier!")
        put("seek_win", "Super gemacht! Du hast alles gefunden.")
        put("learn_fr", "Auf Französisch heisst das:")
        put("learn_en", "Auf Englisch heisst das:")
        put("fox_fr", "le renard")
        put("fox_en", "the fox")
        STORY.forEachIndexed { i, c ->
            put("story_i$i", c.intro)
            put("story_o$i", c.outro)
        }
        Figures.ALL.forEach { (k, f) ->
            if (k != "wusel") {
                put("fr_$k", f.fr)
                put("en_$k", f.en)
            }
        }
    }

    fun opKey(op: String) = when {
        op.contains("color", ignoreCase = true) -> "color"
        op.contains("size", ignoreCase = true) || op.contains("big", ignoreCase = true) -> "size"
        else -> op
    }

    // ---------- Painted pairs ----------

    private var pairs: List<PairLevel>? = null

    fun pairs(context: Context): List<PairLevel> {
        pairs?.let { return it }
        val list = try {
            val json = context.assets.open("levels/levels.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val p = arr.getJSONObject(i)
                val k = 400.0 / p.getInt("w")
                val ds = p.getJSONArray("diffs")
                val ages = p.optJSONArray("ages")
                PairLevel(
                    p.getString("id"), p.getString("name"), p.getInt("w"), p.getInt("h"),
                    p.getString("a"), p.getString("b"),
                    if (ages == null) emptyList() else List(ages.length()) { ages.getString(it) },
                    List(ds.length()) {
                        val d = ds.getJSONObject(it)
                        Diff(d.getDouble("x") * k, d.getDouble("y") * k, d.getDouble("r") * k, d.optString("op"), null, d.optString("text").ifEmpty { null },
                            d.optJSONArray("spots")?.let { s -> List(s.length()) { n -> s.getJSONArray(n).let { q -> q.getDouble(0) * k to q.getDouble(1) * k } } } ?: emptyList())
                    },
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
        pairs = list
        return list
    }

    fun buildPair(p: PairLevel) = Level(emptyList(), emptyList(), emptyList(), p.diffs, p)

    // ---------- Generated levels ----------

    /** A new picture: figures scattered over [world] for [age], then some of them changed on one side. */
    fun build(world: World, age: Age, seed: Int): Level {
        val r = seededRandom(seed.toLong() * 7919 + age.key.length * 131 + world.key.length)
        fun <T> pick(a: List<T>): T = a[floor(r() * a.size).toInt()]
        val objs = ArrayList<Obj>()
        val cnt = HashMap<String, Int>()
        var tries = 0
        while (objs.size < age.count && tries < 5000) {
            tries++
            val t = pick(world.types)
            val ty = Figures[t]
            if (ty.max > 0 && (cnt[t] ?: 0) >= ty.max) continue
            val s = (age.scale.start + r() * (age.scale.endInclusive - age.scale.start)) * (if (tries > 2500) 0.75 else 1.0)
            val rad = 22 * s
            val z = world.zone(ty.zone)
            val lo = max(z.first.toDouble(), rad + 2)
            val hi = min(z.last.toDouble(), 300 - rad - 2)
            val x = rad + 4 + r() * (400 - 2 * rad - 8)
            val y = if (lo < hi) lo + r() * (hi - lo) else (lo + hi) / 2
            if (objs.any { hypot(it.x - x, it.y - y) < (it.radius + rad) * 0.9 }) continue
            val h = pick(ty.hues.toList()) + r() * 14 - 7
            val f = ty.mirrorable && r() < 0.5
            val d = ty.details.first + floor(r() * (ty.details.last - ty.details.first + 1)).toInt()
            objs.add(Obj(t, x, y, s, rad, h, ty.sat, ty.light, f, 0.0, d))
            cnt[t] = (cnt[t] ?: 0) + 1
        }
        val idx = objs.indices.toMutableList()
        for (i in idx.size - 1 downTo 1) {
            val j = floor(r() * (i + 1)).toInt()
            val tmp = idx[i]; idx[i] = idx[j]; idx[j] = tmp
        }
        val left = objs.map { it.copy() }
        val right = objs.map { it.copy() }
        val diffs = ArrayList<Diff>()
        for (i in idx) {
            if (diffs.size >= age.n) break
            val o = objs[i]
            val ty = Figures[o.t]
            val ops = age.ops.filter {
                when (it) {
                    "flip" -> ty.mirrorable
                    "detail" -> ty.details.last > ty.details.first
                    "size" -> o.radius >= 20
                    else -> true
                }
            }
            val op = pick(ops)
            val m = (if (r() < 0.5) left else right)[i]
            applyOp(m, o, op, r)
            diffs.add(Diff(o.x, o.y, max(o.radius * 1.1, age.minR), op, o.t))
        }
        return Level(objs, left, right, diffs)
    }

    fun applyOp(m: Obj, o: Obj, op: String, r: () -> Double) {
        val ty = Figures[o.t]
        when (op) {
            "remove" -> m.hide = true
            "color" -> {
                m.h = o.h + 120 + r() * 120; m.sa = max(o.sa, 70.0); m.l = min(max(o.l, 45.0), 62.0)
            }
            "colorSubtle" -> if (o.sa < 45 || o.l > 85) m.l = o.l - 18 else m.h = o.h + (if (r() < 0.5) -1 else 1) * (32 + r() * 14)
            "flip" -> m.f = !o.f
            "size" -> m.s = o.s * (if (r() < 0.5) 1.55 else 0.6)
            "big" -> m.s = o.s * 1.4
            "sizeSubtle" -> m.s = o.s * (if (r() < 0.5) 1.25 else 0.78)
            "rotate" -> m.r = (if (r() < 0.5) -1 else 1) * (25 + r() * 15)
            "detail" -> {
                var d: Int
                do d = ty.details.first + floor(r() * (ty.details.last - ty.details.first + 1)).toInt() while (d == o.d)
                m.d = d
            }
        }
    }

    /** What changed, in a sentence for Fips. */
    /**
     * The id of the recording of a difference's text: "d_" and the FNV-1a hash of the text (tools/fund_saetze.py
     * computes the same), so a changed text simply has no recording until it is recorded again.
     */
    fun diffClip(text: String): String {
        var h = 0x811c9dc5.toInt()
        for (b in text.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toInt() and 0xff)
            h *= 0x01000193
        }
        return "d_" + String.format("%08x", h)
    }

    fun describe(d: Diff): String {
        if (d.text != null) return d.text
        val ty = Figures[d.t ?: return ""]
        val n = ty.de.cap()
        return when (d.op) {
            "remove" -> "$n fehlt auf einem Bild."
            "color", "colorSubtle" -> "$n hat eine andere Farbe."
            "flip" -> if (ty.animal) "$n schaut in die andere Richtung." else "$n ist gespiegelt."
            "size", "sizeSubtle", "big" -> "$n ist auf einem Bild grösser."
            "rotate" -> "$n ist gedreht."
            "detail" -> ty.detailText
            else -> ""
        }
    }
}
