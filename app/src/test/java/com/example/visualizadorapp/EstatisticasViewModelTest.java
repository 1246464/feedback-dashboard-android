package com.example.visualizadorapp;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.visualizadorapp.viewmodel.EstatisticasViewModel;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Testes unitários para EstatisticasViewModel.
 */
public class EstatisticasViewModelTest {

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
    public void estadoInicial_carregandoFalse() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            assertFalse("carregando deve começar false", Boolean.TRUE.equals(vm.getCarregando().getValue()));
        }
    }

    @Test
    public void estadoInicial_datasDisponiveisVazia() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            List<String> datas = vm.getDatasDisponiveis().getValue();
            assertNotNull(datas);
            assertTrue(datas.isEmpty());
        }
    }

    @Test
    public void estadoInicial_semDadosFalse() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            assertFalse(Boolean.TRUE.equals(vm.getSemDados().getValue()));
        }
    }

    @Test
    public void estadoInicial_erroNull() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            assertNull(vm.getErro().getValue());
        }
    }

    @Test
    public void estadoInicial_estatisticasNull() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            assertNull("estatisticas deve ser null antes de carregar", vm.getEstatisticas().getValue());
        }
    }

    @Test
    public void carregarEstatisticas_setaCarregandoTrue() {
        try (MockedStatic<FirebaseDatabase> mockedStatic = Mockito.mockStatic(FirebaseDatabase.class)) {
            mockedStatic.when(() -> FirebaseDatabase.getInstance(anyString()))
                        .thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            vm.carregarEstatisticas("2025-05-01");
            assertTrue("carregando deve ser true após chamar carregarEstatisticas",
                    Boolean.TRUE.equals(vm.getCarregando().getValue()));
        }
    }
}
