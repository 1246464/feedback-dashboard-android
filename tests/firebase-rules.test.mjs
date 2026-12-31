import fs from "node:fs";
import assert from "node:assert/strict";
import { after, before, beforeEach, describe, test } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment
} from "@firebase/rules-unit-testing";
import {
  equalTo,
  get,
  orderByChild,
  push,
  query,
  ref,
  set,
  update
} from "firebase/database";

const projectId = "demo-menugestor-rules";
const empresaA = "empresa_a";
const empresaB = "empresa_b";
let env;

function profile(overrides = {}) {
  return {
    empresaId: empresaA,
    email: "usuario@empresa.test",
    nome: "Usuário",
    ativo: true,
    excluido: false,
    tipo: "usuario",
    cargo: "USUARIO_COMUM",
    funcionario: false,
    unidadeId: "unidade_a",
    unidadeCodigo: "UA",
    unidadeNome: "Unidade A",
    setor: "Maternidade",
    setorId: "maternidade",
    permissoes: {},
    ...overrides
  };
}

function request(overrides = {}) {
  return {
    id: "req_1",
    protocolo: "SR-TESTE-001",
    empresaId: empresaA,
    unidadeId: "unidade_a",
    unidadeNome: "Unidade A",
    setorId: "maternidade",
    setorNome: "Maternidade",
    plantao: "07:00-19:00",
    refeicao: "Almoço",
    dataServico: "2026-08-27",
    beneficiarioNome: "Paciente Teste",
    beneficiarioIdade: 35,
    localTipo: "Leito",
    local: "Leito 12",
    dieta: "Geral",
    observacao: "",
    acompanhante: false,
    acompanhanteNome: "",
    acompanhanteIdade: 0,
    quantidadeRefeicoes: 1,
    aprovacaoObrigatoria: true,
    status: "PENDENTE_APROVACAO",
    criadoPor: "solicitante_a",
    criadoPorNome: "Solicitante A",
    criadoEm: 1000,
    atualizadoEm: 1000,
    ...overrides
  };
}

function db(uid, email, claims = {}) {
  return env.authenticatedContext(uid, { email, email_verified: true, ...claims }).database();
}

