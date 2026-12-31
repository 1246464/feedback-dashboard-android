const censusPanelFields = {
  nome: "Nome da pessoa", leito: "Leito ou box", dieta: "Dieta base", identificador: "ID da pessoa", plantao: "Plantão",
  cafe: "Café da manhã", almoco: "Almoço", lanche: "Lanche", jantar: "Jantar", ceia: "Ceia"
};
const censusPanelMealFields = ["cafe", "almoco", "lanche", "jantar", "ceia"];

const censusSourceTypes = {
  demo: "Fonte fictícia", google_sheets: "Google Sheets por link", csv_arquivo: "Arquivo CSV", excel_arquivo: "Arquivo Excel (.xlsx)"
};
const censusFileSource = (type) => type === "csv_arquivo" || type === "excel_arquivo";
let censusFileDraft = null;

function censusFileInput(type, required) {
  const accept = type === "csv_arquivo" ? ".csv,text/csv" : ".xlsx";
  return `<label>Arquivo (até 2 MB)<input name="upload" type="file" accept="${accept}"${required ? " required" : ""}></label>`;
}

function censusUpload(file) {
  if (!file?.size) throw new Error("Selecione o arquivo da fonte.");
  if (file.size > 2 * 1024 * 1024) throw new Error("O arquivo precisa ter até 2 MB.");
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result.split(",")[1]);
    reader.onerror = () => reject(new Error("Não foi possível ler o arquivo selecionado."));
    reader.readAsDataURL(file);
  });
}

function canConfigureCensus() {
  return isDemoMode() || (MenuGestorAccess.manager(currentAccessProfile)
    && MenuGestorAccess.allowed(currentAccessProfile, "censoAlimentarGerenciar"));
}

