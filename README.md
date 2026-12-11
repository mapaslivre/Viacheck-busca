# ViaCheck-Busca (Overpass) — plugin para o JOSM

**Versão 1.0** · Java 17+ · JOSM 19678+ · Licença GPL v2 ou posterior

Plugin do [JOSM](https://josm.openstreetmap.de/) para **QA de nomes de vias e CEPs do OpenStreetMap no Brasil**. Ele busca problemas por **estado, município ou bairro** via Overpass, sem precisar baixar dados antes, e abre as vias no JOSM ou no iD para o mapeador corrigir. As correções são sempre **revisadas pelo mapeador** antes de serem aplicadas.

O arquivo do plugin é `viacheck.jar` (identificador interno `viacheck`). O nome **ViaCheck-Busca(Overpass)v1.0** aparece no menu e nas janelas.

---

## Instalar

### Pela lista de plugins do JOSM

1. **Editar → Preferências → Plugins**
2. Procure **viacheck**, marque e clique em **OK**
3. Reinicie o JOSM

### Manualmente

1. Baixe o **`viacheck.jar`** na página de **[Releases](https://github.com/mapaslivre/Viacheck-busca/releases/latest)**. Link direto: <https://github.com/mapaslivre/Viacheck-busca/releases/latest/download/viacheck.jar>
   - Versão 1.0: <https://github.com/mapaslivre/Viacheck-busca/releases/download/v1.0/viacheck.jar>
2. Copie o arquivo para a pasta de plugins do JOSM:

| Sistema | Pasta |
|---|---|
| Linux | `~/.local/share/JOSM/plugins/` |
| Windows | `%APPDATA%\JOSM\plugins\` |
| macOS | `~/Library/JOSM/plugins/` |

3. Em **Preferências → Plugins**, marque **viacheck** e reinicie o JOSM.

---

## Verificações

| Tipo | O que detecta | Sugestão |
|---|---|---|
| Nome genérico | `Rua`, `Avenida`, `Sem nome`, `Rua sem nome`, `S/N`, `S/D`, `Sem denominação`, `Desconhecido`… | nenhuma |
| Nome de quadra | `Quadra 12`, `Qd 5`, `Q. 3`, `Quadra B` | nenhuma (precisa do nome real da rua) |
| Tudo maiúsculo | `RUA JOSÉ DE ALMEIDA` | `Rua José de Almeida` |
| Nome abreviado | `R.`, `Av.`, `Trav.`, `Dr.`, `Cel.`, `Sta.`… | forma por extenso |
| alt_name sem name | via sem `name`, mas com `alt_name` | `name` = `alt_name` normalizado (nunca se houver `;`) |
| Sem nome principal | sem `name` (usa `official_name`/`loc_name` se existirem) | só se houver `official_name`/`loc_name` |
| Erro de digitação | `Avnida`, `Dotor`, `Profesor`, `Sao Jose`, `Joao`… (só palavras inteiras) | palavra corrigida |
| Número em algarismos | `Rua 10`, `Rua 15 de Novembro`, `Rua 1º de Maio` | `Rua Dez`, `Rua Quinze de Novembro`, `Rua Primeiro de Maio` |
| Código de rodovia fora do padrão | `BR 101`, `BR101`, `br-101`, `Rodovia PE 060` (em `name` ou `ref`) | `BR-101`, `PE-060` |
| name repetido / igual ao ref | `name=BR-101` com `ref=BR-101`; `Rua Rua das Flores` | só o tipo repetido tem sugestão |
| name:pt igual a name | `name:pt` repete o `name` | remover `name:pt` (manual) |
| CEP dentro do name | `Rua das Flores, 50030-220`, `Rua A - CEP 50030220` | name sem o CEP **e** `postal_code=50030-220` |
| CEP sem hífen | `50030220` | `50030-220` |
| CEP com separador errado | `50.030-220`, `50030 220`, `CEP 50030-220` | `50030-220` |
| CEP com 7 dígitos | `1310100` (zero à esquerda perdido) | `01310-100` (confira) |
| CEP inválido | outro número de dígitos ou texto | nenhuma |

O padrão do CEP é **XXXXX-XXX** (8 dígitos). Ficam de fora `highway=proposed|construction|platform|bus_stop|elevator|services|rest_area` e vias com `noname=yes`.

---

## Como usar

O plugin cria o menu **ViaCheck-Busca** na barra de menus do JOSM (ao lado de **Ajuda**):

```
ViaCheck-Busca
 ├─ ViaCheck-Busca(Overpass)v1.0    (Alt+Ctrl+Shift+B)
 ├─ ─────────────
 └─ Sobre o ViaCheck-Busca...
```

| Item do menu | Para que serve |
|---|---|
| **ViaCheck-Busca(Overpass)v1.0** | Abre a janela de busca e correção |
| **Sobre o ViaCheck-Busca...** | Mostra a versão, o desenvolvedor, o contato, a data de criação e a licença |

A janela de busca também tem um botão **Sobre**, ao lado de **BUSCAR** e **Cancelar**.

### Janela de busca

![Janela de busca do ViaCheck-Busca no JOSM](docs/janela-busca.png)

### Janela "Sobre"

![Janela Sobre do ViaCheck-Busca](docs/janela-sobre.png)

### 1. Buscar

1. Escolha o **estado** (*Todos os estados* ou uma UF) e, se quiser, o **município** (nome exato).
2. Opcional: informe o **bairro** (bairro com limite no OSM, `admin_level` 9 ou 10) para restringir todas as consultas.
3. Marque as **consultas de QA** e clique em **BUSCAR**.
4. Use **Filtrar** (tipo de problema, status, texto) e os contadores acima da tabela.

A consulta **Sem nome** pode rodar **bairro a bairro**. Sem bairros delimitados, ela é dividida em partes de cerca de 5 km. Desmarque essa opção para fazer uma consulta única.

### 2. Conferir

- **Abrir no JOSM** (ou duplo clique) baixa a área da via e a seleciona.
- **Abrir no iD** abre a via no navegador.
- **Ver no CNEFE (faces)** abre o CNEFE no ponto do objeto para conferir o nome da rua. A caixa *Abrir o CNEFE ao selecionar uma linha* faz isso automaticamente.
- **Baixar selecionadas** e **Baixar todas (filtradas)** baixam várias vias de uma vez.
- **Copiar sugestão** copia o nome sugerido.

### 3. Corrigir (sempre com revisão)

1. Selecione uma ou várias linhas na tabela. Para pegar todas, use **Selecionar todos os resultados**.
2. Clique em **Aplicar correção (selecionadas)**. O plugin baixa os objetos, mostra no mapa e abre a janela **Revisar**. Nada foi alterado ainda.
3. Marque o que quer aplicar e edite o **Novo valor** se precisar (duplo clique).
4. Clique em **Aplicar marcados**. A correção vira uma única edição, desfazível com `Ctrl+Z`.
5. Confira as etiquetas e **envie ao OSM** manualmente.

Valores alterados depois da busca não são sobrescritos.

> ⚠️ A decisão é sempre do mapeador. Nomes genéricos, quadras e vias sem nome precisam do nome real da rua (CNEFE ou conhecimento local). Nunca invente nomes.

### 4. Acompanhar o trabalho

- **Marcar corrigida**, **Ignorar** e **Reabrir** controlam o status de cada ocorrência. O status fica salvo em `status.properties` (pasta de dados do JOSM, `plugins/viacheck/`), e as ocorrências marcadas somem do filtro *Pendentes*.
- **Exportar CSV** salva as linhas visíveis, com status e link do osm.org.

Detalhes:
- *Máx. por consulta* limita os resultados de cada consulta. Se o limite for atingido, o status avisa que o resultado é parcial.
- O servidor padrão é o overpass-api.de (campo editável), com pausa de 2 s entre consultas e uma nova tentativa em caso de HTTP 429/504.
- O Overpass só faz a triagem. A decisão final é do plugin, que descarta falsos positivos.

---

## Compilar

Requisitos: **JDK 17+** e `curl`.

```bash
chmod +x build.sh
./build.sh
```

O script roda os testes das regras, baixa o `josm-tested.jar` para `lib/` (só na primeira vez) e gera **`dist/viacheck.jar`**. Para usar um JOSM local ou mudar a versão:

```bash
JOSM_JAR=/opt/josm/josm.jar VERSION=1.1 ./build.sh
```

## Estrutura

- `ViaCheckPlugin`: menu ViaCheck-Busca (busca e Sobre)
- `OverpassDialog` / `OverpassSearch`: janela de busca, consultas Overpass e CSV
- `ReviewDialog`: janela de revisão antes de aplicar correções
- `AboutDialog`: janela "Sobre"
- `NameClassifier` / `NameRules` / `AbbrevSet` / `TypoRules` / `Numerals` / `RoadRefRules` / `CepRules` / `NameCepRules` / `NameVerdict` / `ViaKind`: regras de classificação (sem dependência do JOSM, testáveis)
- `StatusStore`: status corrigida/ignorada, salvo em arquivo
- `CnefeLink`: link para o CNEFE (faces)
- `docs/`: imagens usadas neste README

---

## Novidades

### 1.0
- Primeira versão publicada no GitHub, com código-fonte, README e licença GPL v2.
- Menu próprio **ViaCheck-Busca** na barra de menus, com a busca e, logo abaixo, **Sobre o ViaCheck-Busca...**. A janela de busca também tem um botão **Sobre**.
- Busca por estado, município e bairro via Overpass, com as verificações de nomes de vias e CEPs listadas acima.
- Correção com revisão obrigatória antes de aplicar: **Selecionar todos os resultados** e **Aplicar correção (selecionadas)**.

---

## Licença

Este plugin é software livre, distribuído sob a **[GNU General Public License v2](LICENSE) ou posterior** (GPL-2.0-or-later), a mesma licença do JOSM.

Copyright © 2026 Raphael de Assis.

- **A GPL v2 permite** usar o plugin para qualquer finalidade, inclusive comercial, e estudar, modificar, copiar e distribuir o código.
- **A GPL v2 exige** que quem distribuir o plugin, original ou modificado, disponibilize também o código-fonte, mantenha a mesma licença e preserve os avisos de copyright. O software é fornecido sem garantia.
- **Dados do OpenStreetMap:** os dados consultados e editados continuam sob a **[ODbL](https://opendatacommons.org/licenses/odbl/)**, © colaboradores do OpenStreetMap ([atribuição](https://www.openstreetmap.org/copyright)).

---

## Contribuir

Sugestões, erros e melhorias são bem-vindos pelas [Issues](https://github.com/mapaslivre/Viacheck-busca/issues).

---

## Desenvolvedor

- **Raphael de Assis** — <raphael@umbraosm.com.br>
- **ID OSM:** [raphaelmirc](https://www.openstreetmap.org/user/raphaelmirc)
- **Licença:** GPL v2 ou posterior (como o JOSM)
- [MapasLivre](https://github.com/mapaslivre) / UMBRAOSM
# BairrosDup
