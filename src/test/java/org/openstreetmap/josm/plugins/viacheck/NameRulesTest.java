// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

/** Teste simples sem JUnit: sai com código 1 se algo falhar. */
public final class NameRulesTest {
    private static int failures;

    private static void eq(String expected, String actual) {
        if (!expected.equals(actual)) {
            failures++;
            System.err.println("FALHA: esperado [" + expected + "] mas veio [" + actual + "]");
        }
    }

    private static void is(boolean expected, boolean actual, String what) {
        if (expected != actual) {
            failures++;
            System.err.println("FALHA: " + what + " esperado " + expected);
        }
    }

    public static void main(String[] args) {
        eq("Rua José da Silva", NameRules.clean("R. José da Silva"));
        eq("Avenida Brasil", NameRules.clean("Av. Brasil"));
        eq("Avenida Brasil", NameRules.clean("Av Brasil"));
        eq("Travessa São Pedro", NameRules.clean("Trav. São Pedro"));
        eq("Rua José de Almeida", NameRules.clean("RUA JOSÉ DE ALMEIDA"));
        eq("Rua Doutor João Pessoa", NameRules.clean("R. Dr. João Pessoa"));
        eq("Avenida Presidente Vargas", NameRules.clean("AV. PRES. VARGAS"));
        eq("Rua XV de Novembro", NameRules.clean("RUA XV DE NOVEMBRO"));
        eq("Rodovia BR-101", NameRules.clean("Rod. BR-101"));
        eq("Rua D'Ávila", NameRules.clean("RUA D'ÁVILA"));
        eq("Rua Santa Rita", NameRules.clean("R. Sta. Rita"));
        eq("Rua Sete de Setembro", NameRules.clean("Rua  Sete de Setembro "));

        is(true, NameRules.isAllUpper("RUA JOSÉ DE ALMEIDA"), "caixa alta");
        is(false, NameRules.isAllUpper("Rua José"), "misto");
        is(false, NameRules.isAllUpper("BR"), "sigla curta");
        is(false, NameRules.hasAbbreviation("Rua Dr Silva"), "Dr sem ponto no meio");
        is(false, NameRules.hasAbbreviation("Rua das Flores"), "nome limpo");
        is(true, NameRules.hasAbbreviation("Av. Brasil"), "Av.");

        if (failures > 0) {
            System.err.println(failures + " falha(s)");
            System.exit(1);
        }
        System.out.println("NameRulesTest: todos os testes passaram");
    }
}