async function seed() {
  await env.withSecurityRulesDisabled(async (context) => {
    await set(ref(context.database()), {
      codigosAtivacao: {
        CODIGO_VALIDO: {
          ativo: true,
          usado: false,
          plano: "Profissional",
          valorPlano: "297",
          emailResponsavel: "novo@empresa.test",
          criadoPor: "backend",
          clienteId: "cliente_novo"
        },
        CODIGO_OUTRO_EMAIL: {
          ativo: true,
          usado: false,
          plano: "Profissional",
          valorPlano: "297",
          emailResponsavel: "correto@empresa.test",
          criadoPor: "backend",
          clienteId: "cliente_correto"
        }
      },
      codigosEmpresa: {
        CADASTRO_A: {
          empresaId: empresaA,
          empresaNome: "Empresa A",
          ativo: true,
          criadoPor: "admin_a"
        }
      },
      usuarios: {
        admin_a: profile({ email: "admin@a.test", tipo: "admin", cargo: "GERENTE", funcionario: true }),
        comum_a: profile({ email: "comum@a.test" }),
        bloqueado_a: profile({ email: "bloqueado@a.test", ativo: false }),
        estoque_a: profile({ email: "estoque@a.test", cargo: "Estoquista", funcionario: true, permissoes: { estoque: true } }),
        solicitante_a: profile({ email: "solicitante@a.test", funcionario: true }),
        solicitante_errado: profile({ email: "recepcao@a.test", setor: "Recepção", setorId: "recepcao", funcionario: true }),
        medico_a: profile({ email: "medico@a.test", cargo: "Médico", funcionario: true, permissoes: { solicitacoesRefeicaoAprovar: true } }),
        medico_unidade_b: profile({ email: "medico-b@a.test", cargo: "Médico", funcionario: true, unidadeId: "unidade_b", permissoes: { solicitacoesRefeicaoAprovar: true } }),
        copeira_a: profile({ email: "copeira@a.test", cargo: "Copeira", funcionario: true, plantao: "07:00-19:00", permissoes: { solicitacoesRefeicaoAtender: true } }),
        admin_b: profile({ empresaId: empresaB, email: "admin@b.test", tipo: "admin", cargo: "GERENTE", funcionario: true, unidadeId: "unidade_b" }),
        medico_b: profile({ empresaId: empresaB, email: "medico@b.test", cargo: "Médico", funcionario: true, unidadeId: "unidade_b", permissoes: { solicitacoesRefeicaoAprovar: true } })
      },
      funcionarios: {},
      empresas: {
        [empresaA]: {
          id: empresaA,
          nome: "Empresa A",
          ativo: true,
          usuarios: {
            admin_a: profile({ email: "admin@a.test", tipo: "admin", cargo: "GERENTE", funcionario: true }),
            comum_a: profile({ email: "comum@a.test" })
          },
          funcionarios: {},
          unidades: { unidade_a: { id: "unidade_a", nome: "Unidade A", ativo: true } },
          configuracoes: {
            solicitacoesRefeicao: {
              ativo: true,
              exigirAprovacaoClinica: true,
              setores: {
                maternidade: { nome: "Maternidade", criar: true, ativo: true },
                recepcao: { nome: "Recepção", criar: false, ativo: true }
              }
            }
          },
          cardapios: { "2026-08-27": { pratoPrincipal: "Frango" } },
          ingredientes: {},
          comentarios: { "2026-08-27": { c1: { userId: "comum_a", texto: "Privado" } } },
          auditoriaUsuarios: {}
        },
        [empresaB]: {
          id: empresaB,
          nome: "Empresa B",
          ativo: true,
          usuarios: {},
          unidades: { unidade_b: { id: "unidade_b", nome: "Unidade B", ativo: true } },
          cardapios: { "2026-08-27": { pratoPrincipal: "Peixe" } }
        }
      },
      solicitacoesRefeicaoEmpresas: {
        [empresaA]: {
          req_pendente: request({ id: "req_pendente", status: "PENDENTE_APROVACAO", criadoPor: "solicitante_a" }),
          req_aprovada: request({ id: "req_aprovada", status: "APROVADA", criadoPor: "solicitante_a" }),
          req_unidade_b: request({ id: "req_unidade_b", unidadeId: "unidade_b", status: "PENDENTE_APROVACAO" })
        }
      },
      censosAlimentaresEmpresas: {
        [empresaA]: {
          "2026-08-27": {
            censo_a: {
              id: "censo_a", empresaId: empresaA, unidadeId: "unidade_a", unidadeNome: "Unidade A",
              data: "2026-08-27", setorId: "maternidade", setorNome: "Maternidade", leito: "M-01",
              pessoaTipo: "PACIENTE", nomeExibicao: "Paciente 01", identificadorOrigem: "P-01",
              refeicao: "Almoço", horarioPrevisto: "11:30", plantao: "07:00-19:00", dieta: "Geral",
              status: "PENDENTE", origem: "GOOGLE_SHEETS", chaveOrigem: "linha-2", sincronizadoEm: 1000
            },
            censo_b: {
              id: "censo_b", empresaId: empresaA, unidadeId: "unidade_b", unidadeNome: "Unidade B",
              data: "2026-08-27", setorId: "internacao", setorNome: "Internação", leito: "I-02",
              pessoaTipo: "ACOMPANHANTE", nomeExibicao: "Acompanhante 02", identificadorOrigem: "A-02",
              refeicao: "Almoço", horarioPrevisto: "11:30", plantao: "07:00-19:00", dieta: "Geral",
              status: "PENDENTE", origem: "GOOGLE_SHEETS", chaveOrigem: "linha-3", sincronizadoEm: 1000
            }
          }
        }
      },
      notificacoesSolicitacoesRefeicao: { [empresaA]: {} }
    });
  });
}

before(async () => {
  env = await initializeTestEnvironment({
    projectId,
    database: { rules: fs.readFileSync("database.rules.json", "utf8") }
  });
});

beforeEach(seed);
after(async () => env?.cleanup());

