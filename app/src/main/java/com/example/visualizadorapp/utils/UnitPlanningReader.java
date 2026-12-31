package com.example.visualizadorapp.utils;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Date/shift/unit paths cannot be securely filtered by a query at the company root. */
public final class UnitPlanningReader {
    public static final class Plan {
        public final String date, shift;
        public final DataSnapshot snapshot;
        public Plan(String date, String shift, DataSnapshot snapshot) {
            this.date = date; this.shift = shift; this.snapshot = snapshot;
        }
    }
    private UnitPlanningReader() {}
    public static Task<List<Plan>> load(DatabaseReference base, String unit, String start, String end) {
        if (unit == null || unit.isEmpty()) return Tasks.forException(new IllegalArgumentException("Unidade obrigatória"));
        List<Task<Plan>> reads = new ArrayList<>();
        LocalDate last = LocalDate.parse(end);
        for (LocalDate day = LocalDate.parse(start); !day.isAfter(last); day = day.plusDays(1)) {
            final String date = day.toString();
            for (String shift : new String[]{"TARDE", "NOITE"}) {
                reads.add(base.child(date).child(shift).child("unidades").child(unit).get()
                        .continueWith(task -> {
                            if (!task.isSuccessful()) throw task.getException();
                            return new Plan(date, shift, task.getResult());
                        }));
            }
        }
        return Tasks.whenAllSuccess(reads);
    }
}
