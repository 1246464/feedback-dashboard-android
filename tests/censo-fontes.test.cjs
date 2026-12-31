const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { execFileSync } = require("node:child_process");
const { readSourceRows } = require("../scripts/lib/censo-fontes");
const { buildCensusRecords, reconcileCensus } = require("../scripts/lib/censo-planilha");
const { mapCensusColumns } = require("../scripts/lib/censo-mapeamento");
const { saveCensus, recordsForSource } = require("../scripts/sincronizar-censo");

const fixture = path.join(__dirname, "fixtures", "censo-teste.xlsx");
const source = {
  id: "setor_teste", nome: "Setor Teste", unidadeId: "matriz", setorId: "setor", empresaId: "empresa",
  tipo: "excel_url", urlEnv: "CENSO_EXCEL", aba: "Setor Teste", headerRow: 2
};

test("lê Excel por link e importa apenas as colunas escolhidas", async () => {
  const values = await readSourceRows(source, {
    env: { CENSO_EXCEL: "https://empresa.example/censo" },
    request: async () => new Response(fs.readFileSync(fixture))
  });
  const answers = ["1", "3", "2", "4", "0", "0", "5", "0", "6", "0"];
  const printed = [];
  const mapped = await mapCensusColumns(values, source, async () => answers.shift(), (text) => printed.push(text));
  assert.match(printed.join("\n"), /7\. Campo extra/);
  assert.doesNotMatch(printed.join("\n"), /Pessoa A/);
  const [record, extra] = recordsForSource(values, mapped, { date: "2026-08-31", syncTime: 1000 });
  assert.equal(extra, undefined);
  assert.equal(record.origem, "EXCEL_URL");
  assert.equal(record.identificadorOrigem, "001");
  assert.equal(record.refeicao, "Almoço");
  assert.equal(record.leito, "1B");
  assert.throws(() => recordsForSource([...values, values[2]], mapped, {}), /mesma chave/);
  const renamed = [values[0], values[1].map((header) => header === "Meio-dia" ? "Refeição" : header), values[2]];
  assert.throws(() => buildCensusRecords(renamed, mapped), /coluna mapeada para almoco não encontrada/);
});

test("lê Excel privado pelo Graph e protege o token no redirecionamento", async () => {
  const privateSource = {
    ...source, tipo: "excel_microsoft365", tenantId: "tenant", clientId: "client",
    clientSecretEnv: "ENTRA_SECRET", driveId: "drive", itemId: "item"
  };
  await assert.rejects(readSourceRows(privateSource, { env: {} }), { code: "AGUARDANDO_AUTORIZACAO" });
  function context(status) {
    return {
      env: { ENTRA_SECRET: "segredo-teste" },
      request: async (url, options) => {
        switch (new URL(url).hostname) {
          case "login.microsoftonline.com":
            assert.equal(options.body.get("client_secret"), "segredo-teste");
            return Response.json({ access_token: "token-teste" });
          case "graph.microsoft.com":
            assert.match(String(url), /\/drives\/drive\/items\/item\/content$/);
            assert.equal(options.headers.authorization, "Bearer token-teste");
            if (status === 403) return new Response(null, { status });
            return Response.redirect("https://arquivo.example/link-assinado");
          default:
            assert.equal(options.headers, undefined);
            return new Response(fs.readFileSync(fixture));
        }
      }
    };
  }
  await assert.rejects(readSourceRows(privateSource, context(403)), { code: "AGUARDANDO_AUTORIZACAO" });
  const rows = await readSourceRows(privateSource, context(200));
  assert.equal(rows[1][0], "Pessoa");
});

test("simula Excel e CSV locais sem autenticar no Firebase", async (t) => {
  const temp = fs.mkdtempSync(path.join(os.tmpdir(), "censo-fontes-"));
  t.after(() => fs.rmSync(temp, { recursive: true, force: true }));
  fs.copyFileSync(fixture, path.join(temp, "censo.xlsx"));
  fs.writeFileSync(path.join(temp, "censo.csv"), 'Nome;Dieta;Jantar\r\n"Pessoa B";"Geral";X\r\n');
  const configPath = path.join(temp, "config.json");
  fs.writeFileSync(configPath, JSON.stringify({
    empresaId: "empresa",
    sources: [
      { ...source, tipo: "excel_arquivo", arquivo: "censo.xlsx", columns: { nome: "Pessoa", almoco: "Meio-dia" } },
      { ...source, id: "csv", nome: "Setor B", tipo: "csv_arquivo", arquivo: "censo.csv", delimitador: ";", headerRow: 1 }
    ]
  }));
  const output = execFileSync(process.execPath, ["scripts/sincronizar-censo.js", "--dry-run"], {
    env: { CENSO_CONFIG_PATH: configPath, CENSO_DATA: "2026-08-31" }, encoding: "utf8"
  });
  assert.deepEqual(JSON.parse(output), { data: "2026-08-31", registros: 2, porFonte: { setor_teste: 1, csv: 1 } });
});

test("dá alta somente para fontes verificadas", () => {
  const existing = {
    a: { id: "a", fonteId: "setor_teste", origem: "EXCEL_URL", status: "PENDENTE" },
    b: { id: "b", fonteId: "outro_setor", origem: "GOOGLE_SHEETS", status: "PENDENTE" },
    c: { id: "c", fonteId: "setor_teste", origem: "MANUAL", status: "PENDENTE" }
  };
  const result = reconcileCensus(existing, [], 2000, new Set(["setor_teste"]));
  assert.equal(result.a.status, "ALTA");
  assert.deepEqual(result.b, existing.b);
  assert.deepEqual(result.c, existing.c);
});

test("reconcilia novamente após atualização simultânea da copeiragem", async () => {
  const incoming = [{ id: "refeicao", fonteId: "setor_teste", origem: "EXCEL_URL", status: "PENDENTE" }];
  let attempt = 0;
  await saveCensus(async (_, method, headers, body) => {
    if (method === "GET") {
      assert.equal(headers["X-Firebase-ETag"], "true");
      const record = attempt === 0 ? incoming[0] : { ...incoming[0], status: "SERVIDO", servidoPor: "operador" };
      return Response.json({ refeicao: record }, { headers: { etag: `"${attempt}"` } });
    }
    assert.equal(headers["If-Match"], `"${attempt}"`);
    attempt++;
    if (attempt === 1) return new Response(null, { status: 412 });
    assert.equal(body.refeicao.status, "SERVIDO");
    assert.equal(body.refeicao.servidoPor, "operador");
    return new Response(null, { status: 200 });
  }, "censo", incoming, 2000, new Set(["setor_teste"]));
  assert.equal(attempt, 2);
});