describe("isolamento de empresa e bloqueio", () => {
  test("administrador ativo lê módulos autorizados sem leitura irrestrita na raiz", async () => {
    await assertFails(get(ref(db("admin_a", "admin@a.test"), `empresas/${empresaA}`)));
    await assertSucceeds(get(ref(db("admin_a", "admin@a.test"), `empresas/${empresaA}/usuarios`)));
  });

  test("usuário comum lê cardápio, mas não o nó inteiro nem usuários", async () => {
    const common = db("comum_a", "comum@a.test");
    await assertSucceeds(get(ref(common, `empresas/${empresaA}/cardapios`)));
    await assertFails(get(ref(common, `empresas/${empresaA}`)));
    await assertFails(get(ref(common, `empresas/${empresaA}/usuarios`)));
  });

  test("usuário de outra empresa não lê dados", async () => {
    await assertFails(get(ref(db("admin_b", "admin@b.test"), `empresas/${empresaA}/cardapios`)));
  });

  test("conta bloqueada não usa módulos da empresa", async () => {
    const blocked = db("bloqueado_a", "bloqueado@a.test");
    await assertFails(get(ref(blocked, `empresas/${empresaA}/cardapios`)));
    await assertFails(set(ref(blocked, `empresas/${empresaA}/reservas/2026-08-27/r1`), {
      userId: "bloqueado_a", data: "2026-08-27", statusReserva: "ATIVA"
    }));
  });
});

describe("identidade e administração de usuários", () => {
  test("usuário atualiza nome e token, mas não cargo, unidade ou permissões", async () => {
    const common = db("comum_a", "comum@a.test");
    await assertSucceeds(update(ref(common, "usuarios/comum_a"), { nome: "Nome atualizado", fcmToken: "token" }));
    await assertFails(update(ref(common, "usuarios/comum_a"), { cargo: "GERENTE" }));
    await assertFails(update(ref(common, "usuarios/comum_a"), { unidadeId: "unidade_b" }));
    await assertFails(update(ref(common, "usuarios/comum_a"), { permissoes: { financeiro: true } }));
  });

  test("admin altera usuário da própria empresa, mas não captura usuário externo", async () => {
    const admin = db("admin_a", "admin@a.test");
    await assertSucceeds(update(ref(admin, "usuarios/comum_a"), { ativo: false }));
    await assertFails(update(ref(admin, "usuarios/admin_b"), { empresaId: empresaA, ativo: false }));
  });

  test("cadastro comum exige código da empresa e não permite autopromoção", async () => {
    const newUser = db("novo_comum", "novo@a.test");
    await assertSucceeds(set(ref(newUser, "usuarios/novo_comum"), profile({
      email: "novo@a.test", codigoCadastro: "CADASTRO_A"
    })));
    await assertFails(set(ref(db("novo_admin", "admin-falso@a.test"), "usuarios/novo_admin"), profile({
      email: "admin-falso@a.test", codigoCadastro: "CADASTRO_A", tipo: "admin", cargo: "GERENTE", funcionario: true
    })));
  });
});

describe("provisionamento e códigos", () => {
  test("cliente comum não cria código de ativação", async () => {
    await assertFails(set(ref(db("comum_a", "comum@a.test"), "codigosAtivacao/NOVO"), {
      ativo: true, usado: false, plano: "Profissional", valorPlano: "297",
      emailResponsavel: "comum@a.test", criadoPor: "comum_a"
    }));
  });

  test("backend com claim cria código e o responsável correto o consome uma vez", async () => {
    const platform = db("plataforma", "plataforma@menu.test", { platformAdmin: true });
    await assertSucceeds(set(ref(platform, "codigosAtivacao/CODIGO_BACKEND"), {
      ativo: true, usado: false, plano: "Profissional", valorPlano: "297",
      emailResponsavel: "comprador@empresa.test", criadoPor: "plataforma"
    }));
    const buyer = db("comprador", "comprador@empresa.test");
    await assertSucceeds(update(ref(buyer, "codigosAtivacao/CODIGO_BACKEND"), {
      ativo: false, usado: true, usadoPor: "comprador", empresaId: "empresa_nova"
    }));
    await assertFails(update(ref(buyer, "codigosAtivacao/CODIGO_BACKEND"), { usadoEm: 2000 }));
  });

  test("e-mail diferente não consome código e conta comum não cria empresa livremente", async () => {
    await assertFails(update(ref(db("intruso", "intruso@empresa.test"), "codigosAtivacao/CODIGO_OUTRO_EMAIL"), {
      ativo: false, usado: true, usadoPor: "intruso", empresaId: "empresa_intrusa"
    }));
    await assertFails(set(ref(db("intruso", "intruso@empresa.test"), "codigosEmpresa/CODIGO_INTRUSO"), {
      empresaId: empresaA, empresaNome: "Empresa A", ativo: true, criadoPor: "intruso",
      codigoAtivacao: "CODIGO_VALIDO"
    }));
    await assertFails(set(ref(db("intruso", "intruso@empresa.test"), "empresas/empresa_intrusa"), {
      id: "empresa_intrusa", nome: "Empresa Intrusa", criadoPor: "intruso", usuarios: {}
    }));
  });

  test("somente o responsável do código gera os códigos iniciais da empresa", async () => {
    const owner = db("novo_owner", "novo@empresa.test");
    await assertSucceeds(set(ref(owner, "codigosEmpresa/CADASTRO_NOVO"), {
      empresaId: "empresa_nova", empresaNome: "Empresa Nova", ativo: true,
      criadoPor: "novo_owner", codigoAtivacao: "CODIGO_VALIDO"
    }));
    await assertSucceeds(set(ref(owner, "codigosUnidades/CADASTRO_NOVO"), {
      empresaId: "empresa_nova", unidadeId: "matriz", unidadeCodigo: "CADASTRO_NOVO",
      unidadeNome: "Matriz", ativo: true, criadoPor: "novo_owner", codigoAtivacao: "CODIGO_VALIDO"
    }));
  });

  test("código válido permite criar somente a empresa inicial vinculada ao responsável", async () => {
    const owner = db("novo_owner", "novo@empresa.test");
    const ownerProfile = profile({
      empresaId: "empresa_nova", email: "novo@empresa.test", tipo: "admin",
      cargo: "GERENTE", funcionario: true, codigoAtivacao: "CODIGO_VALIDO"
    });
    await assertSucceeds(set(ref(owner, "empresas/empresa_nova"), {
      id: "empresa_nova", nome: "Empresa Nova", criadoPor: "novo_owner",
      codigoAtivacao: "CODIGO_VALIDO", usuarios: { novo_owner: ownerProfile }
    }));
  });
});

