import { initializeApp } from "https://www.gstatic.com/firebasejs/10.12.5/firebase-app.js";
import {
  createUserWithEmailAndPassword,
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signOut
} from "https://www.gstatic.com/firebasejs/10.12.5/firebase-auth.js";
import {
  get,
  getDatabase,
  ref,
  set
} from "https://www.gstatic.com/firebasejs/10.12.5/firebase-database.js";

const firebaseConfig = {
  apiKey: "AIzaSyDXZImk3GSK6nFfrxddpTbdacdjITrKFj0",
  authDomain: "insights-cardapio.firebaseapp.com",
  databaseURL: "https://insights-cardapio-default-rtdb.firebaseio.com",
  projectId: "insights-cardapio",
  storageBucket: "insights-cardapio.firebasestorage.app",
  messagingSenderId: "978548207212"
};

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getDatabase(app);

const $ = (id) => document.getElementById(id);
const state = {
  uid: null,
  usuario: null,
  data: new Date(),
  turno: "tarde",
  plantaoReferencia: null,
  cardapioVisivel: false,
  reservaAtiva: null
};

function normalizarEmpresaId(empresaId) {
  return String(empresaId || "").trim() || "principal";
}

function empresaPath(node) {
  const empresaId = normalizarEmpresaId(state.usuario?.empresaId);
  return `empresas/${empresaId}/${node}`;
}

const authView = $("authView");
const homeView = $("homeView");
const brandStrip = document.querySelector(".brand-strip");
const loginForm = $("loginForm");
const cadastroForm = $("cadastroForm");
const tabLogin = $("tabLogin");
const tabCadastro = $("tabCadastro");
const statusBox = $("statusBox");
const cardapioBox = $("cardapioBox");

