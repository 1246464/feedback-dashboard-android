package com.example.visualizadorapp.database;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.example.visualizadorapp.model.Cardapio;
import com.example.visualizadorapp.model.CardapioTurno;
import com.example.visualizadorapp.model.Funcionario;
import com.example.visualizadorapp.model.Reserva;
import com.example.visualizadorapp.model.Comentario;
import com.example.visualizadorapp.model.Ingrediente;
import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.model.MudancaCardapio;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(entities = {
    Cardapio.class,
    CardapioTurno.class,
    Funcionario.class,
    Reserva.class, 
    Comentario.class,
    Ingrediente.class,
    TarefaPreparo.class,
    PassagemTurno.class,
    MudancaCardapio.class
}, version = 14, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {
    public static final androidx.room.migration.Migration MIGRATION_10_11 = new androidx.room.migration.Migration(10, 11) {
        @Override public void migrate(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE ingredientes ADD COLUMN unidadeId TEXT");
        }
    };
    
    public static final androidx.room.migration.Migration MIGRATION_11_12 = new androidx.room.migration.Migration(11, 12) {
        @Override public void migrate(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE tarefas_preparo ADD COLUMN unidadeId TEXT");
            database.execSQL("ALTER TABLE passagem_turno ADD COLUMN unidadeId TEXT");
        }
    };
    public static final androidx.room.migration.Migration MIGRATION_12_13 = new androidx.room.migration.Migration(12, 13) {
        @Override public void migrate(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE reservas ADD COLUMN empresaId TEXT");
            database.execSQL("ALTER TABLE reservas ADD COLUMN firebaseKey TEXT");
            database.execSQL("CREATE UNIQUE INDEX index_reservas_empresaId_data_firebaseKey "
                    + "ON reservas (empresaId, data, firebaseKey)");
        }
    };

    public static final androidx.room.migration.Migration MIGRATION_13_14 = new androidx.room.migration.Migration(13, 14) {
        @Override public void migrate(@androidx.annotation.NonNull androidx.sqlite.db.SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE ingredientes ADD COLUMN firebaseKey TEXT");
        }
    };

    public abstract CardapioDao cardapioDao();
    public abstract CardapioTurnoDao cardapioTurnoDao();
    public abstract FuncionarioDao funcionarioDao();
    public abstract ReservaDao reservaDao();
    public abstract ComentarioDao comentarioDao();
    public abstract IngredienteDao ingredienteDao();
    public abstract TarefaPreparoDao tarefaPreparoDao();
    public abstract PassagemTurnoDao passagemTurnoDao();
    public abstract MudancaCardapioDao mudancaCardapioDao();
    
    private static volatile AppDatabase INSTANCE;
    private static volatile String currentDatabaseName;
    private static final int NUMBER_OF_THREADS = 4;
    public static final ExecutorService databaseWriteExecutor = Executors.newFixedThreadPool(NUMBER_OF_THREADS);
    
    public static AppDatabase getDatabase(final Context context) {
        String requestedDatabaseName = databaseNameForCurrentUser();
        synchronized (AppDatabase.class) {
            if (INSTANCE == null || !requestedDatabaseName.equals(currentDatabaseName)) {
                if (INSTANCE != null && INSTANCE.isOpen()) {
                    INSTANCE.close();
                }
                INSTANCE = Room.databaseBuilder(
                        context.getApplicationContext(),
                        AppDatabase.class,
                        requestedDatabaseName
                ).addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14).build();
                currentDatabaseName = requestedDatabaseName;
            }
            return INSTANCE;
        }
    }

    public static AppDatabase getInstance(Context context) {
        return getDatabase(context);
    }

    public static synchronized void closeCurrent() {
        if (INSTANCE != null && INSTANCE.isOpen()) {
            INSTANCE.close();
        }
        INSTANCE = null;
        currentDatabaseName = null;
    }

    private static String databaseNameForCurrentUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String owner = user == null ? "anonymous" : user.getUid();
        owner = owner.replaceAll("[^A-Za-z0-9_-]", "_");
        return "visualizador_database_" + owner;
    }
}