describe("módulos operacionais", () => {
  test("estoquista autorizado movimenta estoque; usuário comum não", async () => {
    await assertSucceeds(set(ref(db("estoque_a", "estoque@a.test"), `empresas/${empresaA}/ingredientes/arroz`), {
      nome: "Arroz", unidadeId: "unidade_a", estoque: 10
    }));
    await assertFails(set(ref(db("comum_a", "comum@a.test"), `empresas/${empresaA}/ingredientes/feijao`), {
      nome: "Feijão", unidadeId: "unidade_a", estoque: 10
    }));
  });

  test("comentários ficam restritos aos perfis de qualidade e administração", async () => {
    await assertFails(get(ref(db("comum_a", "comum@a.test"), `empresas/${empresaA}/comentarios`)));
    await assertSucceeds(get(ref(db("admin_a", "admin@a.test"), `empresas/${empresaA}/comentarios`)));
  });

  test("auditoria é somente acrescentável", async () => {
    const admin = db("admin_a", "admin@a.test");
    const auditRef = ref(admin, `empresas/${empresaA}/auditoriaUsuarios/a1`);
    await assertSucceeds(set(auditRef, {
      action: "USUARIO_BLOQUEADO", targetUid: "comum_a", actorUid: "admin_a",
      createdAt: 1000, empresaId: empresaA
    }));
    await assertFails(update(auditRef, { action: "ALTERADO" }));
  });
});

