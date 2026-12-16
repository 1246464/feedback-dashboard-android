package com.example.visualizadorapp.model;

/**
 * Enum que define todos os cargos/perfis do sistema
 */
public enum Cargo {
    // Administração
    GERENTE("Gerente", "ADMIN"),
    
    // Plantão 12x36
    TECNICA("Técnica em Nutrição", "TECNICA"),
    COZINHEIRO("Cozinheiro", "COZINHA"),
    AUXILIAR("Auxiliar de Cozinha", "COZINHA"),
    COPEIRA("Copeira", "SERVICO"),
    MEIO_OFICIAL_PLANTAO("Meio Oficial (Plantão)", "COZINHA"),
    
    // Regime 5x2
    LIDER_COZINHA("Líder de Cozinha", "LIDER"),
    ESTOQUISTA("Estoquista", "ESTOQUE"),
    MEIO_OFICIAL_5X2("Meio Oficial (5x2)", "COZINHA"),
    COPEIRA_5X2("Copeira (5x2)", "SERVICO"),
    COPEIRO_NOTURNO("Copeiro Noturno", "SERVICO"),
    
    // Usuário comum (quem come)
    USUARIO_COMUM("Usuário", "COMUM");

    private final String nome;
    private final String categoria;

    Cargo(String nome, String categoria) {
        this.nome = nome;
        this.categoria = categoria;
    }

    public String getNome() {
        return nome;
    }

    public String getCategoria() {
        return categoria;
    }

    public boolean isAdmin() {
        return this == GERENTE;
    }

    public boolean isLider() {
        return this == GERENTE || this == LIDER_COZINHA || this == TECNICA;
    }

    public boolean isCozinha() {
        return categoria.equals("COZINHA") || categoria.equals("LIDER") || this == TECNICA;
    }

    public boolean isEstoque() {
        return this == ESTOQUISTA || this == GERENTE || this == LIDER_COZINHA;
    }

    public boolean is5x2() {
        return this == LIDER_COZINHA || this == ESTOQUISTA || 
               this == MEIO_OFICIAL_5X2 || this == COPEIRA_5X2 || this == GERENTE;
    }

    public static Cargo fromString(String nome) {
        if (nome == null) return USUARIO_COMUM;
        nome = nome.trim();
        String chave = java.text.Normalizer.normalize(nome, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_");
        switch (chave) {
            case "admin": case "administrador": return GERENTE;
            case "tecnica_em_nutricao": return TECNICA;
            case "lider_de_cozinha": return LIDER_COZINHA;
            case "auxiliar_de_cozinha": return AUXILIAR;
            default: break;
        }

        for (Cargo cargo : Cargo.values()) {
            if (cargo.nome.equalsIgnoreCase(nome) || cargo.name().equalsIgnoreCase(nome)) {
                return cargo;
            }
        }
        return USUARIO_COMUM;
    }
}
