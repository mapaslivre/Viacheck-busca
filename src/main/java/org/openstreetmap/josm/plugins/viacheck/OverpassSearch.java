// License: GPL-2.0-or-later
package org.openstreetmap.josm.plugins.viacheck;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Busca no Brasil: monta consultas Overpass (por estado ou município), baixa o resultado em CSV
 * e classifica cada via com as regras de {@link NameClassifier}. Sem dependência do JOSM.
 */
public final class OverpassSearch {

    public static final String DEFAULT_ENDPOINT = "https://overpass-api.de/api/interpreter";

    /** Siglas das 27 UFs. */
    public static final String[] UFS = {
        "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA",
        "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"};

    /** Consultas de QA disponíveis (espelham as consultas do controle de qualidade do bemvindo). */
    public enum Query {
        ALT_NAME("alt_name sem name", ViaKind.ALT_NAME),
        QUADRA("Nome de quadra", ViaKind.QUADRA),
        ABBREV_R("R. abreviado", ViaKind.ABBREVIATED),
        GENERIC("Nomes genéricos", ViaKind.GENERIC),
        UPPERCASE("Tudo maiúsculo", ViaKind.UPPERCASE),
        ABBREV_ALL("Todas as abreviações", ViaKind.ABBREVIATED),
        TYPO("Erro de digitação (Prefeito, Avenida, São…)", ViaKind.TYPO),
        NUMERAL("Número em algarismos (Rua 10)", ViaKind.NUMERAL),
        ROAD_REF("Rodovia fora do padrão (BR 101)", ViaKind.ROAD_REF),
        DUPLICATE("name repetido / igual ao ref", ViaKind.DUP_NAME),
        NAME_PT("name:pt igual a name", ViaKind.NAME_PT_SAME),
        MISSING("Sem nome (muitos resultados)", ViaKind.MISSING),
        CEP("CEP fora do padrão XXXXX-XXX (postal_code das vias)", ViaKind.CEP_INVALID),
        NAME_CEP("CEP dentro do name da via (→ postal_code)", ViaKind.NAME_CEP);

        private final String label;
        private final ViaKind kind;

        Query(String label, ViaKind kind) {
            this.label = label;
            this.kind = kind;
        }

        public String getLabel() {
            return label;
        }

        /** Consulta de CEP (objetos com addr:postcode, não só vias). */
        public boolean isCep() {
            return this == CEP;
        }

        public boolean isNameCep() {
            return this == NAME_CEP;
        }

        /** Tipo de problema que esta consulta procura. */
        public ViaKind getKind() {
            return kind;
        }
    }

    private static final String NAMED_CLASSES =
            "^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|pedestrian)$";

    private static final String QUADRA_REGEX =
            "^(Quadra|Qd|Qda)[.]? ?([0-9]+|[A-Za-z]( |$))|^Q[.]? ?[0-9]";

    private static final String GENERIC_REGEX =
            "^(Rua|Avenida|Travessa|Alameda|Estrada|Rodovia|Via|Viela|Beco|Pra[cç]a|Largo|S/N|SN|Nome"
            + "|Desconhecid[ao]|Unnamed|Unknown|N[aã]o identificad[ao]"
            + "|(Rua |Via |Avenida |Travessa )?Sem (nome|denomina[cç][aã]o)( [0-9]+)?"
            + "|(Rua |Via |Avenida |Travessa )?(SD|S/D)( [0-9]+)?)[.]?$";

    private static final String TYPES_RE = "Rua|Avenida|Travessa|Alameda|Estrada|Rodovia|Via|Viela|Beco|Pra[cç]a|Largo";
    private static final String NUMERAL_RE = "^(Rua|Avenida|Travessa|Alameda|Beco|Viela|Pra[cç]a|Largo|Estrada|Via|Caminho"
            + "|Passagem|Servid[aã]o|Ladeira) ([1-9][0-9]{0,2}|1[º°]) ?($| )";