describe("solicitações de refeições", () => {
  test("somente setor habilitado cria solicitação", async () => {
    await assertSucceeds(set(ref(db("solicitante_a", "solicitante@a.test"), `solicitacoesRefeicaoEmpresas/${empresaA}/req_1`), request()));
    await assertFails(set(ref(db("solicitante_errado", "recepcao@a.test"), `solicitacoesRefeicaoEmpresas/${empresaA}/req_2`), request({
      id: "req_2", criadoPor: "solicitante_errado", setorId: "recepcao", setorNome: "Recepção"
    })));
  });

  test("um novo setor libera a solicitação e respeita bloqueios individuais e do módulo", async () => {
    const requester = db("solicitante_errado", "recepcao@a.test");
    const profilePath = "usuarios/solicitante_errado";
    const configPath = "empresas/" + empresaA + "/configuracoes/solicitacoesRefeicao";
    const path = "solicitacoesRefeicaoEmpresas/" + empresaA;
    const newRequest = (id) => request({ id, criadoPor: "solicitante_errado", setorId: "pediatria", setorNome: "Pediatria" });
    const configure = (data) => env.withSecurityRulesDisabled((context) => update(ref(context.database()), data));
    await configure({
      [profilePath + "/setor"]: "Pediatria",
      [configPath + "/setores/pediatria"]: { nome: "Pediatria", criar: true, ativo: true }
    });
    await assertSucceeds(set(ref(requester, path + "/novo_setor"), newRequest("novo_setor")));
    await configure({ [profilePath + "/permissions/solicitacoesRefeicaoCriar"]: false });
    await assertFails(set(ref(requester, path + "/legado_bloqueado"), newRequest("legado_bloqueado")));
    await configure({ [profilePath + "/permissions/solicitacoesRefeicaoCriar"]: null, [configPath + "/ativo"]: false });
    await assertFails(set(ref(requester, path + "/modulo_inativo"), newRequest("modulo_inativo")));
  });

  test("usuário comum com permissão individual envia extras com ou sem aprovação clínica", async () => {
    const user = db("comum_a", "comum@a.test");
    const requests = "solicitacoesRefeicaoEmpresas/" + empresaA;
    const configure = (data) => env.withSecurityRulesDisabled((context) => update(ref(context.database()), data));
    await configure({ "usuarios/comum_a/permissoes/solicitacoesRefeicaoCriar": true });
    const payload = request({ id: "req_comum", criadoPor: "comum_a",
      setorId: "recepcao", setorNome: "Recepção", beneficiarioIdade: 0 });
    await assertFails(set(ref(user, requests + "/nome_curto"), { ...payload, id: "nome_curto", beneficiarioNome: "AB" }));
    await assertFails(set(ref(user, requests + "/idade_invalida"), { ...payload, id: "idade_invalida", beneficiarioIdade: 131 }));
    await assertSucceeds(set(ref(user, requests + "/req_comum"), payload));
    const automatic = { ...payload, id: "req_automatico", status: "APROVADA",
      aprovacaoObrigatoria: false, aprovadoPor: "sistema", aprovadoEm: 1000 };
    const automaticRef = ref(user, requests + "/req_automatico");
    await assertFails(set(automaticRef, automatic));
    await configure({ ["empresas/" + empresaA + "/configuracoes/solicitacoesRefeicao/exigirAprovacaoClinica"]: false });
    await assertSucceeds(set(automaticRef, automatic));
  });

  test("médico consulta e aprova somente a própria unidade", async () => {
    const doctor = db("medico_a", "medico@a.test");
    await assertSucceeds(get(query(ref(doctor, `solicitacoesRefeicaoEmpresas/${empresaA}`), orderByChild("unidadeId"), equalTo("unidade_a"))));
    await assertFails(get(ref(doctor, `solicitacoesRefeicaoEmpresas/${empresaA}`)));
    const pending = ref(doctor, `solicitacoesRefeicaoEmpresas/${empresaA}/req_pendente`);
    const history = push(ref(doctor, `solicitacoesRefeicaoEmpresas/${empresaA}/req_pendente/historico`));
    await assertSucceeds(update(pending, {
      status: "APROVADA", atualizadoPor: "medico_a", atualizadoEm: 2000,
      aprovadoPor: "medico_a", aprovadoPorNome: "Médico A", aprovadoEm: 2000,
      [`historico/${history.key}`]: {
        status: "APROVADA", responsavelUid: "medico_a", responsavelNome: "Médico A", criadoEm: 2000
      }
    }));
    assert.equal((await assertSucceeds(get(history))).val().status, "APROVADA");
  });

  test("não permite atribuir uma decisão a outro funcionário", async () => {
    const doctor = db("medico_a", "medico@a.test");
    await assertFails(update(ref(doctor, `solicitacoesRefeicaoEmpresas/${empresaA}/req_pendente`), {
      status: "APROVADA", atualizadoPor: "medico_a", atualizadoEm: 2000,
      aprovadoPor: "admin_a", aprovadoPorNome: "Administrador", aprovadoEm: 2000
    }));
  });

  test("médico de outra unidade e copeira não pulam etapas", async () => {
    const doctorA = db("medico_a", "medico@a.test");
    const doctorB = db("medico_unidade_b", "medico-b@a.test");
    await assertFails(update(ref(doctorA, `solicitacoesRefeicaoEmpresas/${empresaA}/req_unidade_b`), { status: "APROVADA" }));
    await assertFails(update(ref(doctorB, `solicitacoesRefeicaoEmpresas/${empresaA}/req_pendente`), { status: "APROVADA" }));
    const attendant = db("copeira_a", "copeira@a.test");
    await assertFails(update(ref(attendant, `solicitacoesRefeicaoEmpresas/${empresaA}/req_unidade_b`), { status: "SERVIDA" }));
    await assertSucceeds(update(ref(attendant, `solicitacoesRefeicaoEmpresas/${empresaA}/req_aprovada`), {
      status: "EM_PREPARO", atualizadoPor: "copeira_a", atualizadoEm: 2000,
      atendidoPor: "copeira_a", atendidoPorNome: "Copeira A", atendimentoEm: 2000
    }));
  });

  test("evento de notificação não aceita dados pessoais nem alteração posterior", async () => {
    const requester = db("solicitante_a", "solicitante@a.test");
    await assertSucceeds(set(ref(requester, `solicitacoesRefeicaoEmpresas/${empresaA}/req_evento`), request({ id: "req_evento" })));
    const eventRef = push(ref(requester, `notificacoesSolicitacoesRefeicao/${empresaA}`));
    const event = {
      id: eventRef.key, solicitacaoId: "req_evento", empresaId: empresaA,
      unidadeId: "unidade_a", setorId: "maternidade", plantao: "07:00-19:00",
      refeicao: "Almoço", status: "PENDENTE_APROVACAO", criadoPor: "solicitante_a",
      criadoEm: 1000, processada: false
    };
    await assertSucceeds(set(eventRef, event));
    const unsafeEventRef = push(ref(requester, `notificacoesSolicitacoesRefeicao/${empresaA}`));
    await assertFails(set(unsafeEventRef, { ...event, id: unsafeEventRef.key, beneficiarioNome: "Não pode vazar" }));
    await assertFails(update(eventRef, { processada: true }));
  });
});

