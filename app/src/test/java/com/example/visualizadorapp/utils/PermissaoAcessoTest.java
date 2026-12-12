package com.example.visualizadorapp.utils;

import com.google.firebase.database.DataSnapshot;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PermissaoAcessoTest {
    private DataSnapshot snapshot(Object value) {
        DataSnapshot s = mock(DataSnapshot.class);
        when(s.getValue()).thenReturn(value);
        when(s.exists()).thenReturn(value != null);
        when(s.getValue(String.class)).thenReturn(value instanceof String ? (String)value : null);
        when(s.child(anyString())).thenAnswer(call -> snapshot(value instanceof Map ? ((Map<?,?>)value).get(call.getArgument(0)) : null));
        return s;
    }
    private Map<String,Object> profile() {
        Map<String,Object> p = new HashMap<>(); p.put("ativo",true); p.put("tipo","usuario"); return p;
    }
    @Test public void deniesOverrideManagerAndLegacy() {
        Map<String,Object> p = profile(); p.put("tipo","admin");
        p.put("permissoes",Collections.singletonMap("estoque",false));
        p.put("permissions",Collections.singletonMap("estoque",true));
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"estoque","GERENTE"));
        p.remove("permissoes"); p.put("permissions",Collections.singletonMap("estoque",false));
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"estoque","GERENTE"));
    }
    @Test public void onlyBooleanTrueGrantsAccess() {
        Map<String,Object> p = profile(); p.put("permissoes",Collections.singletonMap("estoque","true"));
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"estoque","ESTOQUISTA"));
        p.put("permissoes",Collections.singletonMap("estoque",true));
        assertTrue(PermissaoAcesso.permitido(snapshot(p),"estoque","USUARIO_COMUM"));
    }
    @Test public void blockedAndDeletedProfilesHaveNoAccess() {
        Map<String,Object> p = profile(); p.put("ativo",false);
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"estoque","GERENTE"));
        p.put("ativo",true); p.put("excluido",true);
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"cardapios","GERENTE"));
    }
    @Test public void rolesStillSupplyDefaultsWithoutExplicitFlags() {
        DataSnapshot p = snapshot(profile());
        assertTrue(PermissaoAcesso.permitido(p,"estoque","ESTOQUISTA"));
        assertFalse(PermissaoAcesso.permitido(p,"estoque","USUARIO_COMUM"));
        assertTrue(PermissaoAcesso.permitido(p,"solicitacoesRefeicaoAprovar","Médico"));
        assertFalse(PermissaoAcesso.permitido(p,"solicitacoesRefeicaoAprovar","Não médico"));
    }
    @Test public void moduleRevocationOverridesActionGrants() {
        Map<String,Object> p = profile(), permissions = new HashMap<>();
        permissions.put("censoAlimentar",false); permissions.put("censoAlimentarAtender",true);
        p.put("permissoes",permissions);
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"censoAlimentarAtender","COPEIRA"));
        assertFalse(PermissaoAcesso.permitido(snapshot(p),"censoAlimentar","COPEIRA"));
    }
}