    private static final String LOWER = "a-záàâãäéèêíìîóòôõöúùûüç";

    /** Uma fatia do município: um bairro (limite administrativo) ou uma parte retangular. */
    public static final class Slice {
        public final String label;
        public final String bairro;
        public final double[] bbox; // sul, oeste, norte, leste

        private Slice(String label, String bairro, double[] bbox) {
            this.label = label;
            this.bairro = bairro;
            this.bbox = bbox;
        }

        public static Slice neighbourhood(String name) {
            return new Slice("bairro " + name, name, null);
        }

        public static Slice tile(String label, double s, double w, double n, double e) {
            return new Slice(label, null, new double[] {s, w, n, e});
        }
    }

    /** Uma via (ou objeto, na consulta de CEP) encontrada na busca. */
    public static final class Row {
        public final long id;
        /** "way", "node" ou "relation". */
        public final String type;
        public final String uf;
        public final String highway;
        public final double lat;
        public final double lon;
        public final NameVerdict verdict;

        public Row(long id, String uf, String highway, double lat, double lon, NameVerdict verdict) {
            this(id, "way", uf, highway, lat, lon, verdict);
        }

        public Row(long id, String type, String uf, String highway, double lat, double lon, NameVerdict verdict) {
            this.id = id;
            this.type = type;
            this.uf = uf;
            this.highway = highway;
            this.lat = lat;
            this.lon = lon;
            this.verdict = verdict;
        }

        /** Identificador único para o arquivo de status (vias mantêm o id puro; nós e relações ganham um deslocamento). */
        public long statusId() {
            return "node".equals(type) ? id + 2_000_000_000_000_000L
                    : "relation".equals(type) ? id + 4_000_000_000_000_000L : id;
        }

        /** Ex.: w123, n45, r6. */
        public String shortId() {
            return type.charAt(0) + Long.toString(id);
        }

        public boolean isCep() {
            return verdict.kind.name().startsWith("CEP_");
        }
    }

    private OverpassSearch() {
    }

