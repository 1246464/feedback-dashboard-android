const state = {
  plan: "Profissional",
  price: "297"
};

const selectedPlan = document.querySelector("#selectedPlan");
const selectedPrice = document.querySelector("#selectedPrice");
const checkoutForm = document.querySelector("#checkoutForm");
const resultSection = document.querySelector("#activationResult");
const activationCode = document.querySelector("#activationCode");
const receiptText = document.querySelector("#receiptText");
const copyCode = document.querySelector("#copyCode");
const heroCode = document.querySelector("#heroCode");

function updateSelectedPlan(plan, price) {
  state.plan = plan;
  state.price = price;
  selectedPlan.textContent = plan;
  selectedPrice.textContent = `R$ ${price}`;
}

function onlyLettersAndNumbers(value) {
  return value
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-zA-Z0-9]/g, "")
    .toUpperCase();
}

function generateActivationCode(companyName) {
  const prefix = onlyLettersAndNumbers(companyName).slice(0, 4).padEnd(4, "X");
  const random = Math.floor(100000 + Math.random() * 900000);
  return `MG-${prefix}-${random}`;
}

function saveActivation(payload) {
  const history = JSON.parse(localStorage.getItem("menugestor_activations") || "[]");
  history.unshift(payload);
  localStorage.setItem("menugestor_activations", JSON.stringify(history.slice(0, 20)));
}

document.querySelectorAll(".plan-button").forEach((button) => {
  button.addEventListener("click", () => {
    updateSelectedPlan(button.dataset.plan, button.dataset.price);
    document.querySelector("#checkout").scrollIntoView({ behavior: "smooth", block: "start" });
  });
});

checkoutForm.addEventListener("submit", (event) => {
  event.preventDefault();

  const formData = new FormData(checkoutForm);
  const companyName = String(formData.get("companyName") || "").trim();
  const ownerName = String(formData.get("ownerName") || "").trim();
  const ownerEmail = String(formData.get("ownerEmail") || "").trim();
  const paymentMethod = String(formData.get("paymentMethod") || "Cartão");

  const code = generateActivationCode(companyName);
  const payload = {
    code,
    plan: state.plan,
    price: state.price,
    companyName,
    ownerName,
    ownerEmail,
    paymentMethod,
    createdAt: new Date().toISOString(),
    status: "pagamento_simulado_aprovado"
  };

  saveActivation(payload);
  activationCode.textContent = code;
  heroCode.textContent = code;
  receiptText.textContent = `${companyName} contratou o plano ${state.plan} por R$ ${state.price}/mês. Responsável: ${ownerName} (${ownerEmail}). Pagamento simulado via ${paymentMethod}.`;
  resultSection.classList.remove("hidden");
  resultSection.scrollIntoView({ behavior: "smooth", block: "start" });
});

copyCode.addEventListener("click", async () => {
  const code = activationCode.textContent.trim();
  try {
    await navigator.clipboard.writeText(code);
    copyCode.textContent = "Código copiado";
  } catch (error) {
    copyCode.textContent = "Selecione e copie o código";
  }
  setTimeout(() => {
    copyCode.textContent = "Copiar código";
  }, 2200);
});
