const services = [
  [360, 540, "Café da manhã", "cafe", "09:00"],
  [660, 720, "Almoço", "almoco", "12:00"],
  [900, 900, "Lanche", "lanche", "15:00"],
  [1080, 1140, "Jantar", "jantar", "19:00"],
  [1260, 1260, "Ceia", "ceia", "21:00"]
];
const meals = services.map(([, , name, field, time]) => [name, field, time]);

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
  const index = services.findLastIndex(([start]) => minute >= start);
  return { date: [parts.year, parts.month, parts.day].join("-"), minute,
    meal: services[index]?.[2] || null, mealEnd: index < 0 ? 0 : services[index + 1]?.[0] || 1440 };
}

function upcomingMeal(name, clock) {
  if (!Number.isInteger(clock?.minute)) return true;
  const meal = services.find((entry) => entry[2] === name);
  return Boolean(meal && clock.minute <= meal[1]);
}

function currentOrFutureMeal(name, clock) {
  if (!Number.isInteger(clock?.minute)) return true;
  const index = services.findIndex((entry) => entry[2] === name);
  const current = services.findIndex((entry) => entry[2] === clock.meal);
  return index >= 0 && index >= current;
}

module.exports = { operationalClock, upcomingMeal, currentOrFutureMeal, meals };