test("gestor publica horários que o usuário comum consegue ler na própria empresa", async () => {
  const path = "empresas/" + empresaA + "/unidades/unidade_a/regrasOperacionais/refeicoes/almoco";
  const janela = { servicoInicio: "12:30", reservaFim: "13:30", avaliacaoInicio: "13:00" };
  await assertSucceeds(set(ref(db("admin_a", "admin@a.test"), path), janela));
  const result = await assertSucceeds(get(ref(db("comum_a", "comum@a.test"), path)));
  assert.deepEqual(result.val(), janela);
  await assertFails(get(ref(db("medico_b", "medico@b.test"), path)));
});

describe("censo alimentar", () => {
  const censusPath = `censosAlimentaresEmpresas/${empresaA}/2026-08-27`;

  test("censo da Maternidade pode ser consultado pelo código da unidade vinculado ao perfil", async () => {
    const path = "censosAlimentaresEmpresas/" + empresaA + "/2026-08-27";
    await env.withSecurityRulesDisabled((context) => update(ref(context.database(), path + "/censo_a"), {
      unidadeId: "UA", setorId: "maternidade", setorNome: "Maternidade"
    }));
    const census = ref(db("copeira_a", "copeira@a.test"), path);
    const results = await assertSucceeds(get(query(census, orderByChild("unidadeId"), equalTo("UA"))));
    assert.equal(results.child("censo_a/setorNome").val(), "Maternidade");
    await assertFails(get(query(census, orderByChild("unidadeId"), equalTo("unidade_b"))));
  });

  test("gestor consulta o censo completo e usuário comum não acessa", async () => {
    await assertSucceeds(get(ref(db("admin_a", "admin@a.test"), censusPath)));
    await assertFails(get(ref(db("comum_a", "comum@a.test"), censusPath)));
  });

  test("copeira consulta somente a própria unidade", async () => {
    const attendant = db("copeira_a", "copeira@a.test");
    await assertSucceeds(get(query(ref(attendant, censusPath), orderByChild("unidadeId"), equalTo("unidade_a"))));
    await assertFails(get(ref(attendant, censusPath)));
    await assertFails(get(ref(attendant, `${censusPath}/censo_b`)));
  });

  test("copeira registra serviço sem alterar dados do paciente", async () => {
    const attendant = db("copeira_a", "copeira@a.test");
    const record = ref(attendant, `${censusPath}/censo_a`);
    await assertSucceeds(update(record, {
      status: "SERVIDO", atualizadoPor: "copeira_a", atualizadoEm: 2000,
      servidoPor: "copeira_a", servidoEm: 2000
    }));
    await assertFails(update(record, {
      nomeExibicao: "Nome adulterado", atualizadoPor: "copeira_a", atualizadoEm: 3000
    }));
  });

  test("dados pendentes bloqueiam o atendimento enquanto o complemento é registrado pelo servidor", async () => {
    const path = `${censusPath}/censo_a`;
    const attendant = ref(db("copeira_a", "copeira@a.test"), path);
    const served = { status: "SERVIDO", atualizadoPor: "copeira_a", atualizadoEm: 3000,
      servidoPor: "copeira_a", servidoEm: 3000 };
    await env.withSecurityRulesDisabled((context) => update(ref(context.database(), path), {
      status: "DADOS_PENDENTES", dieta: "", dadosFaltantes: ["dieta"]
    }));
    await assertFails(update(attendant, served));
    await assertFails(update(attendant, { dieta: "Geral", status: "PENDENTE" }));
    await env.withSecurityRulesDisabled((context) => update(ref(context.database(), path), {
      status: "PENDENTE", dieta: "Geral", dadosFaltantes: null,
      complementoCenso: { uid: "copeira_a", em: 2500, campos: { dieta: "Geral" } }
    }));
    await assertFails(update(attendant, { complementoCenso: null }));
    await assertSucceeds(update(attendant, served));
  });

  test("clientes não podem forjar um evento de notificação do censo", async () => {
    const admin = db("admin_a", "admin@a.test");
    await assertFails(set(ref(admin, "censoMonitores/job-ficticio"), { dueAt: 1 }));
    await assertFails(update(ref(admin, `${censusPath}/censo_a`), { alertaCensoEm: 5000 }));
  });

  test("copeira não atualiza censo de outra unidade", async () => {
    await assertFails(update(ref(db("copeira_a", "copeira@a.test"), `${censusPath}/censo_b`), {
      status: "SERVIDO", atualizadoPor: "copeira_a", atualizadoEm: 2000,
      servidoPor: "copeira_a", servidoEm: 2000
    }));
  });
});