async function censusPanelRequest(action, data) {
  const demo = isDemoMode();
  const token = demo ? null : await currentAuthUser()?.getIdToken();
  const base = demo ? "" : backendBaseUrl;
  const response = await fetch(`${base}/api/censo-painel/${action}`, {
    method: data ? "POST" : "GET",
    headers: { ...(data ? { "Content-Type": "application/json" } : {}), ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: data ? JSON.stringify(data) : undefined,
    signal: AbortSignal.timeout(35_000)
  }).catch(() => {
    throw new Error("O serviço do censo não respondeu. Tente novamente ou peça ao administrador para verificar a conexão do painel.");
  });
  const result = await response.json().catch(() => null);
  if (!response.ok || !result) {
    throw new Error(result?.message || "O painel ainda não está conectado ao serviço do censo. Peça ao administrador para verificar a instalação.");
  }
  return result;
}

function censusPanelModal(title) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal" role="dialog" aria-modal="true" aria-labelledby="census-panel-title">
        <header><div><h2 id="census-panel-title">${title}</h2></div>
          <button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button>
        </header>
        <div data-census-panel-body><p role="status">Carregando fontes…</p></div>
      </section>
    </div>`);
  const body = document.querySelector("[data-census-panel-body]");
  body.parentElement.querySelector("[data-close-operational]").focus();
  return body;
}

function censusPanelError(body, message) {
  const feedback = body.querySelector("[data-census-panel-feedback]") || body;
  feedback.textContent = message;
}

async function censusPanelForm(body, form, task) {
  if (form.dataset.saving || !body.isConnected) return;
  form.dataset.saving = "true";
  const controls = [...form.querySelectorAll("button, input, select")].filter((element) => !element.disabled);
  controls.forEach((element) => { element.disabled = true; });
  censusPanelError(body, "Aguarde a confirmação do servidor…");
  try {
    await task();
  } catch (error) {
    if (body.isConnected) censusPanelError(body, error.message);
  } finally {
    controls.forEach((element) => { element.disabled = false; });
    delete form.dataset.saving;
  }
}

function censusSheetsAccess(identity) {
  const publicHelp = "Cole o link do Google Sheets para listar as abas. Cada aba escolhida fica como uma fonte do censo.";
  if (!identity?.email) {
    return `<p>${publicHelp} Para links privados, ative a conta de leitura da empresa.</p>`;
  }
  const help = identity.status === "legado"
    ? "Esta conta ainda usa a lista de planilhas da instalação anterior."
    : "Compartilhe as planilhas ou a pasta da empresa com esta conta como Leitor. Depois, cadastre cada link aqui.";
  return `<p>${publicHelp}</p><p><strong>Conta de leitura do MenuGestor para links privados</strong><br><code>${escapeHtml(identity.email)}</code><br>${help}</p>`;
}

function renderCensusIntegration(body, sources, identity, edit = null, preferredId = null) {
  const demo = isDemoMode();
  const type = edit?.tipo || (demo ? "demo" : "google_sheets");
  const types = Object.entries(censusSourceTypes).filter(([id]) => demo ? id !== "google_sheets" : id !== "demo");
  const locked = Boolean(edit?.mapping);
  body.innerHTML = `
    ${demo ? "" : censusSheetsAccess(identity)}
    <ul class="census-source-list">
      ${sources.map((source) => `<li>
        <strong>${escapeHtml(source.nome)}</strong> · ${escapeHtml(censusSourceTypes[source.tipo] || "")} · ${escapeHtml(source.status)}
        <p>${escapeHtml(source.message)}</p>
        ${source.monitorInfo?.ended ? "<p>Monitoramento encerrado nesta data. Publique a prévia do novo dia para retomar.</p>" : ""}
        ${source.monitorInfo?.waiting ? `<p>Aguardando o início do próximo censo às ${escapeHtml(source.mapping?.dailyStart)}.</p>` : ""}
        ${source.monitorInfo?.failed ? "<p>Falha ao consultar a planilha. Confira o link e o cabeçalho.</p>" : ""}
        ${source.monitorInfo?.pending ? `<p>${source.monitorInfo.pending} registro(s) de refeição aguardando revisão no Censo.</p>` : ""}
        ${source.status === "Aguardando autorização" && source.tipo === "google_sheets" && identity?.email ? `
          <details>
            <summary>Pedir acesso por e-mail</summary>
            <form data-census-access="${escapeHtml(source.id)}">
              <label>E-mail do responsável pela planilha<input name="email" type="email" maxlength="254" required></label>
              <button class="secondary-button" type="submit">Enviar pedido</button>
              <p role="status" data-censo-access-feedback></p>
            </form>
          </details>` : ""}
        ${censusFileSource(source.tipo)
          ? `<button class="secondary-button" type="button" data-census-edit="${escapeHtml(source.id)}">Enviar arquivo novamente</button>`
          : `<button class="secondary-button" type="button" data-census-retest="${escapeHtml(source.id)}">Testar novamente</button>
             ${source.mapping ? "" : `<button class="secondary-button" type="button" data-census-edit="${escapeHtml(source.id)}">Editar</button>`}`}
      </li>`).join("")}
    </ul>
    <form data-census-source-form>
      <div class="employee-form-grid">
        <label>Nome da fonte<input name="nome" maxlength="80" value="${escapeHtml(edit?.nomeAuto ? "" : edit?.nome || "")}"${locked ? " readonly" : ""}></label>
        <label>Tipo de fonte<select name="tipo"${locked ? " disabled" : ""}>
          ${types.map(([id, label]) => `<option value="${id}"${id === type ? " selected" : ""}>${label}</option>`).join("")}
        </select></label>
      </div>
      <div data-census-source-fields></div>
      <p role="status" data-census-panel-feedback></p>
      <footer><button class="primary-button" type="submit" data-census-source-submit>${edit ? "Salvar e testar" : "Cadastrar e testar"}</button>
        ${sources.some((source) => source.status === "Pronta") ? '<button class="secondary-button" type="button" data-census-next>Mapear colunas no Censo</button>' : ""}
      </footer>
    </form>`;
  const form = body.querySelector("[data-census-source-form]");
  const sourceSubmit = form.querySelector("[data-census-source-submit]");
  let discovered = null;
  body.querySelectorAll("[data-census-access]").forEach((requestForm) => {
    requestForm.addEventListener("submit", async (event) => {
      event.preventDefault();
      const button = requestForm.querySelector("button");
      const feedback = requestForm.querySelector("[data-censo-access-feedback]");
      button.disabled = true;
      feedback.textContent = "Enviando pedido…";
      try {
        const result = await censusPanelRequest("request-access", {
          id: requestForm.dataset.censusAccess, email: requestForm.elements.email.value.trim()
        });
        feedback.textContent = result.message;
      } catch (error) {
        feedback.textContent = error.message;
      } finally {
        button.disabled = false;
      }
    });
  });
  const showFields = () => {
    discovered = null;
    const selectedType = form.elements.tipo.value;
    const matching = edit?.tipo === selectedType ? edit : null;
    const listTabs = selectedType === "google_sheets" && !edit;
    sourceSubmit.textContent = listTabs ? "Listar abas" : edit ? "Salvar e testar" : "Cadastrar e testar";
    let fields = "";
    form.elements.nome.required = selectedType !== "google_sheets";
    form.elements.nome.placeholder = selectedType === "google_sheets" ? "Opcional. Ex.: Internação" : "";
    if (selectedType === "google_sheets") {
      const link = matching ? `https://docs.google.com/spreadsheets/d/${matching.spreadsheetId}/edit${matching.gid == null ? "" : `#gid=${matching.gid}`}` : "";
      fields = `
        <label class="form-span-2">Link do Google Sheets<input name="link" type="url" value="${escapeHtml(link)}" required></label>
        ${listTabs ? '<div class="form-span-2" data-census-tabs></div>' : ""}
        <details class="form-span-2"${matching?.status === "Falha no teste" ? " open" : ""}>
          <summary>Opções avançadas</summary>
          <div class="employee-form-grid">
            <label>Aba e intervalo (conta de leitura)<input name="range" maxlength="140" value="${escapeHtml(matching?.range || "")}" placeholder="Automático pelo link"></label>
            <label>Linha do cabeçalho<input name="headerRow" type="number" value="${escapeHtml(matching?.headerAutomatico ? "" : matching?.headerRow || "")}" min="1" max="5000" placeholder="Detectar automaticamente"></label>
          </div>
          ${listTabs ? '<button type="button" data-census-single class="secondary-button">Somente a aba do link</button>' : ""}
        </details>`;
    } else if (censusFileSource(selectedType)) {
      fields = censusFileInput(selectedType, true);
      if (!locked && selectedType === "csv_arquivo") {
        fields += `<label>Separador<select name="delimitador">
          ${[[";", "Ponto e vírgula"], [",", "Vírgula"], ["\t", "Tabulação"]].map(([id, label]) => `<option value="${id}"${id === (matching?.delimitador || ";") ? " selected" : ""}>${label}</option>`).join("")}
        </select></label>`;
      } else if (!locked) {
        fields += `<label>Aba do Excel<input name="aba" maxlength="31" value="${escapeHtml(matching?.aba || "")}" placeholder="Primeira aba por padrão"></label>`;
      }
    }
    if (!locked && censusFileSource(selectedType)) {
      fields += `<label>Linha do cabeçalho<input name="headerRow" type="number" value="${escapeHtml(matching?.headerRow || 1)}" min="1" max="5000" required></label>`;
    }
    form.querySelector("[data-census-source-fields]").innerHTML = `<div class="employee-form-grid">${fields}</div>`;
    if (listTabs) form.elements.link.addEventListener("input", () => {
      discovered = null;
      form.querySelector("[data-census-tabs]").replaceChildren();
      sourceSubmit.textContent = "Listar abas";
    });
  };
  form.elements.tipo.addEventListener("change", showFields);
  showFields();

  const test = (data, file) => censusPanelForm(body, form, async () => {
    if (file) data.arquivo = await censusUpload(file);
    const { source } = await censusPanelRequest("test", data);
    if (!body.isConnected) return;
    if (file && source.status === "Pronta") censusFileDraft = { company: currentEmpresaId, sourceId: source.id, file };
    renderCensusIntegration(body, [...sources.filter((item) => item.id !== source.id), source], identity, null, source.id);
    censusPanelError(body, source.message);
  });
  form.addEventListener("click", (event) => {
    if (!event.target.closest("[data-census-single]") || !form.reportValidity()) return;
    const data = Object.fromEntries(new FormData(form));
    delete data.censusTab;
    test(data);
  });
  const showTabs = (link) => censusPanelForm(body, form, async () => {
    const { tabs, selectedGid } = await censusPanelRequest("tabs", { link });
    if (!body.isConnected) return;
    discovered = { link, tabs };
    const first = tabs.find((tab) => !tab.sourceId && tab.gid === selectedGid) || tabs.find((tab) => !tab.sourceId);
    form.querySelector("[data-census-tabs]").innerHTML = `
      <fieldset><legend>Abas da planilha</legend>
        ${tabs.map((tab) => `<label class="checkbox-form-label">
          <input name="censusTab" type="checkbox" value="${escapeHtml(tab.gid)}"${tab.sourceId ? " disabled" : ""}${tab === first ? " checked" : ""}>
          ${escapeHtml(tab.name)}${tab.sourceId ? " (já cadastrada)" : ""}
        </label>`).join("")}
      </fieldset>`;
    sourceSubmit.textContent = "Cadastrar abas selecionadas";
    censusPanelError(body, first ? "Marque uma ou mais abas para cadastrar." : "Todas as abas visíveis já estão cadastradas.");
  });
  const testTabs = (selected, name) => censusPanelForm(body, form, async () => {
    const spreadsheet = new URL(discovered.link);
    spreadsheet.hash = "";
    const current = new Map(sources.map((source) => [source.id, source]));
    let failed = 0;
    let ready = 0;
    let preferred = null;
    for (const tab of selected) {
      spreadsheet.searchParams.set("gid", tab.gid);
      try {
        const { source } = await censusPanelRequest("test", {
          tipo: "google_sheets", nome: (selected.length === 1 && name.trim() || tab.name).slice(0, 80),
          link: spreadsheet.href, abaSelecionada: true
        });
        current.set(source.id, source);
        if (source.status === "Pronta") {
          preferred ??= source.id;
          ready++;
        } else failed++;
      } catch {
        failed++;
      }
    }
    if (!body.isConnected) return;
    renderCensusIntegration(body, [...current.values()], identity, null, preferred);
    const pending = failed ? ` ${failed} aba(s) pendente(s). Confira o status ou liste as abas novamente.` : "";
    censusPanelError(body, ` ${ready} aba(s) pronta(s) para mapear no Censo.${pending}`.trim());
  });
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    const file = form.elements.upload?.files[0];
    const fields = new FormData(form);
    const data = locked ? { id: edit.id } : Object.fromEntries(fields);
    delete data.upload;
    delete data.censusTab;
    if (edit) data.id = edit.id;
    if (data.tipo === "demo") data.headerRow = 1;
    if (data.tipo === "google_sheets" && !edit && !data.range?.trim()) {
      if (discovered?.link !== data.link) return showTabs(data.link);
      const marked = new Set(fields.getAll("censusTab"));
      const selected = discovered.tabs.filter((tab) => !tab.sourceId && marked.has(String(tab.gid)));
      if (!selected.length) return censusPanelError(body, "Selecione pelo menos uma aba que ainda não esteja cadastrada.");
      return testTabs(selected, data.nome);
    }
    test(data, file);
  });
  body.querySelectorAll("[data-census-edit]").forEach((button) =>
    button.addEventListener("click", () => renderCensusIntegration(body, sources, identity, sources.find((source) => source.id === button.dataset.censusEdit))));
  body.querySelectorAll("[data-census-retest]").forEach((button) =>
    button.addEventListener("click", () => test({ id: button.dataset.censusRetest })));
  body.querySelector("[data-census-next]")?.addEventListener("click", () => {
    closeOperationalModal();
    currentPage = "censo";
    window.location.hash = "censo";
    render();
    openCensusMapping(preferredId);
  });
}

