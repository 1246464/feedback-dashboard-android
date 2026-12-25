const { normalize } = require("./accounts");

const dayMs = 86_400_000;
const windows = [
  [360, 540, "Café da manhã"], [540, 840, "Almoço"], [840, 1020, "Lanche"],
  [1020, 1200, "Jantar"], [1200, 1440, "Ceia"]
];

function operationalClock(time, zone = "America/Sao_Paulo") {
  let formatter;
  const style = { year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", hourCycle: "h23" };
  try {
    formatter = new Intl.DateTimeFormat("en-CA", { ...style, timeZone: zone || "America/Sao_Paulo" });
  } catch {
    formatter = new Intl.DateTimeFormat("en-CA", { ...style, timeZone: "America/Sao_Paulo" });
  }
  const parts = Object.fromEntries(formatter.formatToParts(time).map(({ type, value }) => [type, value]));
  const minute = Number(parts.hour) * 60 + Number(parts.minute);
  const meal = windows.find(([start, end]) => minute >= start && minute < end);
  return { date: [parts.year, parts.month, parts.day].join("-"), minute, meal: meal?.[2], mealEnd: meal?.[1] };
}

function workHours(value) {
  const match = /^(\d{1,2})(?::(\d{2}))?\s*[-–]\s*(\d{1,2})(?::(\d{2}))?$/.exec(String(value ?? "").trim());
  if (!match) return null;
  const [, sh, sm = 0, eh, em = 0] = match;
  const start = Number(sh) * 60 + Number(sm);
  const end = Number(eh) * 60 + Number(em);
  if (sh > 23 || eh > 23 || sm > 59 || em > 59 || start === end) return null;
  return { start, end };
}

function dateNumber(value) {
  if (!/^\d{4}-\d\d-\d\d$/.test(value || "")) return NaN;
  const time = Date.parse(value + "T00:00:00Z");
  return Number.isFinite(time) && new Date(time).toISOString().slice(0, 10) === value ? time / dayMs : NaN;
}

const dutyCode = (value) => /^(?:plantao_)?([ab])$/.exec(normalize(value))?.[1];

function censusWindow(profile, alert, now = Date.now()) {
  const clock = operationalClock(now, alert.zone);
  if (clock.date !== alert.date || clock.meal !== alert.meal || !Number.isFinite(clock.mealEnd)) return 0;
  const hours = workHours(profile.horario || profile.turno);
  if (!hours) return 0;
  const { start, end } = hours;
  const overnight = start > end;
  const lateNight = overnight && clock.minute < end;
  if (!(lateNight || (clock.minute >= start && (overnight || clock.minute < end)))) return 0;
  const dutyDay = dateNumber(clock.date) - (lateNight ? 1 : 0);
  const weekday = new Date(dutyDay * dayMs).getUTCDay();
  const fiveByTwo = normalize(profile.escala) === "5x2" || normalize(profile.cargo) === "copeira_5x2" ||
    (start === 420 && end === 1020);
  const staffDuty = dutyCode(profile.plantao);
  if (fiveByTwo) {
    if (weekday < 1 || weekday > 5) return 0;
  } else {
    const reference = dutyCode(alert.reference?.plantao);
    const referenceDay = dateNumber(alert.reference?.data);
    if (!staffDuty || !reference || !Number.isFinite(referenceDay) ||
        ((dutyDay - referenceDay) % 2 === 0) !== (staffDuty === reference)) return 0;
  }
  const requiredDuty = dutyCode(alert.duty);
  const requiredHours = workHours(alert.duty);
  if (requiredDuty && (fiveByTwo || requiredDuty !== staffDuty)) return 0;
  if (requiredHours && (requiredHours.start !== start || requiredHours.end !== end)) return 0;
  const label = normalize(alert.duty);
  if (label === "5x2" && !fiveByTwo) return 0;
  if (!requiredDuty && !requiredHours && !["", "nao_informado", "n_a", "5x2"].includes(label)) return 0;
  const dutyEnd = overnight && !lateNight ? end + 1440 : end;
  return Math.max(0, (Math.min(clock.mealEnd, dutyEnd) - clock.minute) * 60_000 - (now % 60_000));
}

module.exports = { censusWindow, operationalClock };