function toDateKey(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function toDateLabel(date) {
  return date.toLocaleDateString("pt-BR");
}

function getTurnoReserva(turno = state.turno) {
  return turno === "noite" ? "JANTA" : "ALMOÇO";
}

function getJanelaReserva(turno = state.turno) {
  return turno === "noite" ? "19:00–22:00" : "06:00–14:00";
}

function getHoraLimiteRetirada(turnoReserva) {
  return turnoReserva === "JANTA" ? "00:00" : "18:00";
}

function isHoje(dataKey) {
  return dataKey === toDateKey(new Date());
}

function estaNoHorarioReserva(turno = state.turno) {
  const hora = new Date().getHours();
  if (turno === "noite") return hora >= 19 && hora < 22;
  return hora >= 6 && hora < 14;
}

function setBusy(button, busy, text) {
  button.disabled = busy;
  if (text) button.textContent = text;
}

function somenteNumeros(valor) {
  return String(valor || "").replace(/\D/g, "");
}

function mensagemErroFirebase(error) {
  const code = error?.code || "";
  const message = String(error?.message || "");
  if (code === "auth/email-already-in-use") return "Este email já está cadastrado. Tente entrar.";
  if (code === "auth/invalid-email") return "Email inválido.";
  if (code === "auth/weak-password") return "A senha precisa ter pelo menos 6 caracteres.";
  if (code === "auth/unauthorized-domain") return "Domínio não autorizado no Firebase Authentication.";
  if (code === "PERMISSION_DENIED" || message.includes("Permission denied")) {
    return "Sem permissão para salvar no banco. Verifique as regras do Firebase.";
  }
  return message || "Erro desconhecido.";
}

function showStatus(message) {
  statusBox.textContent = message;
  statusBox.classList.remove("hidden");
}

function hideStatus() {
  statusBox.classList.add("hidden");
  statusBox.textContent = "";
}

function parseDateKey(dataKey) {
  const [year, month, day] = dataKey.split("-").map(Number);
  return new Date(year, month - 1, day);
}

function normalizarHorario(horario) {
  if (!horario) return null;
  const h = String(horario).trim();
  if (["07:00-17:00", "06:00-18:00", "18:00-06:00"].includes(h)) return h;
  if (/^5x2$/i.test(h)) return "07:00-17:00";
  if (/^manh[aã]$/i.test(h) || h === "06-18" || h === "6-18" || h.includes("Manhã")) return "06:00-18:00";
  if (/^noite$/i.test(h) || h === "18-06" || h === "18-6" || h.includes("Noite")) return "18:00-06:00";
  if (/^0?6:?00?-1?8:?00?$/.test(h)) return "06:00-18:00";
  if (/^0?7:?00?-1?7:?00?$/.test(h)) return "07:00-17:00";
  if (/^1?8:?00?-0?6:?00?$/.test(h)) return "18:00-06:00";
  return null;
}

function normalizarPlantao(plantao) {
  if (!plantao) return null;
  const p = String(plantao).trim().toUpperCase().replace("PLANTÃO", "").replace("PLANTAO", "").trim();
  if (p === "A" || p.includes("A")) return "A";
  if (p === "B" || p.includes("B")) return "B";
  return null;
}

function isDataNoPassado(dataKey) {
  const alvo = parseDateKey(dataKey);
  const hoje = new Date();
  hoje.setHours(0, 0, 0, 0);
  return alvo < hoje;
}

function isDataMuitoLonge(dataKey, dias) {
  const alvo = parseDateKey(dataKey);
  const limite = new Date();
  limite.setHours(0, 0, 0, 0);
  limite.setDate(limite.getDate() + dias);
  return alvo > limite;
}

function calcularPlantaoNaData(dataRef, plantaoRef, dataAlvo) {
  if (!dataRef || !plantaoRef || !dataAlvo) return null;
  const refDate = parseDateKey(dataRef);
  const alvoDate = parseDateKey(dataAlvo);
  const diff = Math.round((alvoDate - refDate) / 86400000);
  const mesmoPlantao = Math.abs(diff) % 2 === 0;
  const refNormalizado = normalizarPlantao(plantaoRef);
  if (!refNormalizado) return null;
  return mesmoPlantao ? refNormalizado : refNormalizado === "A" ? "B" : "A";
}

function podeVerCardapio(usuario, turno, dataKey, plantaoReferencia) {
  const horario = normalizarHorario(usuario?.horario);
  if (!horario || !turno || !dataKey) {
    return { permitido: false, motivo: "Cadastro sem horário válido para aplicar o filtro." };
  }

  if (isDataNoPassado(dataKey)) {
    return { permitido: false, motivo: "Este cardápio já passou e ficou bloqueado para consulta." };
  }

  if (isDataMuitoLonge(dataKey, 7)) {
    return { permitido: false, motivo: "O cardápio fica liberado somente até 7 dias para frente." };
  }

  const turnoEsperado = horario === "18:00-06:00" ? "noite" : "tarde";
  if (turno !== turnoEsperado) {
    return {
      permitido: false,
      motivo: turnoEsperado === "noite"
        ? "Seu cadastro é do turno da noite. O cardápio liberado para você é o jantar."
        : "Seu cadastro é do turno da manhã/5x2. O cardápio liberado para você é o almoço."
    };
  }

  if (horario === "07:00-17:00") {
    const diaSemana = parseDateKey(dataKey).getDay();
    const diaUtil = diaSemana >= 1 && diaSemana <= 5;
    return diaUtil
      ? { permitido: true, motivo: "" }
      : { permitido: false, motivo: "Hoje é final de semana para escala 5x2." };
  }

  const plantaoUsuario = normalizarPlantao(usuario?.plantao);
  const plantaoDoDia = calcularPlantaoNaData(
    plantaoReferencia?.data,
    plantaoReferencia?.plantao,
    dataKey
  );

  if (!plantaoUsuario || !plantaoDoDia) {
    return { permitido: false, motivo: "Configuração de plantão incompleta para liberar este cardápio." };
  }

  return plantaoUsuario === plantaoDoDia
    ? { permitido: true, motivo: "" }
    : { permitido: false, motivo: `Hoje é plantão ${plantaoDoDia}. Seu plantão é ${plantaoUsuario}.` };
}

function setAcoesLiberadas(liberado) {
  state.cardapioVisivel = liberado;
  $("btnEscolha").classList.remove("hidden");
  $("btnAvaliacao").classList.remove("hidden");
  $("btnReserva").classList.remove("hidden");
  $("btnEscolha").disabled = !liberado;
  $("btnAvaliacao").disabled = !liberado;
  $("btnSugestao").disabled = !liberado;
  atualizarBotaoReserva();
}

function atualizarBotaoReserva() {
  const dataKey = toDateKey(state.data);
  const janela = getJanelaReserva();
  const botao = $("btnReserva");

  if (state.reservaAtiva) {
    botao.disabled = true;
    botao.classList.add("hidden");
    return;
  }

  botao.classList.remove("hidden");
  botao.textContent = `🕘 Reservar (disponível ${janela})`;
  botao.disabled = !state.cardapioVisivel || !isHoje(dataKey) || !estaNoHorarioReserva();
}

function showAuthTab(tab) {
  const cadastro = tab === "cadastro";
  tabLogin.classList.toggle("active", !cadastro);
  tabCadastro.classList.toggle("active", cadastro);
  loginForm.classList.toggle("hidden", cadastro);
  cadastroForm.classList.toggle("hidden", !cadastro);
}

async function carregarUsuario(uid) {
  const snap = await get(ref(db, `usuarios/${uid}`));
  if (!snap.exists()) return null;
  return snap.val();
}

async function carregarPlantaoReferencia() {
  const snap = await get(ref(db, "configuracoes/plantaoReferencia"));
  state.plantaoReferencia = snap.exists() ? snap.val() : null;
}

async function salvarUsuarioComum(user, formData) {
  const empresaId = "principal";
  const empresaNome = "Empresa Principal";
  const dados = {
    uid: user.uid,
    email: user.email,
    nome: formData.get("nome"),
    cpf: formData.get("cpf"),
    telefone: formData.get("telefone"),
    setor: formData.get("setor"),
    horario: formData.get("horario"),
    plantao: formData.get("plantao"),
    preferencia: formData.get("preferencia"),
    tipo: "usuario",
    papel: "COMUM",
    perfil: "COMUM",
    cargo: "USUARIO_COMUM",
    cargoOriginal: "Usuario comum",
    funcionario: false,
    ativo: true,
    validado: true,
    empresaId,
    empresaNome,
    dataRegistro: Date.now()
  };
  await set(ref(db, `usuarios/${user.uid}`), dados);
  await set(ref(db, `empresas/${empresaId}/usuarios/${user.uid}`), dados);
  return dados;
}

async function carregarCardapio() {
  hideStatus();
  cardapioBox.classList.add("hidden");
  state.reservaAtiva = null;
  const dataKey = toDateKey(state.data);
  $("dataLabel").textContent = toDateLabel(state.data);
  $("turnoBadge").textContent = state.turno === "noite" ? "Noite" : "Tarde";
  $("turnoTarde").classList.toggle("active", state.turno === "tarde");
  $("turnoNoite").classList.toggle("active", state.turno === "noite");
  setAcoesLiberadas(false);

  const visibilidade = podeVerCardapio(state.usuario, state.turno, dataKey, state.plantaoReferencia);
  if (!visibilidade.permitido) {
    showStatus(visibilidade.motivo);
    await carregarMarcacoes(dataKey);
    return;
  }

  const snap = await get(ref(db, `cardapios/${dataKey}/${state.turno}`));
  if (!snap.exists()) {
    showStatus("Cardapio ainda nao publicado para esta data e turno.");
    return;
  }

  const c = snap.val();
  $("pratoPrincipal").textContent = c.pratoPrincipal || "Prato nao informado";
  $("guarnicao").textContent = c.guarnicao || "Nao informado";
  $("acompanhamento").textContent = c.acompanhamento || "Nao informado";
  $("salada").textContent = c.salada || "Nao informado";
  $("sobremesa").textContent = c.sobremesa || "Nao informado";
  cardapioBox.classList.remove("hidden");
  setAcoesLiberadas(true);

  await carregarMarcacoes(dataKey);
}

async function carregarMarcacoes(dataKey) {
  $("escolhaMsg").textContent = "";
  $("avaliacaoMsg").textContent = "";
  state.reservaAtiva = null;
  if (!state.uid) return;

  const escolha = await get(ref(db, `${empresaPath("escolhas")}/${dataKey}/${state.uid}`));
  if (escolha.exists()) {
    $("escolhaMsg").textContent = "Escolha ja registrada para esta data.";
    $("btnEscolha").classList.add("hidden");
  }

  const avaliacao = await get(ref(db, `${empresaPath("avaliacoes")}/${dataKey}/${state.uid}`));
  if (avaliacao.exists()) {
    $("avaliacaoMsg").textContent = "Avaliacao ja enviada para esta data.";
    $("btnAvaliacao").classList.add("hidden");
  }

  state.reservaAtiva = await buscarReservaAtiva(dataKey, getTurnoReserva());
  atualizarBotaoReserva();
}

async function buscarReservaAtiva(dataKey, turnoReserva) {
  const snap = await get(ref(db, `${empresaPath("reservas")}/${dataKey}`));
  if (!snap.exists()) return null;

  let encontrada = null;
  snap.forEach((child) => {
    const reserva = child.val();
    if (!reserva || encontrada) return;
    const ativa = reserva.statusReserva === "ATIVA";
    const mesmoUsuario = reserva.userId === state.uid;
    const mesmoTurno = reserva.turno === turnoReserva;
    if (ativa && mesmoUsuario && mesmoTurno) {
      encontrada = { key: child.key, ...reserva };
    }
  });
  return encontrada;
}

async function criarReserva() {
  const dataKey = toDateKey(state.data);
  const turnoReserva = getTurnoReserva();

  if (!state.cardapioVisivel) {
    alert("O cardápio não está liberado para seu cadastro.");
    return;
  }

  if (!isHoje(dataKey)) {
    alert("A reserva nesta versão web está liberada somente para o dia de hoje.");
    return;
  }

  if (!estaNoHorarioReserva()) {
    alert(`Fora do horário de reserva. Disponível ${getJanelaReserva()}.`);
    atualizarBotaoReserva();
    return;
  }

  const existente = await buscarReservaAtiva(dataKey, turnoReserva);
  if (existente) {
    state.reservaAtiva = existente;
    atualizarBotaoReserva();
    alert("Você já tem uma reserva ativa para este turno.");
    return;
  }

  const escolhaPrato = document.querySelector("input[name='escolha']:checked")?.value || "Padrão";
  const observacao = $("comentario").value.trim();
  const confirmada = confirm(`Confirmar reserva para ${turnoReserva}?\nVálida até às ${getHoraLimiteRetirada(turnoReserva)}.`);
  if (!confirmada) return;

  const listaSnap = await get(ref(db, `${empresaPath("reservas")}/${dataKey}`));
  let maiorId = 0;
  if (listaSnap.exists()) {
    listaSnap.forEach((child) => {
      const reserva = child.val();
      const keyId = Number(child.key);
      const fieldId = Number(reserva?.id);
      maiorId = Math.max(maiorId, Number.isFinite(keyId) ? keyId : 0, Number.isFinite(fieldId) ? fieldId : 0);
    });
  }

  const id = maiorId + 1;
  const reserva = {
    id,
    userId: state.uid,
    data: dataKey,
    nomeUsuario: state.usuario?.nome || "Usuário",
    emailUsuario: state.usuario?.email || auth.currentUser?.email || "",
    escolhaPrato,
    setor: state.usuario?.setor || "Não informado",
    turno: turnoReserva,
    timestampReserva: Date.now(),
    statusReserva: "ATIVA",
    observacao
  };

  $("btnReserva").disabled = true;
  $("btnReserva").textContent = "Reservando...";
  await set(ref(db, `${empresaPath("reservas")}/${dataKey}/${id}`), reserva);
  state.reservaAtiva = { key: String(id), ...reserva };
  $("avaliacaoMsg").textContent = "Reserva confirmada.";
  atualizarBotaoReserva();
}

async function entrar(email, senha) {
  const cred = await signInWithEmailAndPassword(auth, email, senha);
  return cred.user;
}

async function cadastrar(form) {
  const email = $("cadEmail").value.trim();
  const senha = $("cadSenha").value.trim();
  const cpf = somenteNumeros($("cadCPF").value);
  const telefone = somenteNumeros($("cadTelefone").value);
  if (cpf.length !== 11) {
    alert("Digite um CPF com 11 números.");
    return;
  }
  if (telefone.length !== 11) {
    alert("Digite um telefone com DDD e 11 números.");
    return;
  }
  const cred = await createUserWithEmailAndPassword(auth, email, senha);
  const formData = new FormData();
  formData.set("nome", $("cadNome").value.trim());
  formData.set("cpf", cpf);
  formData.set("telefone", telefone);
  formData.set("setor", $("cadSetor").value);
  formData.set("horario", $("cadHorario").value);
  formData.set("plantao", $("cadPlantao").value);
  formData.set("preferencia", $("cadPreferencia").value);
  await salvarUsuarioComum(cred.user, formData);
  form.reset();
}

function initEvents() {
  tabLogin.addEventListener("click", () => showAuthTab("login"));
  tabCadastro.addEventListener("click", () => showAuthTab("cadastro"));

  $("cadHorario").addEventListener("change", (event) => {
    const plantao = $("cadPlantao");
    if (event.target.value === "07:00-17:00") {
      plantao.value = "N/A";
      plantao.disabled = true;
    } else {
      plantao.disabled = false;
      if (plantao.value === "N/A") plantao.value = "Plantão A";
    }
  });

  loginForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = loginForm.querySelector("button");
    setBusy(button, true, "Entrando...");
    try {
      await entrar($("loginEmail").value.trim(), $("loginSenha").value.trim());
    } catch (error) {
      alert("Nao foi possivel entrar. Verifique email e senha.");
    } finally {
      setBusy(button, false, "Entrar");
    }
  });

  cadastroForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    const button = cadastroForm.querySelector("button");
    setBusy(button, true, "Criando...");
    try {
      await cadastrar(cadastroForm);
    } catch (error) {
      alert("Nao foi possivel cadastrar: " + mensagemErroFirebase(error));
    } finally {
      setBusy(button, false, "Criar conta");
    }
  });

  $("btnSair").addEventListener("click", () => signOut(auth));

  $("prevDay").addEventListener("click", () => {
    state.data.setDate(state.data.getDate() - 1);
    carregarCardapio();
  });

  $("nextDay").addEventListener("click", () => {
    state.data.setDate(state.data.getDate() + 1);
    carregarCardapio();
  });

  $("turnoTarde").addEventListener("click", () => {
    state.turno = "tarde";
    carregarCardapio();
  });

  $("turnoNoite").addEventListener("click", () => {
    state.turno = "noite";
    carregarCardapio();
  });

  $("btnEscolha").addEventListener("click", async () => {
    if (!state.cardapioVisivel) return;
    const dataKey = toDateKey(state.data);
    const escolha = document.querySelector("input[name='escolha']:checked").value;
    await set(ref(db, `${empresaPath("escolhas")}/${dataKey}/${state.uid}`), {
      escolha,
      setor: state.usuario?.setor || "Geral",
      turno: state.turno,
      empresaId: normalizarEmpresaId(state.usuario?.empresaId),
      origem: "web",
      timestamp: Date.now()
    });
    $("escolhaMsg").textContent = "Escolha registrada.";
    $("btnEscolha").classList.add("hidden");
  });

  $("btnAvaliacao").addEventListener("click", async () => {
    if (!state.cardapioVisivel) return;
    const dataKey = toDateKey(state.data);
    const nivel = document.querySelector("input[name='avaliacao']:checked").value;
    await set(ref(db, `${empresaPath("avaliacoes")}/${dataKey}/${state.uid}`), {
      nivel,
      comentario: $("comentario").value.trim(),
      setor: state.usuario?.setor || "Geral",
      horario: state.usuario?.horario || "",
      turno: state.turno,
      empresaId: normalizarEmpresaId(state.usuario?.empresaId),
      origem: "web",
      data: Date.now()
    });
    $("avaliacaoMsg").textContent = "Avaliacao enviada.";
    $("comentario").value = "";
    $("btnAvaliacao").classList.add("hidden");
  });

  $("btnSugestao").addEventListener("click", () => {
    alert("A tela de sugestão ainda vai ser ligada nesta versão web.");
  });

  $("btnReserva").addEventListener("click", () => {
    criarReserva().catch(() => {
      alert("Não foi possível registrar a reserva. Verifique sua conexão e tente novamente.");
      atualizarBotaoReserva();
    });
  });
}