async function openCensusIntegration() {
  if (!canConfigureCensus()) return;
  const body = censusPanelModal("Fonte do censo alimentar");
  try {
    const { sources, sheetsIdentity } = await censusPanelRequest("sources");
    if (body.isConnected) renderCensusIntegration(body, sources, sheetsIdentity);
  } catch (error) {
    if (body.isConnected) censusPanelError(body, error.message);
  }
}

function renderCensusMapping(body, sources, units, selected, draft = null) {
  const mapping = draft || selected.mapping || {};
  const columns = mapping.columns || {};
  const localFile = censusFileDraft?.company === currentEmpresaId && censusFileDraft.sourceId === selected.id
    ? censusFileDraft.file : null;
  const options = (entries, current) => entries.map(([id, name]) =>
    `<option value="${escapeHtml(id)}"${String(id) === String(current) ? " selected" : ""}>${escapeHtml(name)}</option>`).join("");
  body.innerHTML = `
    <form data-census-mapping-form>
      <div class="employee-form-grid">
        <label>Fonte<select name="id">${options(sources.map((source) => [source.id, source.nome]), selected.id)}</select></label>
        <label>Unidade<select name="unidadeId" required><option value="">Selecione</option>${options(Object.entries(units).map(([id, unit]) => [id, unit.nome]), mapping.unidadeId)}</select></label>
        <label>Setor<input name="setorNome" value="${escapeHtml(mapping.setorNome || "")}" maxlength="80" required></label>
        <label>Tipo de pessoa<select name="pessoaTipo">${options([["PACIENTE", "Paciente"], ["ACOMPANHANTE", "Acompanhante"]], mapping.pessoaTipo)}</select></label>
        <label>Data do censo<input name="data" type="date" value="${escapeHtml(draft?.data || body.dataset.censusToday || dashboardFilters.censo.data)}" required></label>
        ${censusFileSource(selected.tipo) ? censusFileInput(selected.tipo, !localFile) : ""}
        ${localFile ? `<p>Arquivo selecionado nesta sessão: ${escapeHtml(localFile.name)}</p>` : ""}
      </div>
      <fieldset><legend>Colunas da planilha</legend>
        <div class="employee-form-grid">
          ${Object.entries(censusPanelFields).map(([field, label]) => `<label>${label}<select name="col-${field}" ${["nome", "leito"].includes(field) ? "required" : ""}>
            <option value="">${["nome", "leito"].includes(field) ? "Selecione" : "Ignorar"}</option>
            ${options(selected.headers.map((header, index) => [index, `${index + 1}. ${header || "Coluna sem título"}`]), columns[field])}
          </select></label>`).join("")}
        </div>
      </fieldset>
      <fieldset><legend>Configuração da fonte</legend>
        ${selected.monitorInfo?.pending ? `<p>${selected.monitorInfo.pending} registro(s) de refeição aguardando revisão.</p>` : ""}
        <div class="employee-form-grid">
          <label>Origem da dieta<select name="dietMode">${options([
            ["coluna", "Coluna da planilha"], ["padrao", "Dieta padrão por fonte"],
            ["manual", "Preencher por pessoa na prévia"], ["copeira", "Completar no aplicativo"]
          ], mapping.dietMode || "coluna")}</select></label>
          <label data-census-default-diet>Dieta padrão<input name="defaultDiet" maxlength="80" value="${escapeHtml(mapping.defaultDiet || "")}"></label>
          <label>Parar ao encontrar<input name="endMarker" maxlength="80" value="${escapeHtml(mapping.endMarker || "")}" placeholder="Ex.: Altas"></label>
          <label>Rótulos a ignorar em nome ou leito<input name="ignoredLabels" maxlength="300" value="${escapeHtml(mapping.ignoredLabels || "")}" placeholder="Separe por vírgulas"></label>
          <label>Última linha (opcional)<input name="rowLimit" type="number" min="2" max="5000" value="${escapeHtml(mapping.rowLimit < 5000 ? mapping.rowLimit : "")}"></label>
          ${selected.tipo === "google_sheets" ? `<label>Monitorar novos registros<select name="monitor">${options([
            ["desligado", "Desligado"], ["revisao", "Aguardar revisão no painel"], ["automatico", "Incluir e avisar a copeira de plantão"]
           ], mapping.monitor || "desligado")}</select></label>
          <label>Intervalo de consulta<select name="monitorMinutes">${options([2, 4, 6, 10].map((minutes) =>
            [minutes, `${minutes} min`]), mapping.monitorMinutes || 2)}</select></label>
          <div class="form-span-2" data-census-daily>
            <label class="checkbox-form-label"><input type="checkbox" name="dailyEnabled"${mapping.dailyStart ? " checked" : ""}>Iniciar um novo censo todos os dias</label>
            <label>Horário de início (fuso da empresa)<input type="time" name="dailyStart" value="${escapeHtml(mapping.dailyStart || "05:00")}"></label>
          </div>
          <p>Publique a prévia uma vez para salvar a configuração e começar o monitoramento.</p>` : ""}
        </div>
      </fieldset>
      <fieldset><legend>Refeições fixas</legend><p>Use quando a planilha não tem colunas de marcação. Valem para todas as pessoas da fonte.</p>
        <div class="employee-form-grid">
          ${censusPanelMealFields.map((field) => `<label class="checkbox-form-label"><input name="defaultMeals" type="checkbox" value="${censusPanelFields[field]}"${mapping.defaultMeals?.includes(censusPanelFields[field]) ? " checked" : ""}>${censusPanelFields[field]}</label>`).join("")}
        </div>
      </fieldset>
      <p role="status" data-census-panel-feedback></p>
      <footer><button class="primary-button" type="submit">Gerar prévia</button></footer>
    </form>`;
  const form = body.querySelector("form");
  const updateDietFields = () => {
    const mode = form.elements.dietMode.value;
    const dietColumn = form.elements["col-dieta"];
    dietColumn.disabled = mode !== "coluna";
    dietColumn.required = mode === "coluna";
    form.elements.defaultDiet.disabled = mode !== "padrao";
    form.elements.defaultDiet.required = mode === "padrao";
    form.querySelector("[data-census-default-diet]").hidden = mode !== "padrao";
    if (form.elements.monitor) {
      const automatic = form.elements.monitor.querySelector('[value="automatico"]');
      automatic.disabled = mode === "manual";
      if (automatic.disabled && automatic.selected) form.elements.monitor.value = "revisao";
      updateDailyFields();
    }
  };
  const updateDailyFields = () => {
    const enabled = form.elements.monitor.value !== "desligado";
    form.querySelector("[data-census-daily]").hidden = !enabled;
    form.elements.dailyEnabled.disabled = !enabled;
    form.elements.dailyStart.disabled = !enabled || !form.elements.dailyEnabled.checked;
    form.elements.dailyStart.required = !form.elements.dailyStart.disabled;
  };
  form.elements.dietMode.addEventListener("change", updateDietFields);
  form.elements.monitor?.addEventListener("change", updateDailyFields);
  form.elements.dailyEnabled?.addEventListener("change", updateDailyFields);
  updateDietFields();
  form.elements.id.addEventListener("change", () => renderCensusMapping(body, sources, units, sources.find((source) => source.id === form.elements.id.value)));
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    const data = new FormData(form);
    const file = form.elements.upload?.files[0] || localFile;
    const draft = Object.fromEntries(data);
    delete draft.upload;
    delete draft.dailyEnabled;
    draft.defaultMeals = data.getAll("defaultMeals");
    draft.columns = Object.fromEntries(Object.keys(censusPanelFields).flatMap((field) => {
      const value = data.get(`col-${field}`);
      return value == null || value === "" ? [] : [[field, Number(value)]];
    }));
    for (const name of data.keys()) if (name.startsWith("col-")) delete draft[name];
    censusPanelForm(body, form, async () => {
      const request = file ? { ...draft, arquivo: await censusUpload(file) } : draft;
      const preview = await censusPanelRequest("preview", request);
      if (!body.isConnected) return;
      if (file) censusFileDraft = { company: currentEmpresaId, sourceId: selected.id, file };
      renderCensusPreview(body, preview, () => renderCensusMapping(body, sources, units, selected, draft), file);
    });
  });
}

