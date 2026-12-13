const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const test = require("node:test");
const vm = require("node:vm");

process.env.TZ = "America/New_York";
const source = fs.readFileSync(path.join(__dirname, "../site-menugestor/dashboard.js"), "utf8");
const names = [
  "slugify", "parsePtDate", "dateIso", "analyticsDate", "dashboardDateIso",
  "analyticsAppRatingValue", "analyticsCalendarWeeks", "analyticsWeeklyComparison"
];
const context = vm.createContext({ Date });
for (const name of names) {
  const start = source.indexOf(`function ${name}(`);
  assert.notEqual(start, -1);
  const end = source.indexOf("\nfunction ", start + 1);
  vm.runInContext(source.slice(start, end), context);
}

test("o comparativo respeita segunda, domingo e a virada do ano", () => {
  const records = [
    { data: "2024-12-22", nivel: "Ruim" },
    { data: "2024-12-23", nivel: "Bom" },
    { data: "2024-12-29", nivel: "Regular" },
    { data: "2024-12-30", nivel: "Ótimo" },
    { data: "2025-01-01", nivel: "Inválida" },
    { data: "2025-01-02", nivel: "Ruim" }
  ];
  const result = context.analyticsCalendarWeeks(records, new Date(2025, 0, 1, 12));
  assert.equal(result.previousWeekSatisfaction, 2.5);
  assert.equal(result.currentWeekSatisfaction, 4);
  assert.equal(result.weeklyDelta, 60);
});

test("semana sem avaliação mantém média e variação ausentes", () => {
  const result = context.analyticsCalendarWeeks(
    [{ data: "2025-03-09", nivel: "Bom" }], new Date(2025, 2, 10, 12)
  );
  assert.equal(result.previousWeekSatisfaction, 3);
  assert.equal(result.currentWeekSatisfaction, null);
  assert.equal(result.weeklyDelta, null);
  const markup = context.analyticsWeeklyComparison(result);
  assert.match(markup, /Sem avaliações/);
  assert.match(markup, /Histórico insuficiente/);
  assert.doesNotMatch(markup, /-100%/);
});

test("dias locais não se deslocam na mudança de horário de verão", () => {
  const result = context.analyticsCalendarWeeks([
    { timestamp: new Date(2025, 2, 9, 23, 59).getTime(), nivel: "Regular" },
    { timestamp: new Date(2025, 2, 10, 0, 1).getTime(), nivel: "Ótimo" }
  ], new Date(2025, 2, 10, 12));
  assert.equal(result.previousWeekSatisfaction, 2);
  assert.equal(result.currentWeekSatisfaction, 4);
});