    private static String esc(String v) {
        return v.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** Monta a consulta Overpass QL para uma consulta de QA num estado (UF) e, opcionalmente, num município. */
    public static String buildQuery(String uf, String municipio, Query query, int cap) {
        return buildQuery(uf, municipio, query, cap, null);
    }

    private static String area(String uf, String municipio) {
        StringBuilder q = new StringBuilder();
        q.append("area[\"ISO3166-2\"=\"BR-").append(uf.trim().toUpperCase(java.util.Locale.ROOT)).append("\"]->.s;\n");
        if (municipio != null && !municipio.trim().isEmpty()) {
            q.append("rel[\"boundary\"=\"administrative\"][\"admin_level\"=\"8\"][\"name\"=\"")
                    .append(esc(municipio.trim())).append("\"](area.s);map_to_area->.a;\n");
        } else {
            q.append(".s->.a;\n");
        }
        return q.toString();
    }

    /** Como {@link #buildQuery(String, String, Query, int)}, restrita a um bairro ou parte do município. */
    public static String buildQuery(String uf, String municipio, Query query, int cap, Slice slice) {
        StringBuilder q = new StringBuilder();
        if (query.isCep()) {
            q.append("[out:csv(::id,::type,\"addr:postcode\",\"postal_code\",\"addr:street\",\"addr:housenumber\",::lat,::lon;false;\"\\t\")]")
                    .append("[timeout:240];\n");
        } else {
            q.append("[out:csv(::id,highway,name,alt_name,official_name,loc_name,ref,\"name:pt\",postal_code,::lat,::lon;false;\"\\t\")]")
                    .append("[timeout:240];\n");
        }
        q.append(area(uf, municipio));
        String sliceFilter = "";
        if (slice != null && slice.bairro != null) {
            q.append("rel[\"boundary\"=\"administrative\"][\"admin_level\"~\"^(9|10)$\"][\"name\"=\"")
                    .append(esc(slice.bairro)).append("\"](area.a);map_to_area->.n;\n");
            sliceFilter = "(area.n)";
        } else if (slice != null && slice.bbox != null) {
            sliceFilter = String.format(java.util.Locale.ROOT, "(%.5f,%.5f,%.5f,%.5f)",
                    slice.bbox[0], slice.bbox[1], slice.bbox[2], slice.bbox[3]);
        }
        if (query.isCep()) {
            // vias (highway) com postal_code fora do padrão XXXXX-XXX
            q.append("way(area.a)").append(sliceFilter)
                    .append("[\"highway\"][\"postal_code\"][\"postal_code\"!~\"^[0-9]{5}-[0-9]{3}$\"];\nout center ")
                    .append(cap).append(";");
            return q.toString();
        }
        List<String> filters = new ArrayList<>();
        switch (query) {
            case ALT_NAME:
                filters.add("[!\"name\"][\"alt_name\"]");
                break;
            case QUADRA:
                filters.add("[\"name\"~\"" + QUADRA_REGEX + "\",i]");
                break;
            case ABBREV_R:
                filters.add("[\"name\"~\"^R[.]? \",i]");
                break;
            case GENERIC:
                filters.add("[\"name\"~\"" + GENERIC_REGEX + "\",i]");
                break;
            case UPPERCASE:
                filters.add("[\"name\"!~\"[" + LOWER + "]\"][\"name\"~\"[A-Z].*[A-Z].*[A-Z]\"]");
                break;
            case ABBREV_ALL:
                filters.add("[\"name\"~\"" + AbbrevSet.brazil().overpassRegex() + "\",i]");
                break;
            case TYPO:
                filters.add("[\"name\"~\"" + TypoRules.overpassRegex() + "\",i]");
                break;
            case NUMERAL:
                filters.add("[\"name\"~\"" + NUMERAL_RE + "\",i]");
                break;
            case ROAD_REF:
                filters.add("[\"name\"~\"(^| )([Bb][Rr] ?[0-9]|(br|Br|bR)-[0-9]|[Bb][Rr] ?[–—] ?[0-9]|[Bb][Rr] - ?[0-9]"
                        + "|[Bb][Rr]- [0-9])\"][\"name\"!~\"(^| )BR-[0-9]{2,3}( |$)\"]");
                filters.add("[\"name\"~\"(Rodovia|Estrada|Rod[.]?|Via) (" + RoadRefRules.codesRegex()
                        + ")[ ]?[0-9]{2,3}( |$)\"]");
                filters.add("[\"ref\"~\"^[A-Za-z]{2}[ –—-]*[0-9]{2,3}$\"][\"ref\"!~\"^[A-Z]{2}-[0-9]{2,3}$\"]");
                break;
            case DUPLICATE:
                filters.add("[\"name\"~\"^(BR|" + RoadRefRules.codesRegex() + ")[ -]?[0-9]{2,3}$\"][\"ref\"]");
                filters.add("[\"name\"~\"^(" + TYPES_RE + ") (" + TYPES_RE + ")( |$)\",i]");
                break;
            case NAME_PT:
                filters.add("[\"name\"][\"name:pt\"]");
                break;
            case NAME_CEP:
                filters.add("[\"name\"~\"[0-9]{5}-[0-9]{3}|[0-9]{2}[.][0-9]{3}-[0-9]{3}|[Cc][Ee][Pp][ :.-]*[0-9]{2}|^[0-9]{8}([^0-9]|$)|[,;:–-] ?[0-9]{8}$\"]");
                break;
            case MISSING:
            default:
                filters.add("[\"highway\"~\"" + NAMED_CLASSES + "\"][!\"name\"][!\"noname\"]");
                break;
        }
        boolean union = filters.size() > 1;
        if (union) {
            q.append("(\n");
        }
        for (String f : filters) {
            q.append("way(area.a)").append(sliceFilter).append("[\"highway\"]").append(f).append(";\n");
        }
        if (union) {
            q.append(");\n");
        }
        q.append("out center ").append(cap).append(";");
        return q.toString();
    }

    /** Nomes dos bairros (limites administrativos nível 9/10) dentro do município. */
    public static List<String> listNeighbourhoods(String endpoint, String uf, String municipio)
            throws IOException, InterruptedException {
        String q = "[out:csv(name;false;\"\\t\")][timeout:120];\n" + area(uf, municipio)
                + "rel(area.a)[\"boundary\"=\"administrative\"][\"admin_level\"~\"^(9|10)$\"][\"name\"];\nout tags;";
        java.util.TreeSet<String> names = new java.util.TreeSet<>();
        for (String line : fetch(endpoint, q).split("\n")) {
            if (!line.trim().isEmpty()) {
                names.add(line.trim());
            }
        }
        return new ArrayList<>(names);
    }

    /** Retângulo (sul, oeste, norte, leste) do município, ou null se não encontrado. */
    public static double[] municipalityBounds(String endpoint, String uf, String municipio)
            throws IOException, InterruptedException {
        String q = "[out:json][timeout:60];\n"
                + "area[\"ISO3166-2\"=\"BR-" + uf.trim().toUpperCase(java.util.Locale.ROOT) + "\"]->.s;\n"
                + "rel[\"boundary\"=\"administrative\"][\"admin_level\"=\"8\"][\"name\"=\"" + esc(municipio.trim())
                + "\"](area.s);\nout bb;";
        return parseBounds(fetch(endpoint, q));
    }

    /** Lê minlat/minlon/maxlat/maxlon do JSON de "out bb" (união de todos os elementos). */
    public static double[] parseBounds(String json) {
        double s = Double.POSITIVE_INFINITY;
        double w = Double.POSITIVE_INFINITY;
        double n = Double.NEGATIVE_INFINITY;
        double e = Double.NEGATIVE_INFINITY;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "\"minlat\":\\s*(-?[0-9.]+)\\s*,\\s*\"minlon\":\\s*(-?[0-9.]+)\\s*,\\s*\"maxlat\":\\s*(-?[0-9.]+)\\s*,\\s*\"maxlon\":\\s*(-?[0-9.]+)")
                .matcher(json);
        boolean any = false;
        while (m.find()) {
            any = true;
            s = Math.min(s, Double.parseDouble(m.group(1)));
            w = Math.min(w, Double.parseDouble(m.group(2)));
            n = Math.max(n, Double.parseDouble(m.group(3)));
            e = Math.max(e, Double.parseDouble(m.group(4)));
        }
        return any ? new double[] {s, w, n, e} : null;
    }

