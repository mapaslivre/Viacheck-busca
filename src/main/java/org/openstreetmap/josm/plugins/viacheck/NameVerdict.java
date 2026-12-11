// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

/** Resultado da classificação de uma via a partir de suas tags de nome. */
public final class NameVerdict {
    public final ViaKind kind;
    /** Tag de onde veio o valor atual (name, alt_name, official_name, loc_name ou vazio). */
    public final String sourceKey;
    public final String current;
    /** Sugestão para a tag name; pode ser nula se não houver sugestão automática. */
    public final String suggestion;
    /** Explicação curta do problema (pode ser nula). */
    public final String note;

    public NameVerdict(ViaKind kind, String sourceKey, String current, String suggestion) {
        this(kind, sourceKey, current, suggestion, null);
    }

    /** Segunda tag a definir junto com a correção (ex.: postal_code); nula se não houver. */
    public final String extraKey;
    public final String extraValue;

    public NameVerdict(ViaKind kind, String sourceKey, String current, String suggestion, String note) {
        this(kind, sourceKey, current, suggestion, note, null, null);
    }

    public NameVerdict(ViaKind kind, String sourceKey, String current, String suggestion, String note,
                       String extraKey, String extraValue) {
        this.kind = kind;
        this.sourceKey = sourceKey;
        this.current = current;
        this.suggestion = suggestion;
        this.note = note;
        this.extraKey = extraKey;
        this.extraValue = extraValue;
    }
}