function renderCensusPreview(body, preview, back, file) {
  const { mapping, count } = preview;
  const people = new Map(preview.items.map((record) => [record.pessoaKey, record]));
  body.innerHTML = `
    <form data-census-preview-form>
      ${count === 0 ? "<p>Sem novas refeições nesta prévia. Confirme para registrar as saídas identificadas na lista.</p>" : ""}
      <p><strong>${count} registro(s) de refeição</strong> · ${escapeHtml(mapping.unidadeNome)} · ${escapeHtml(mapping.setorNome)} · ${escapeHtml(mapping.data)}</p>
      <p>${mapping.pessoaTipo === "PACIENTE" ? "Pacientes" : "Acompanhantes"} · ${isDemoMode() ? "Publicação de demonstração" : "Confira a lista que será disponibilizada no aplicativo."}</p>
      ${table(["Leito", "Pessoa", "Dieta", "Refeição", "Status"], preview.items.map((record) => `<tr>
        ${[record.leito || "Leito pendente", record.nomeExibicao || "Nome pendente", record.dieta || "Dieta pendente",
          record.refeicao, censusStatuses[record.status]].map((value) => `<td>${escapeHtml(value)}</td>`).join("")}
      </tr>`))}
      <p role="status" data-census-panel-feedback></p>
      <details${mapping.dietMode === "manual" ? " open" : ""}><summary>Revisar dietas por pessoa</summary>
        <div class="employee-form-grid">${[...people.values()].map((person) => `<label>
          ${escapeHtml(person.leito)} · ${escapeHtml(person.nomeExibicao)}
          <input type="text" name="diet-${escapeHtml(person.pessoaKey)}" maxlength="80"
            ${mapping.dietMode === "manual" ? "required" : ""} placeholder="${escapeHtml(person.dieta)}">
        </label>`).join("")}</div>
      </details>
      <footer><button class="secondary-button" type="button" data-census-back>Voltar ao mapeamento</button><button class="primary-button" type="submit">Confirmar publicação</button></footer>
    </form>`;
  const form = body.querySelector("form");
  body.querySelector("[data-census-back]").addEventListener("click", back);
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    const diets = Object.fromEntries([...new FormData(form)].filter(([key, value]) => key.startsWith("diet-") && value.trim())
      .map(([key, value]) => [key.slice(5), value]));
    censusPanelForm(body, form, async () => {
      const request = { token: preview.token, diets };
      if (preview.reenviarArquivo) request.arquivo = await censusUpload(file);
      const result = await censusPanelRequest("publish", request);
      if (!body.isConnected) return;
      closeOperationalModal();
      if (isDemoMode()) {
        const published = result.records.map((record) => normalizeCensusRecord({ ...record, publicadoNoPiloto: true }));
        currentData.censusRecords = [
          ...currentData.censusRecords.filter((record) => record.data !== result.data || !published.some((item) => item.id === record.id)),
          ...published
        ];
      }
      dashboardFilters.censo.unidade = "todas";
      dashboardFilters.censo.setor = "todos";
      dashboardFilters.censo.status = "todos";
      dashboardFilters.censo.refeicao = "todas";
      showToast(`${result.count} registro(s) publicados.${result.mappingSaved ? "" : " O servidor não confirmou o salvamento do mapeamento."}`);
      await loadCensusDate(result.data);
    });
  });
}

async function openCensusMapping(preferredId) {
  if (!canConfigureCensus()) return;
  const body = censusPanelModal("Mapear colunas do censo");
  try {
    const { sources, units, today } = await censusPanelRequest("sources");
    if (!body.isConnected) return;
    if (today) body.dataset.censusToday = today;
    const ready = sources.filter((source) => source.status === "Pronta");
    if (!ready.length) {
      body.innerHTML = '<p>Cadastre e teste uma fonte na aba Integrações.</p><button class="secondary-button" type="button" data-action="configurar-censo">Abrir Integrações</button>';
      return;
    }
    const recent = censusFileDraft?.company === currentEmpresaId && ready.find((source) => source.id === censusFileDraft.sourceId);
    renderCensusMapping(body, ready, units, ready.find((source) => source.id === preferredId) || recent || ready[0]);
  } catch (error) {
    if (body.isConnected) censusPanelError(body, error.message);
  }
}
