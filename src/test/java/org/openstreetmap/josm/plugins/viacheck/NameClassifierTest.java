// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Testes da classificação, do Overpass (consulta + CSV) e do status, sem JOSM e sem rede. */
public final class NameClassifierTest {
    private static int failures;

    private static void check(boolean ok, String what) {
        if (!ok) {
            failures++;
            System.err.println("FALHA: " + what);
        }
    }

    private static NameVerdict c(String highway, String name) {
        return NameClassifier.classify(highway, name, null, null, null, false);
    }

    private static boolean has(String highway, String name, ViaKind kind) {
        for (NameVerdict v : NameClassifier.classifyAll(highway, name, null, null, null, false)) {
            if (v.kind == kind) {
                return true;
            }
        }
        return false;
    }

    public static void main(String[] args) throws IOException {
        NameVerdict v = NameClassifier.classify("residential", null, "Rua José de Almeida", null, null, false);
        check(v != null && v.kind == ViaKind.ALT_NAME && "Rua José de Almeida".equals(v.suggestion), "alt_name");

        v = NameClassifier.classify("residential", null, "Rua A;Rua B", null, null, false);
        check(v != null && v.kind == ViaKind.ALT_NAME && v.suggestion == null, "alt_name com ; sem sugestão");

        v = c("tertiary", "AV. BRASIL");
        check(v != null && v.kind == ViaKind.UPPERCASE && "Avenida Brasil".equals(v.suggestion), "maiúsculas+abrev");
        check(has("tertiary", "AV. BRASIL", ViaKind.ABBREVIATED), "maiúsculas também é abreviado");

        v = c("residential", "R. São Pedro");
        check(v != null && v.kind == ViaKind.ABBREVIATED && "Rua São Pedro".equals(v.suggestion), "abreviado");
        check(!has("residential", "RUA SÃO PEDRO", ViaKind.ABBREVIATED), "maiúsculo sem abreviação");
        check(c("residential", "Rua das Flores") == null, "nome correto");
        check(c("residential", "Rua Dr Silva") == null, "Dr sem ponto no meio não é abreviação");
        check("Rua Doutor João Pessoa".equals(NameRules.clean("R. Dr. João Pessoa")), "R. Dr.");
        check("Rua XV de Novembro".equals(NameRules.clean("RUA XV DE NOVEMBRO")), "romano preservado");
        check("Rodovia BR-101".equals(NameRules.clean("Rod. BR-101")), "BR-101");

        v = NameClassifier.classify("residential", null, null, "Rua Oficial", null, false);
        check(v != null && v.kind == ViaKind.MISSING && "official_name".equals(v.sourceKey), "official_name");
        v = NameClassifier.classify("residential", null, null, null, null, false);
        check(v != null && v.kind == ViaKind.MISSING && v.suggestion == null, "sem nome em residential");
        check(NameClassifier.classify("track", null, null, null, null, false) == null, "track sem nome ignorado");
        check(NameClassifier.classify("residential", null, null, null, null, true) == null, "noname=yes");
        check(c("proposed", "RUA X") == null, "proposed ignorado");

        // nomes genéricos
        for (String g : new String[] {"Rua", "Avenida", "Sem nome", "Sem Nome.", "Rua sem nome", "Rua Sem Denominação",
            "S/N", "Desconhecido", "Via sem nome 2", "RUA"}) {
            check(has("residential", g, ViaKind.GENERIC), "genérico: " + g);
        }
        for (String g : new String[] {"Rua Nome de Deus", "Rua A", "Avenida Brasil"}) {
            check(!has("residential", g, ViaKind.GENERIC), "não genérico: " + g);
        }
        v = c("residential", "R.");
        check(v != null && v.kind == ViaKind.GENERIC && v.suggestion == null, "R. sozinho é genérico");

        // nomes de quadra
        for (String q : new String[] {"Quadra 12", "QUADRA 5", "Qd 7", "Qd. 7", "Q 3", "Quadra B", "Quadra 12 Conjunto 3"}) {
            check(has("residential", q, ViaKind.QUADRA), "quadra: " + q);
        }
        for (String q : new String[] {"Quadrado Sul", "Quadra Poliesportiva", "Quintino Bocaiúva", "Rua Quadra 5",
            "Quadra Norte"}) {
            check(!has("residential", q, ViaKind.QUADRA), "não é quadra: " + q);
        }

        // consultas Overpass (só Brasil: estado e município)
        String q = OverpassSearch.buildQuery("PE", "Condado", OverpassSearch.Query.UPPERCASE, 1500);
        check(q.contains("\"ISO3166-2\"=\"BR-PE\"") && q.contains("\"name\"=\"Condado\"")
                && q.contains("out center 1500;"), "query município");
        check(OverpassSearch.buildQuery("pe", "", OverpassSearch.Query.ALT_NAME, 10).contains("BR-PE"), "UF em maiúsculas");
        check(!OverpassSearch.buildQuery("SP", "", OverpassSearch.Query.ALT_NAME, 10).contains("map_to_area"),
                "query sem município");
        check(OverpassSearch.buildQuery("SP", "", OverpassSearch.Query.MISSING, 10).contains("[!\"noname\"]"), "query missing");
        check(OverpassSearch.buildQuery("SP", "", OverpassSearch.Query.QUADRA, 10).contains("Quadra|Qd|Qda"), "query quadra");
        check(OverpassSearch.buildQuery("SP", "", OverpassSearch.Query.GENERIC, 10).contains("Sem (nome"), "query genérico");
        check(OverpassSearch.buildQuery("SP", "", OverpassSearch.Query.ABBREV_R, 10).contains("^R[.]? \",i"), "query R.");
        String ab = OverpassSearch.buildQuery("SP", "", OverpassSearch.Query.ABBREV_ALL, 10);
        check(ab.contains("^(") && ab.contains("avenida".substring(0, 0) + "av") && ab.contains(",i]"), "query abreviações");
        check(OverpassSearch.buildQuery("SP", "A\"B", OverpassSearch.Query.ALT_NAME, 10).contains("A\\\"B"), "aspas escapadas");
        check(OverpassSearch.UFS.length == 27, "27 UFs");

        // colunas: id, highway, name, alt_name, official_name, loc_name, ref, name:pt, postal_code, lat, lon
        String csv = "123\tresidential\t\tRua José\t\t\t\t\t\t-7.58\t-34.90\n"
                + "124\ttertiary\tAV. BRASIL\t\t\t\t\t\t\t-7.60\t-34.91\n"
                + "125\ttertiary\tRua Certa\t\t\t\t\t\t\t-7.61\t-34.92\n"
                + "126\tresidential\tQuadra 4\t\t\t\t\t\t\t-7.62\t-34.93\n"
                + "lixo\n";
        List<OverpassSearch.Row> rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.ALT_NAME);
        check(rows.size() == 1 && rows.get(0).id == 123, "parseCsv alt_name só a via 123 (veio " + rows.size() + ")");
        rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.UPPERCASE);
        check(rows.size() == 1 && rows.get(0).id == 124 && Math.abs(rows.get(0).lat + 7.60) < 1e-9, "parseCsv maiúsculas");
        rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.ABBREV_ALL);
        check(rows.size() == 1 && rows.get(0).id == 124, "parseCsv abreviado inclui maiúsculo com Av.");
        rows = OverpassSearch.parseCsv(csv, "PE", OverpassSearch.Query.QUADRA);
        check(rows.size() == 1 && rows.get(0).id == 126 && rows.get(0).verdict.suggestion == null, "parseCsv quadra");

        // CEP
        check(CepRules.classify("50030-220") == null, "CEP ok");
        check(CepRules.classify("") == null && CepRules.classify(null) == null, "CEP vazio");
        v = CepRules.classify("50030220");
        check(v != null && v.kind == ViaKind.CEP_NO_HYPHEN && "50030-220".equals(v.suggestion), "CEP sem hífen");
        v = CepRules.classify("50.030-220");
        check(v != null && v.kind == ViaKind.CEP_SEPARATOR && "50030-220".equals(v.suggestion), "CEP com ponto e hífen");
        v = CepRules.classify("50.030.220");
        check(v != null && v.kind == ViaKind.CEP_SEPARATOR && "50030-220".equals(v.suggestion), "CEP com dois pontos");
        v = CepRules.classify("50030.220");
        check(v != null && "50030-220".equals(v.suggestion), "CEP 50030.220");
        v = CepRules.classify("50030 220");
        check(v != null && "50030-220".equals(v.suggestion), "CEP com espaço");
        v = CepRules.classify("CEP 50030-220");
        check(v != null && "50030-220".equals(v.suggestion), "CEP com prefixo");
        v = CepRules.classify("1.310.100");
        check(v != null && v.kind == ViaKind.CEP_SEVEN && "01310-100".equals(v.suggestion), "CEP 7 dígitos");
        v = CepRules.classify("1310100");
        check(v != null && v.kind == ViaKind.CEP_SEVEN && "01310-100".equals(v.suggestion), "CEP 7 dígitos sem pontos");
        v = CepRules.classify("5003022");
        check(v != null && "05003-022".equals(v.suggestion), "CEP 7 dígitos 2");
        v = CepRules.classify("123");
        check(v != null && v.kind == ViaKind.CEP_INVALID && v.suggestion == null, "CEP curto");
        v = CepRules.classify("S/N");
        check(v != null && v.kind == ViaKind.CEP_INVALID && v.suggestion == null, "CEP texto");
        v = CepRules.classify("50030220;50030-221");
        check(v != null && "50030-220;50030-221".equals(v.suggestion), "CEP múltiplo");
        check(OverpassSearch.buildQuery("PE", "", OverpassSearch.Query.CEP, 10).contains("[0-9]{5}-[0-9]{3}"), "query CEP regex");
        rows = OverpassSearch.parseCepCsv("1\tnode\t50030220\t\tRua A\t12\t-8.1\t-34.9\n2\tway\t50030-220\t\t\t\t-8\t-34\n"
                + "3\trelation\t123\t\t\t\t-8\t-34\n", "PE");
        check(rows.size() == 2 && "node".equals(rows.get(0).type) && rows.get(0).statusId() != rows.get(1).statusId()
                && rows.get(0).isCep() && "n1".equals(rows.get(0).shortId()), "parseCepCsv");
        check("https://cnefe.mapaslivre.com.br/faces.php#map=19/-8.12345/-34.90123".equals(CnefeLink.url(-8.123451, -34.901234)),
                "link CNEFE");

        // novas verificações de nomes
        check("Rua Dez".equals(Numerals.spellStreetNumber("Rua 10")), "Rua 10");
        check("Rua Quinze de Novembro".equals(Numerals.spellStreetNumber("Rua 15 de Novembro")), "Rua 15 de Novembro");
        check("Avenida Vinte e Um".equals(Numerals.spellStreetNumber("Avenida 21")), "Avenida 21");
        check("Rua Cento e Um".equals(Numerals.spellStreetNumber("Rua 101")), "Rua 101");
        check("Rua Cem".equals(Numerals.spellStreetNumber("Rua 100")), "Rua 100");
        check("Rua Duzentos e Cinquenta e Três".equals(Numerals.spellStreetNumber("Rua 253")), "Rua 253");
        check("Rua Primeiro de Maio".equals(Numerals.spellStreetNumber("Rua 1º de Maio")), "Rua 1º de Maio");
        check("Travessa Um".equals(Numerals.spellStreetNumber("Travessa 1")), "Travessa 1");
        check(Numerals.spellStreetNumber("Rua 10A") == null && Numerals.spellStreetNumber("Rua Dez") == null
                && Numerals.spellStreetNumber("Rodovia BR-101") == null && Numerals.spellStreetNumber("Rua 1000") == null,
                "numeral: não casa");
        check(has("residential", "Rua 10", ViaKind.NUMERAL), "classifier numeral");
        check("Avenida Prefeito Silva".equals(TypoRules.fix("Avenida Perfeito Silva")), "Perfeito -> Prefeito");
        check("Avenida Doutor Silva".equals(TypoRules.fix("Avnida Dotor Silva")), "Avenida/Doutor errados");
        check("Rua São José".equals(TypoRules.fix("Rua Sao Jose")), "acentos");
        check("RUA SÃO JOÃO".equals(TypoRules.fix("RUA SAO JOAO")), "acentos maiúsculo");
        check(TypoRules.fix("Rua São José") == null && TypoRules.fix("Rua das Flores") == null, "sem erro");
        check(has("residential", "Avnida Brasil", ViaKind.TYPO), "classifier typo");
        for (NameVerdict tv : NameClassifier.classifyAll("residential", "R. Sao Jose", null, null, null, false)) {
            if (tv.kind == ViaKind.TYPO) {
                check("Rua São José".equals(tv.suggestion), "sugestão combinada: " + tv.suggestion);
            }
        }
        check(has("residential", "R. Sao Jose", ViaKind.TYPO), "typo com abreviação junto");
        check("Rodovia BR-101".equals(RoadRefRules.fixName("Rodovia BR 101")), "BR 101");
        check("Rodovia BR-101".equals(RoadRefRules.fixName("Rodovia BR101")), "BR101");
        check("Rodovia BR-101".equals(RoadRefRules.fixName("Rodovia br-101")), "br-101");
        check("Rodovia PE-060".equals(RoadRefRules.fixName("Rodovia PE 060")), "PE 060");
        check(RoadRefRules.fixName("Rodovia BR-101") == null && RoadRefRules.fixName("Rua PA 12") == null
                && RoadRefRules.fixName("Rua das Flores") == null, "rodovia ok / sem contexto");
        check("BR-101;PE-060".equals(RoadRefRules.fixRef("BR 101;PE060")), "ref múltiplo");
        check(RoadRefRules.fixRef("BR-101") == null, "ref ok");
        check(has("trunk", "Rodovia BR 101", ViaKind.ROAD_REF), "classifier rodovia");
        for (String g : new String[] {"Rua SD", "SD", "S/D", "Via SD 2", "Rua sem denominação"}) {
            check(has("residential", g, ViaKind.GENERIC), "genérico SD: " + g);
        }
        check(!has("residential", "Rua Sdruws", ViaKind.GENERIC), "SD não casa dentro de palavra");
        check(NameClassifier.classifyAll("trunk", "BR-101", null, null, null, "BR-101", null, false).stream()
                .anyMatch(x -> x.kind == ViaKind.DUP_NAME && x.suggestion == null), "name igual ao ref");
        check(NameClassifier.classifyAll("residential", "Rua Rua das Flores", null, null, null, null, null, false).stream()
                .anyMatch(x -> x.kind == ViaKind.DUP_NAME && "Rua das Flores".equals(x.suggestion)), "tipo repetido");
        check(NameClassifier.classifyAll("residential", "Rua A", null, null, null, null, "rua a", false).stream()
                .anyMatch(x -> x.kind == ViaKind.NAME_PT_SAME), "name:pt igual");
        check(NameClassifier.classifyAll("residential", "Rua A", null, null, null, null, "Street A", false).stream()
                .noneMatch(x -> x.kind == ViaKind.NAME_PT_SAME), "name:pt diferente");
        // consultas novas
        for (OverpassSearch.Query qq : OverpassSearch.Query.values()) {
            String qs = OverpassSearch.buildQuery("PE", "Recife", qq, 100);
            check(qs.contains("out center 100;") && qs.contains("BR-PE"), "query " + qq);
        }
        String union = OverpassSearch.buildQuery("PE", "", OverpassSearch.Query.ROAD_REF, 10);
        check(union.contains("(\nway(area.a)") && union.contains(");\nout center"), "union rodovia");
        String sl = OverpassSearch.buildQuery("PE", "Recife", OverpassSearch.Query.MISSING, 10,
                OverpassSearch.Slice.neighbourhood("Boa Viagem"));
        check(sl.contains("[\"name\"=\"Boa Viagem\"](area.a);map_to_area->.n;") && sl.contains("way(area.a)(area.n)"), "fatia bairro");
        sl = OverpassSearch.buildQuery("PE", "Recife", OverpassSearch.Query.MISSING, 10,
                OverpassSearch.Slice.tile("p", -8.1, -35, -8, -34.9));
        check(sl.contains("way(area.a)(-8.10000,-35.00000,-8.00000,-34.90000)"), "fatia retângulo");
        double[] bb = OverpassSearch.parseBounds("{\"elements\":[{\"bounds\":{\"minlat\":-8.2,\"minlon\":-35.1,\"maxlat\":-7.9,\"maxlon\":-34.8}}]}");
        check(bb != null && bb[0] == -8.2 && bb[3] == -34.8, "parseBounds");
        List<OverpassSearch.Slice> tl = OverpassSearch.tiles(bb);
        check(tl.size() == 36 && tl.get(0).bbox[0] == -8.2, "tiles " + tl.size());
        check(OverpassSearch.parseBounds("{}") == null, "bounds vazio");

        // CEP em postal_code e CEP dentro do name
        rows = OverpassSearch.parseCepCsv("7\tway\t\t5003022\t\t\t-8\t-34\n", "PE");
        check(rows.size() == 1 && "postal_code".equals(rows.get(0).verdict.sourceKey)
                && "05003-022".equals(rows.get(0).verdict.suggestion), "CEP em postal_code");
        String cq = OverpassSearch.buildQuery("PE", "", OverpassSearch.Query.CEP, 10);
        check(cq.contains("way(area.a)[\"highway\"][\"postal_code\"][\"postal_code\"!~") && !cq.contains("nwr"), "query CEP: vias com postal_code");
        String[][] nc = {
            {"Rua das Flores, 50030-220", "Rua das Flores", "50030-220"},
            {"Rua das Flores - CEP 50030220", "Rua das Flores", "50030-220"},
            {"Rua A (CEP: 50.030-220)", "Rua A", "50030-220"},
            {"Rua B CEP50030-220", "Rua B", "50030-220"},
            {"Rua C 50030-220", "Rua C", "50030-220"},
            {"CEP 50030-220 Rua D", "Rua D", "50030-220"},
            {"47603156 - Rua São Paulo", "Rua São Paulo", "47603-156"},
            {"47603156 Rua São Paulo", "Rua São Paulo", "47603-156"},
            {"Rua A, 47603156", "Rua A", "47603-156"},
            {"Rua B - 47.603-156", "Rua B", "47603-156"},
            {"Rua Vale do Rio (Agenor Coelho) - 45211-001", "Rua Vale do Rio (Agenor Coelho)", "45211-001"}};
        for (String[] t : nc) {
            NameVerdict nv = NameCepRules.classify(t[0], null);
            check(nv != null && t[1].equals(nv.suggestion) && "postal_code".equals(nv.extraKey) && t[2].equals(nv.extraValue),
                    "CEP no name: " + t[0] + " -> " + (nv == null ? null : nv.suggestion + "/" + nv.extraValue));
        }
        check(NameCepRules.classify("Rua das Flores", null) == null && NameCepRules.classify("Rua 12345678", null) == null
                && NameCepRules.classify("Rodovia BR-101", null) == null, "name sem CEP");
        check(NameCepRules.classify("50030-220", null).suggestion == null, "name só CEP");
        check(NameCepRules.classify("47603156 - Rua X", "47603156").suggestion != null
                && "47603-156".equals(NameCepRules.classify("47603156 - Rua X", "47603156").extraValue), "postal_code com os mesmos dígitos");
        check(NameCepRules.classify("47603156 - Rua X", "47603-999").suggestion == null, "postal_code diferente");
        check(OverpassSearch.buildQuery("BA", "", OverpassSearch.Query.NAME_CEP, 10).contains("^[0-9]{8}"), "query CEP 8 dígitos");
        check(NameCepRules.classify("Rua A, 50030-220", "50030-220").suggestion != null
                && NameCepRules.classify("Rua A, 50030-220", "99999-999").suggestion == null, "postal_code existente");
        check(NameCepRules.classify("Rua A 50030-220 e 50030-221", null).suggestion == null, "CEPs diferentes");
        rows = OverpassSearch.parseCsv("11\tresidential\tRua X, 50030-220\t\t\t\t\t\t\t-8\t-34\n12\tproposed\tRua Y 50030-220\t\t\t\t\t\t\t-8\t-34\n",
                "PE", OverpassSearch.Query.NAME_CEP);
        check(rows.size() == 1 && rows.get(0).id == 11 && "Rua X".equals(rows.get(0).verdict.suggestion), "parse CEP no name");
        check(OverpassSearch.buildQuery("PE", "", OverpassSearch.Query.NAME_CEP, 10).contains("way(area.a)[\"highway\"][\"name\"~"), "query CEP no name");

        // status das ocorrências
        Path dir = Files.createTempDirectory("viacheck-test");
        StatusStore st = StatusStore.load(dir.resolve("status.properties"));
        check(st.get(1, ViaKind.QUADRA) == StatusStore.Status.PENDING, "status padrão pendente");
        st.set(1, ViaKind.QUADRA, StatusStore.Status.FIXED);
        st.set(2, ViaKind.GENERIC, StatusStore.Status.IGNORED);
        st.save();
        StatusStore st2 = StatusStore.load(dir.resolve("status.properties"));
        check(st2.get(1, ViaKind.QUADRA) == StatusStore.Status.FIXED && st2.get(2, ViaKind.GENERIC) == StatusStore.Status.IGNORED
                && st2.get(1, ViaKind.GENERIC) == StatusStore.Status.PENDING, "status persistido por via+tipo");
        st2.set(1, ViaKind.QUADRA, StatusStore.Status.PENDING);
        check(st2.size() == 1, "voltar a pendente remove a marca");

        if (failures > 0) {
            System.err.println(failures + " falha(s)");
            System.exit(1);
        }
        System.out.println("NameClassifierTest: todos os testes passaram");
    }
}
