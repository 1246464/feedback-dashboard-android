const fs = require("node:fs");
const path = require("node:path");

const project = path.resolve(__dirname, "..");
const destination = path.join(project, "functions", "generated-censo");

// The Node server and Cloud Functions use the same implementation and tests.
const sources = [
  "functions/census-clock.js",
  "functions/package-access.js",
  "scripts/lib/censo-fontes.js",
  "scripts/lib/censo-mapeamento.js",
  "scripts/lib/censo-monitor.js",
  "scripts/lib/censo-painel.js",
  "scripts/lib/censo-planilha.js",
  "scripts/lib/censo-preview-store.js",
  "scripts/lib/censo-upload.js",
  "scripts/sincronizar-censo.js",
  "site-menugestor/access-policy.js"
];

for (const file of sources) {
  const target = path.join(destination, file);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.copyFileSync(path.join(project, file), target);
}
