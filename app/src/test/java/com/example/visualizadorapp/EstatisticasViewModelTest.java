package com.example.visualizadorapp;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import com.example.visualizadorapp.viewmodel.EstatisticasViewModel;
import com.example.visualizadorapp.model.EstatisticasDados;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.database.FirebaseDatabase;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.ArrayList;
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

    @Test
    public void comparativoUsaSemanasInteirasMesmoSemAvaliacaoNaDataSelecionada() {
        DataSnapshot semanas = snapshotVazio();
        doReturn(diaComAvaliacoes("Regular")).when(semanas).child("2024-12-29");
        doReturn(diaComAvaliacoes("Ótimo")).when(semanas).child("2024-12-30");
        doReturn(diaComAvaliacoes("Bom", "Bom", "Bom")).when(semanas).child("2025-01-05");
        doReturn(diaComAvaliacoes("Ruim")).when(semanas).child("2025-01-06");

        Query consulta = responderConsultas(semanas);
        try (MockedStatic<FirebaseDatabase> firebase = Mockito.mockStatic(FirebaseDatabase.class)) {
            firebase.when(() -> FirebaseDatabase.getInstance(anyString())).thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            vm.carregarEstatisticas("2025-01-01");

            EstatisticasDados dados = vm.getEstatisticas().getValue();
            assertTrue(dados.comparacaoSemanalDisponivel);
            assertFalse(vm.getSemDados().getValue());
            assertEquals(2f, dados.mediaSemanaAnterior, 0.001f);
            assertEquals(3.5f, dados.mediaSemanaReferencia, 0.001f);
            verify(consulta).startAt("2024-12-23");
            verify(consulta).endAt("2025-01-05");
        }
    }

    @Test
    public void semanaSemAvaliacoesValidasFicaSemMedia() {
        DataSnapshot semanas = snapshotVazio();
        doReturn(diaComAvaliacoes("Não informado")).when(semanas).child("2024-12-30");
        doReturn(diaComAvaliacoes("Ruim")).when(semanas).child("2025-01-04");
        responderConsultas(semanas);

        try (MockedStatic<FirebaseDatabase> firebase = Mockito.mockStatic(FirebaseDatabase.class)) {
            firebase.when(() -> FirebaseDatabase.getInstance(anyString())).thenReturn(mockDatabase);
            EstatisticasViewModel vm = new EstatisticasViewModel();
            vm.carregarEstatisticas("2025-01-05");

            EstatisticasDados dados = vm.getEstatisticas().getValue();
            assertNull(dados.mediaSemanaAnterior);
            assertEquals(1f, dados.mediaSemanaReferencia, 0.001f);
            assertFalse(vm.getSemDados().getValue());
        }
    }

    private Query responderConsultas(DataSnapshot semanas) {
        DataSnapshot vazio = snapshotVazio();
        doAnswer(chamada -> {
            chamada.<ValueEventListener>getArgument(0).onDataChange(vazio);
            return null;
        }).when(mockRef).addListenerForSingleValueEvent(any());

        Query consulta = mock(Query.class);
        when(mockRef.orderByKey()).thenReturn(consulta);
        when(consulta.startAt(anyString())).thenReturn(consulta);
        when(consulta.endAt(anyString())).thenReturn(consulta);
        doAnswer(chamada -> {
            chamada.<ValueEventListener>getArgument(0).onDataChange(semanas);
            return null;
        }).when(consulta).addListenerForSingleValueEvent(any());
        return consulta;
    }

    private DataSnapshot snapshotVazio() {
        DataSnapshot snapshot = mock(DataSnapshot.class);
        when(snapshot.child(anyString())).thenReturn(snapshot);
        when(snapshot.getChildren()).thenReturn(List.of());
        return snapshot;
    }

    private DataSnapshot diaComAvaliacoes(String... niveis) {
        DataSnapshot dia = mock(DataSnapshot.class);
        List<DataSnapshot> avaliacoes = new ArrayList<>();
        for (String nivel : niveis) {
            DataSnapshot avaliacao = mock(DataSnapshot.class);
            DataSnapshot campo = mock(DataSnapshot.class);
            when(avaliacao.child("nivel")).thenReturn(campo);
            when(campo.getValue(String.class)).thenReturn(nivel);
            avaliacoes.add(avaliacao);
        }
        when(dia.getChildren()).thenReturn(avaliacoes);
        return dia;
    }
}