test("etapa 2: revogar aprovação bloqueia médico mesmo com cargo padrão", async () => {
  await env.withSecurityRulesDisabled(ctx => update(ref(ctx.database(), 'usuarios/medico_a/permissoes'), {solicitacoesRefeicaoAprovar:false}));
  const d=db('medico_a','medico@a.test');
  await assertFails(get(query(ref(d,'solicitacoesRefeicaoEmpresas/empresa_a'),orderByChild('unidadeId'),equalTo('unidade_a'))));
  await assertFails(update(ref(d,'solicitacoesRefeicaoEmpresas/empresa_a/req_pendente'), {status:'APROVADA',atualizadoPor:'medico_a',atualizadoEm:2000,aprovadoPor:'medico_a',aprovadoPorNome:'Médico A',aprovadoEm:2000}));
});
test("etapa 2: unidade adicional autoriza ação clínica sem permitir outras unidades", async () => {
  await env.withSecurityRulesDisabled(ctx => update(ref(ctx.database(), 'usuarios/medico_unidade_b'), {unidadesAcesso:{unidade_a:true}}));
  const d=db('medico_unidade_b','medico-b@a.test');
  await assertSucceeds(update(ref(d,'solicitacoesRefeicaoEmpresas/empresa_a/req_pendente'), {status:'APROVADA',atualizadoPor:'medico_unidade_b',atualizadoEm:2000,aprovadoPor:'medico_unidade_b',aprovadoPorNome:'Médico B',aprovadoEm:2000}));
});
test("etapa 2: negar módulo censo prevalece sobre atender habilitado", async () => {
  await env.withSecurityRulesDisabled(ctx => update(ref(ctx.database(), 'usuarios/copeira_a/permissoes'), {censoAlimentar:false,censoAlimentarAtender:true}));
  const d=db('copeira_a','copeira@a.test');
  await assertFails(get(query(ref(d,'censosAlimentaresEmpresas/empresa_a/2026-08-27'),orderByChild('unidadeId'),equalTo('unidade_a'))));
  await assertFails(update(ref(d,'censosAlimentaresEmpresas/empresa_a/2026-08-27/censo_a'),{status:'SERVIDO',atualizadoPor:'copeira_a',atualizadoEm:2000,servidoPor:'copeira_a',servidoEm:2000}));
});
