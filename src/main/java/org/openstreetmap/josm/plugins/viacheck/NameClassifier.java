// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Regra única de classificação dos nomes de vias do Brasil (sem dependência do JOSM). */
public final class NameClassifier {

    private static final AbbrevSet ABBREV = AbbrevSet.brazil();

    /** Classes viárias que normalmente deveriam ter nome (para a verificação "sem nome"). */
    private static final Set<String> NAMED_CLASSES = new HashSet<>(Arrays.asList(
            "motorway", "trunk", "primary", "secondary", "tertiary",
            "unclassified", "residential", "living_street", "pedestrian"));

    /** Valores de highway que não são vias reais. */
    private static final Set<String> IGNORED = new HashSet<>(Arrays.asList(
            "proposed", "construction", "platform", "bus_stop", "elevator", "services", "rest_area"));

    /** Nome genérico (sem acentos, minúsculo, sem ponto final). */
    private static final Pattern GENERIC = Pattern.compile(
            "^(rua|avenida|travessa|alameda|estrada|rodovia|via|viela|beco|praca|largo|s/n|sn|nome"
                    + "|desconhecid[ao]|unnamed|unknown|nao identificad[ao]"
                    + "|(rua |via |avenida |travessa )?sem (nome|denominacao)( [0-9]+)?"
                    + "|(rua |via |avenida |travessa )?(sd|s/d)( [0-9]+)?)$");

    /** Nome que parece identificar uma quadra ("Quadra 12", "Qd 5", "Q. 3", "Quadra B"). */
    private static final Pattern QUADRA = Pattern.compile(
            "^(quadra|qd|qda)\\.?\\s*(n[ºo°]?\\s*)?([0-9]+[a-z]?|[a-z])\\b.*|^q\\.?\\s*[0-9]+\\b.*");

    private NameClassifier() {
    }

    public static boolean isIgnored(String highway) {
        return highway == null || IGNORED.contains(highway);
    }

    public static boolean isGeneric(String name) {
        return GENERIC.matcher(fold(name)).matches();
    }

    public static boolean looksLikeQuadra(String name) {
        return QUADRA.matcher(fold(name)).matches();
    }

    /** Minúsculas, sem acentos, espaços normalizados e sem ponto final. */
    private static String fold(String s) {
        String t = Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        t = t.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        while (t.endsWith(".")) {
            t = t.substring(0, t.length() - 1).trim();
        }
        return t;
    }

    /** Primeiro problema (pela prioridade de {@link ViaKind}) ou {@code null} se a via está OK. */
    public static NameVerdict classify(String highway, String name, String alt, String official,
                                       String loc, boolean noname) {
        List<NameVerdict> all = classifyAll(highway, name, alt, official, loc, noname);
        return all.isEmpty() ? null : all.get(0);
    }

    /** Todos os problemas aplicáveis, na ordem de prioridade. Lista vazia se a via está OK ou deve ser ignorada. */
    public static List<NameVerdict> classifyAll(String highway, String name, String alt, String official,
                                                String loc, boolean noname) {
        return classifyAll(highway, name, alt, official, loc, null, null, noname);
    }

    /** Como a anterior, incluindo as tags ref e name:pt (verificações de rodovia e de tags repetidas). */
    public static List<NameVerdict> classifyAll(String highway, String name, String alt, String official,
                                                String loc, String ref, String namePt, boolean noname) {
        List<NameVerdict> out = new ArrayList<>();
        if (isIgnored(highway)) {
            return out;
        }
        addTagChecks(out, blankToNull(name), blankToNull(ref), blankToNull(namePt));
        List<NameVerdict> rest = classifyNames(highway, name, alt, official, loc, noname);
        out.addAll(rest);
        out.sort((x, y) -> Integer.compare(x.kind.ordinal(), y.kind.ordinal()));
        return out;
    }

    private static final Pattern STREET_TYPE_WORD = Pattern.compile(
            "(?i)^(rua|avenida|travessa|alameda|estrada|rodovia|via|viela|beco|pra[cç]a|largo)$");

    /** Todas as correções de nome juntas: abreviações/maiúsculas, erros de digitação e número por extenso. */
    static String combinedFix(String n) {
        String c = ABBREV.clean(n);
        String t = TypoRules.fix(c);
        if (t != null) {
            c = t;
        }
        String sp = Numerals.spellStreetNumber(c);
        return sp != null ? sp : c;
    }