onAuthStateChanged(auth, async (user) => {
  if (!user) {
    state.uid = null;
    state.usuario = null;
    brandStrip.classList.remove("hidden");
    authView.classList.remove("hidden");
    homeView.classList.add("hidden");
    return;
  }

  state.uid = user.uid;
  state.usuario = await carregarUsuario(user.uid);
  if (!state.usuario) {
    await signOut(auth);
    alert("Cadastro nao encontrado no banco.");
    return;
  }

  if (state.usuario.ativo === false) {
    await signOut(auth);
    alert("Acesso desativado. Procure o administrador.");
    return;
  }

  brandStrip.classList.add("hidden");
  authView.classList.add("hidden");
  homeView.classList.remove("hidden");
  $("userLabel").textContent = state.usuario.nome || user.email;
  await carregarPlantaoReferencia();
  state.turno = normalizarHorario(state.usuario.horario) === "18:00-06:00" ? "noite" : "tarde";
  await carregarCardapio();
});

if ("serviceWorker" in navigator && location.hostname === "localhost") {
  navigator.serviceWorker.getRegistrations()
    .then((registrations) => registrations.forEach((registration) => registration.unregister()))
    .catch(() => {});
} else if ("serviceWorker" in navigator) {
  navigator.serviceWorker.register("./sw.js").catch(() => {});
}

initEvents();
