async function allowsPackage(db, company, module) {
  const assignment = (await db.ref(`assinaturasMenuGestor/${company}`).get()).val();
  if (!assignment) return true;
  const enabled = (await db.ref(`pacotesMenuGestor/${assignment}/modulos/${module}`).get()).val();
  return enabled === true;
}

module.exports = { allowsPackage };
