package com.example.visualizadorapp;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.visualizadorapp.viewmodel.ComentariosViewModel;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Testes unitários para ComentariosViewModel.
 */
public class ComentariosViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private FirebaseDatabase mockDatabase;
    private DatabaseReference mockRef;

    @Before
    public void setup() {
        mockDatabase = mock(FirebaseDatabase.class);
        mockRef = mock(DatabaseReference.class);
        when(mockDatabase.getReference()).thenReturn(mockRef);
        when(mockRef.child(anyString())).thenReturn(mockRef);
        when(mockRef.limitToLast(anyInt())).thenReturn(mockRef);
        doNothing().when(mockRef).addListenerForSingleValueEvent(any());
    }

    @Test
    public void estadoInicial_datasDisponiveisVazia() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            ComentariosViewModel vm = new ComentariosViewModel();
            List<String> datas = vm.getDatasDisponiveis().getValue();
            assertNotNull(datas);
            assertTrue(datas.isEmpty());
        }
    }

    @Test
    public void estadoInicial_comentariosVazio() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            ComentariosViewModel vm = new ComentariosViewModel();
            List<ComentariosViewModel.ComentarioItem> items = vm.getComentarios().getValue();
            assertNotNull(items);
            assertTrue(items.isEmpty());
        }
    }

    @Test
    public void estadoInicial_semDadosFalse() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            ComentariosViewModel vm = new ComentariosViewModel();
            assertFalse(Boolean.TRUE.equals(vm.getSemDados().getValue()));
        }
    }

    @Test
    public void estadoInicial_erroNull() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            ComentariosViewModel vm = new ComentariosViewModel();
            assertNull(vm.getErro().getValue());
        }
    }

    @Test
    public void comentarioItem_camposCorretos() {
        ComentariosViewModel.ComentarioItem item =
                new ComentariosViewModel.ComentarioItem("Ótimo", "TI", "Muito bom!", 1700000000L);
        assertEquals("Ótimo", item.nivel);
        assertEquals("TI", item.setor);
        assertEquals("Muito bom!", item.comentario);
        assertEquals(Long.valueOf(1700000000L), item.timestamp);
    }

    @Test
    public void comentarioItem_camposNulos_naoQuebra() {
        ComentariosViewModel.ComentarioItem item =
                new ComentariosViewModel.ComentarioItem(null, null, null, null);
        assertNull(item.nivel);
        assertNull(item.setor);
        assertNull(item.comentario);
        assertNull(item.timestamp);
    }
}
