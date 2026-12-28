const managers = new Set(["gerente", "admin", "administrador"]);
const key = value => typeof value === "string" && value.length <= 128 && /^[^.#$\[\]/\u0000-\u001f\u007f]+$/.test(value);
const normalize = value => String(value ?? "").normalize("NFD").replace(/\p{Diacritic}/gu, "")
  .trim().toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
const active = profile => profile?.ativo === true && profile.excluido !== true;
const manager = profile => profile?.tipo === "admin" || managers.has(normalize(profile?.cargo));
const permission = (profile, field, fallback) =>
  (profile?.permissoes?.[field] ?? profile?.permissions?.[field] ?? fallback) === true;

module.exports = { active, key, manager, managers, normalize, permission };
