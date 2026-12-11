// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

/** Tipos de problema detectados (sem dependência do JOSM). A ordem define a prioridade. */
public enum ViaKind {
    GENERIC("Nome genérico"),
    QUADRA("Nome de quadra"),
    UPPERCASE("Nome em maiúsculas"),
    ABBREVIATED("Nome abreviado"),
    TYPO("Erro de digitação"),
    NUMERAL("Número em algarismos"),
    ROAD_REF("Código de rodovia fora do padrão"),
    DUP_NAME("name repetido ou igual ao ref"),
    NAME_PT_SAME("name:pt igual a name"),
    ALT_NAME("Sem name, com alt_name"),
    MISSING("Sem nome principal"),
    CEP_NO_HYPHEN("CEP sem hífen"),
    CEP_SEPARATOR("CEP com separador errado"),
    CEP_SEVEN("CEP com 7 dígitos"),
    CEP_INVALID("CEP inválido"),
    NAME_CEP("CEP dentro do name da via");

    private final String label;

    ViaKind(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
