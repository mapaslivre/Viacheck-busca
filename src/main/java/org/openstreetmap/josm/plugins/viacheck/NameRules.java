// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

/**
 * Regras puras (sem dependência do JOSM) para nomes de vias do Brasil.
 */
public final class NameRules {

    private static final AbbrevSet PT = AbbrevSet.brazil();

    private NameRules() {
    }

    /** Verdadeiro se o nome está todo em maiúsculas (pelo menos 3 letras, nenhuma minúscula). */
    public static boolean isAllUpper(String s) {
        int letters = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetter(cp)) {
                letters++;
                if (Character.isLowerCase(cp)) {
                    return false;
                }
            }
        }
        return letters >= 3;
    }

    public static String toTitleCase(String s) {
        return PT.toTitleCase(s);
    }

    public static String expandAbbreviations(String name) {
        return PT.expand(name);
    }

    public static boolean hasAbbreviation(String name) {
        return PT.hasAbbreviation(name);
    }

    public static String clean(String name) {
        return PT.clean(name);
    }
}
