import fs from "node:fs";
import { after, before, test } from "node:test";
import { initializeTestEnvironment, assertFails } from "@firebase/rules-unit-testing";
import { get, ref, set, update } from "firebase/database";

let environment;
before(async () => {
  if (process.env.FIREBASE_DATABASE_EMULATOR_HOST !== "127.0.0.1:9105") throw Error("Use the local emulator.");
  environment = await initializeTestEnvironment({
    projectId: "demo-menugestor-rules",
    database: { rules: fs.readFileSync("database.rules.json", "utf8") }
  });
  await environment.clearDatabase();
  await environment.withSecurityRulesDisabled(context => set(ref(context.database()), {
    usuarios: {
      manager: { ativo: true, empresaId: "unit", tipo: "admin", cargo: "GERENTE", funcionario: true, email: "manager@example.test" },
      removed: { ativo: false, empresaId: "unit", excluido: true, exclusaoDefinitiva: true }
    },
    accountDeletions: { removed: { uid: "removed", empresaId: "unit", solicitadoEm: 1 } },
    pushDevices: { device: { uid: "manager", empresaId: "unit", token: "synthetic" } }
  }));
});
after(async () => environment?.cleanup());

test("a exclusão definitiva, a fila privada e os registros de push são gerenciados pelo servidor", async () => {
  const database = environment.authenticatedContext("manager", { email_verified: true }).database();
  await assertFails(update(ref(database, "usuarios/removed"), {
    ativo: true, excluido: false, email: "account@example.test", cargo: "GERENTE", tipo: "admin", funcionario: true
  }));
  await assertFails(get(ref(database, "pushDevices/device")));
  await assertFails(set(ref(database, "pushDevices/new"), { uid: "manager" }));
  await assertFails(get(ref(database, "accountDeletions/removed")));
  await assertFails(update(ref(database, "accountDeletions/removed"), { solicitadoEm: 2 }));
});
