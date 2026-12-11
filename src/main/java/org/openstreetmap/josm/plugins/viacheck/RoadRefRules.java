// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Código de rodovia no padrão BR-101 / PE-060 (nome ou ref). Sem dependência do JOSM. */
public final class RoadRefRules {

    private static final Set<String> CODES = new HashSet<>(Arrays.asList(
            "BR", "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA",
            "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"));

    /** Código seguido de número, com separadores soltos no meio ("BR 101", "br-101", "PE060"). */
    private static final Pattern CODE = Pattern.compile(
            "(?<![A-Za-z0-9])([A-Za-z]{2})[ \\-–—]*([0-9]{2,3})(?![0-9A-Za-z])");

    private static final Pattern CONTEXT = Pattern.compile("(?i)(rodovia|estrada|rod\\.?|via)\\s*$");

    private RoadRefRules() {
    }

    /** Nome com os códigos de rodovia no padrão; null se não há nada a corrigir. */
    public static String fixName(String name) {
        if (name == null) {
            return null;
        }
        Matcher m = CODE.matcher(name);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        boolean changed = false;
        while (m.find()) {
            String code = m.group(1).toUpperCase(Locale.ROOT);
            if (!CODES.contains(code)) {
                continue;
            }
            // BR vale em qualquer lugar; siglas de estado só depois de "Rodovia/Estrada/Rod."
            if (!"BR".equals(code) && !(CONTEXT.matcher(name.substring(0, m.start())).find()
                    && m.group(1).equals(code))) {
                continue;
            }
            String canon = code + "-" + m.group(2);
            if (!m.group().equals(canon)) {
                sb.append(name, last, m.start()).append(canon);
                last = m.end();
                changed = true;
            }
        }
        sb.append(name.substring(last));
        return changed ? sb.toString() : null;
    }

    /** ref (um ou vários separados por ;) no padrão; null se já está certo ou não parece código de rodovia. */
    public static String fixRef(String ref) {
        if (ref == null) {
            return null;
        }
        String[] parts = ref.split(";", -1);
        boolean changed = false;
        for (int i = 0; i < parts.length; i++) {
            Matcher m = CODE.matcher(parts[i].trim());
            if (m.matches() && CODES.contains(m.group(1).toUpperCase(Locale.ROOT))) {
                String canon = m.group(1).toUpperCase(Locale.ROOT) + "-" + m.group(2);
                if (!canon.equals(parts[i])) {
                    parts[i] = canon;
                    changed = true;
                }
            }
        }
        return changed ? String.join(";", parts) : null;
    }

    /** Alternativa de siglas para expressões do Overpass. */
    public static String codesRegex() {
        return "AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO";
    }
}