    /** Verificações que usam ref e name:pt, além do próprio name. */
    private static void addTagChecks(List<NameVerdict> out, String n, String ref, String namePt) {
        if (n != null) {
            String combined = combinedFix(n);
            if (TypoRules.fix(ABBREV.clean(n)) != null) {
                out.add(new NameVerdict(ViaKind.TYPO, "name", n, combined, "palavra com erro de digitação"));
            }
            if (Numerals.spellStreetNumber(ABBREV.clean(n)) != null) {
                out.add(new NameVerdict(ViaKind.NUMERAL, "name", n, combined, "número por extenso"));
            }
            String road = RoadRefRules.fixName(n);
            if (road != null) {
                out.add(new NameVerdict(ViaKind.ROAD_REF, "name", n, road, "código de rodovia: use BR-101 / PE-060"));
            }
            String[] w = n.split("\\s+");
            if (w.length >= 2 && STREET_TYPE_WORD.matcher(w[0]).matches() && STREET_TYPE_WORD.matcher(w[1]).matches()
                    && !(w[0].equalsIgnoreCase("via") || w[1].equalsIgnoreCase("via"))) {
                out.add(new NameVerdict(ViaKind.DUP_NAME, "name", n,
                        n.substring(w[0].length()).trim(), "tipo de via repetido"));
            }
            if (ref != null && Numerals.fold(n).replaceAll("[ \\-]", "").equals(Numerals.fold(ref).replaceAll("[ \\-]", ""))) {
                out.add(new NameVerdict(ViaKind.DUP_NAME, "name", n, null,
                        "name igual ao ref (" + ref + "): use o nome da via em name e o código só em ref"));
            }
            if (namePt != null && namePt.equalsIgnoreCase(n)) {
                out.add(new NameVerdict(ViaKind.NAME_PT_SAME, "name:pt", namePt, null,
                        "name:pt repete o name: pode ser removido"));
            }
        }
        if (ref != null) {
            String fixed = RoadRefRules.fixRef(ref);
            if (fixed != null) {
                out.add(new NameVerdict(ViaKind.ROAD_REF, "ref", ref, fixed, "ref de rodovia: use BR-101 / PE-060"));
            }
        }
    }

    private static List<NameVerdict> classifyNames(String highway, String name, String alt, String official,
                                                   String loc, boolean noname) {
        List<NameVerdict> out = new ArrayList<>();
        String n = blankToNull(name);
        if (n != null) {
            if (isGeneric(n)) {
                out.add(new NameVerdict(ViaKind.GENERIC, "name", n, null, "nome genérico, sem identificação da via"));
            }
            if (looksLikeQuadra(n)) {
                out.add(new NameVerdict(ViaKind.QUADRA, "name", n, null,
                        "parece nome de quadra; use o nome real da rua"));
            }
            String suggestion = ABBREV.clean(n);
            boolean upper = NameRules.isAllUpper(n);
            if (!suggestion.equals(n)) {
                if (isGeneric(suggestion)) {
                    // ex.: "R." ou "AV" sozinhos: expandir não resolve, falta o nome da rua
                    if (!isGeneric(n)) {
                        out.add(new NameVerdict(ViaKind.GENERIC, "name", n, null, "só o tipo de via, falta o nome"));
                    }
                } else {
                    if (upper) {
                        out.add(new NameVerdict(ViaKind.UPPERCASE, "name", n, suggestion));
                    }
                    if (ABBREV.hasAbbreviation(upper ? ABBREV.toTitleCase(n) : n)) {
                        out.add(new NameVerdict(ViaKind.ABBREVIATED, "name", n, suggestion));
                    }
                }
            }
            out.sort((x, y) -> Integer.compare(x.kind.ordinal(), y.kind.ordinal()));
            return out;
        }
        if (noname) {
            return out;
        }
        String a = blankToNull(alt);
        if (a != null) {
            // alt_name com vários valores (a;b) nunca vira sugestão automática
            out.add(new NameVerdict(ViaKind.ALT_NAME, "alt_name", a, a.contains(";") ? null : ABBREV.clean(a)));
            return out;
        }
        String[][] fallbacks = {{"official_name", official}, {"loc_name", loc}};
        for (String[] fb : fallbacks) {
            String v = blankToNull(fb[1]);
            if (v != null) {
                out.add(new NameVerdict(ViaKind.MISSING, fb[0], v, v.contains(";") ? null : ABBREV.clean(v)));
                return out;
            }
        }
        if (NAMED_CLASSES.contains(highway)) {
            out.add(new NameVerdict(ViaKind.MISSING, "", "", null));
        }
        return out;
    }

    private static String blankToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
