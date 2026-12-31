const { Worker, isMainThread, parentPort, workerData } = require("node:worker_threads");
const { parse } = require("csv-parse/sync");
const { unzipSync } = require("fflate");
const readExcel = require("read-excel-file/web-worker").default;

const MAX_UPLOAD = 2 * 1024 * 1024;
const MAX_REQUEST = 4 * Math.ceil(MAX_UPLOAD / 3) + 16_384;
const MAX_ROWS = 5000;
const MAX_COLUMNS = 80;
let activeExcel = 0;

const isFileSource = (type) => type === "csv_arquivo" || type === "excel_arquivo";

function uploadError(message, status = 422) {
  return Object.assign(new Error(message), { status });
}

function checkRows(rows) {
  if (rows.length > MAX_ROWS || rows.some((row) => row.length > MAX_COLUMNS)) {
    throw uploadError("Divida a planilha em arquivos de até 5.000 linhas e 80 colunas.");
  }
  return rows;
}

async function excelRows({ bytes, sheet }) {
  let files = 0;
  let expanded = 0;
  // Inspect the same ZIP directory used by the spreadsheet reader before inflating anything.
  unzipSync(bytes, { filter(entry) {
    expanded += entry.originalSize;
    if (++files > 250 || expanded > 16 * 1024 * 1024) throw uploadError("O Excel é grande demais ao descompactar.");
    return false;
  } });
  return checkRows(await readExcel(bytes.buffer, { sheet }));
}

async function decodeExcel(bytes, sheet) {
  const input = Uint8Array.from(bytes);
  return new Promise((resolve, reject) => {
    const worker = new Worker(__filename, {
      workerData: { bytes: input, sheet },
      transferList: [input.buffer],
      resourceLimits: { maxOldGenerationSizeMb: 64 }
    });
    const timer = setTimeout(() => {
      reject(uploadError("O Excel demorou para ser lido. Use um arquivo menor."));
      void worker.terminate();
    }, 6000);
    worker.once("message", ({ rows, error }) => {
      if (error) reject(uploadError(error));
      else resolve(rows);
    });
    worker.once("error", () => reject(uploadError("O Excel excedeu o limite de leitura ou está inválido.")));
    worker.once("exit", () => {
      clearTimeout(timer);
      reject(uploadError("Não foi possível ler a aba do Excel."));
    });
  });
}

async function uploadedRows(source, encoded) {
  if (typeof encoded !== "string" || !encoded) throw uploadError("Selecione o arquivo para continuar.", 400);
  if (encoded.length > 4 * Math.ceil(MAX_UPLOAD / 3)) throw uploadError("O arquivo precisa ter até 2 MB.", 413);
  const bytes = Buffer.from(encoded, "base64");
  if (!bytes.length || bytes.toString("base64") !== encoded) {
    throw uploadError("O arquivo enviado está vazio ou inválido.", 400);
  }
  if (bytes.length > MAX_UPLOAD) throw uploadError("O arquivo precisa ter até 2 MB.", 413);

  if (source.tipo === "excel_arquivo") {
    if (activeExcel >= 4) throw uploadError("Há outros arquivos Excel em leitura. Tente novamente em instantes.", 503);
    activeExcel++;
    try {
      return await decodeExcel(bytes, source.aba || 1);
    } finally {
      activeExcel--;
    }
  }
  let rows;
  try {
    const csv = new TextDecoder("utf-8", { fatal: true }).decode(bytes);
    if (csv.includes("\0")) throw new Error("CSV inválido");
    rows = parse(csv, { delimiter: source.delimitador || ";", relax_column_count: true });
  } catch {
    throw uploadError("Confira se o arquivo é um CSV em UTF-8 e se o separador está correto.");
  }
  return checkRows(rows);
}

if (!isMainThread) {
  excelRows(workerData).then((rows) => parentPort.postMessage({ rows })).catch((error) => {
    parentPort.postMessage({ error: error.status ? error.message : "Confira se o arquivo é .xlsx e se o nome da aba está correto." });
  });
}

module.exports = { isFileSource, uploadedRows, MAX_REQUEST };