    /** Divide o retângulo em partes (cerca de 5 km de lado, entre 2x2 e 8x8). */
    public static List<Slice> tiles(double[] b) {
        double span = Math.max(b[2] - b[0], b[3] - b[1]);
        int n = (int) Math.max(2, Math.min(8, Math.ceil(span / 0.05 - 1e-9)));
        List<Slice> out = new ArrayList<>();
        double dLat = (b[2] - b[0]) / n;
        double dLon = (b[3] - b[1]) / n;
        int k = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                k++;
                out.add(Slice.tile("parte " + k + "/" + (n * n), b[0] + i * dLat, b[1] + j * dLon,
                        b[0] + (i + 1) * dLat, b[1] + (j + 1) * dLon));
            }
        }
        return out;
    }

    /**
     * Converte o CSV (separado por tabulação, sem cabeçalho) em linhas classificadas,
     * mantendo só as que têm o problema procurado pela consulta.
     */
    public static List<Row> parseCsv(String csv, String uf, Query query) {
        if (query.isCep()) {
            return parseCepCsv(csv, uf);
        }
        List<Row> rows = new ArrayList<>();
        for (String line : csv.split("\n")) {
            if (line.isEmpty()) {
                continue;
            }
            String[] c = line.split("\t", -1);
            if (c.length < 11) {
                continue;
            }
            try {
                long id = Long.parseLong(c[0].trim());
                double lat = c[9].trim().isEmpty() ? Double.NaN : Double.parseDouble(c[9].trim());
                double lon = c[10].trim().isEmpty() ? Double.NaN : Double.parseDouble(c[10].trim());
                if (query.isNameCep()) {
                    NameVerdict cv = NameClassifier.isIgnored(c[1]) ? null : NameCepRules.classify(c[2], c[8]);
                    if (cv != null) {
                        rows.add(new Row(id, uf, c[1], lat, lon, cv));
                    }
                    continue;
                }
                for (NameVerdict v : NameClassifier.classifyAll(c[1], c[2], c[3], c[4], c[5], c[6], c[7], false)) {
                    if (v.kind == query.getKind()) {
                        rows.add(new Row(id, uf, c[1], lat, lon, v));
                        break;
                    }
                }
            } catch (NumberFormatException ex) {
                // linha inesperada: ignora
            }
        }
        return rows;
    }

    /** CSV da consulta de CEP: id, tipo, addr:postcode, addr:street, addr:housenumber, lat, lon. */
    public static List<Row> parseCepCsv(String csv, String uf) {
        List<Row> rows = new ArrayList<>();
        for (String line : csv.split("\n")) {
            String[] c = line.split("\t", -1);
            if (c.length < 8) {
                continue;
            }
            try {
                long id = Long.parseLong(c[0].trim());
                String type = c[1].trim();
                if (!"node".equals(type) && !"way".equals(type) && !"relation".equals(type)) {
                    continue;
                }
                double lat = c[6].trim().isEmpty() ? Double.NaN : Double.parseDouble(c[6].trim());
                double lon = c[7].trim().isEmpty() ? Double.NaN : Double.parseDouble(c[7].trim());
                String where = (c[4].trim() + " " + c[5].trim()).trim();
                String[][] tags = {{"addr:postcode", c[2]}, {"postal_code", c[3]}};
                for (String[] t : tags) {
                    NameVerdict v = CepRules.classify(t[0], t[1]);
                    if (v == null) {
                        continue;
                    }
                    if (!where.isEmpty()) {
                        v = new NameVerdict(v.kind, v.sourceKey, v.current, v.suggestion,
                                (v.note == null ? "" : v.note + " – ") + where);
                    }
                    rows.add(new Row(id, type, uf, "", lat, lon, v));
                }
            } catch (NumberFormatException ex) {
                // linha inesperada: ignora
            }
        }
        return rows;
    }

    /** Executa a consulta (com uma nova tentativa em caso de 429/504) e devolve o CSV. */
    public static String fetch(String endpoint, String query) throws IOException, InterruptedException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return post(endpoint, query);
            } catch (RetryableException ex) {
                last = ex;
                Thread.sleep(20_000L);
            }
        }
        throw last != null ? last : new IOException("Falha desconhecida no Overpass");
    }

    private static final class RetryableException extends IOException {
        private static final long serialVersionUID = 1L;

        RetryableException(String msg) {
            super(msg);
        }
    }

    private static String post(String endpoint, String query) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .proxy(ProxySelector.getDefault())
                .connectTimeout(Duration.ofSeconds(20))
                .build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(300))
                .header("User-Agent", "ViaCheck-JOSM/1.5.0")
                .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "data=" + URLEncoder.encode(query, StandardCharsets.UTF_8)))
                .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        int status = resp.statusCode();
        if (status == 429 || status == 504) {
            throw new RetryableException("Overpass ocupado (HTTP " + status + ")");
        }
        if (status != 200) {
            throw new IOException("Overpass respondeu HTTP " + status);
        }
        String body = resp.body();
        String head = body.length() > 200 ? body.substring(0, 200) : body;
        if (head.contains("<?xml") || head.contains("<html") || head.contains("<remark")) {
            throw new IOException("Overpass retornou erro (consulta grande demais ou tempo esgotado). "
                    + "Reduza o limite, escolha um município ou tente de novo mais tarde.");
        }
        return body;
    }
}
