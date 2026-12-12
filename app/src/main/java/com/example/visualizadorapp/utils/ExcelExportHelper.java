package com.example.visualizadorapp.utils;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class ExcelExportHelper {

    private ExcelExportHelper() {
    }

    public static void adicionarAba(Workbook workbook, String nomeAba, List<List<String>> linhas) {
        Sheet sheet = workbook.createSheet(nomeSeguroAba(nomeAba));
        CellStyle headerStyle = workbook.createCellStyle();
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerStyle.setFont(headerFont);

        for (int i = 0; i < linhas.size(); i++) {
            Row row = sheet.createRow(i);
            List<String> colunas = linhas.get(i);
            for (int j = 0; j < colunas.size(); j++) {
                Cell cell = row.createCell(j);
                cell.setCellValue(colunas.get(j) != null ? colunas.get(j) : "");
                if (i == 0) {
                    cell.setCellStyle(headerStyle);
                }
            }
        }

        int colunas = linhas.isEmpty() ? 0 : linhas.get(0).size();
        for (int i = 0; i < colunas; i++) {
            sheet.setColumnWidth(i, 18 * 256);
        }
    }

    public static String salvarEmDownloads(Context context, Workbook workbook, String nomeBase) throws IOException {
        String nomeArquivo = nomeSeguroArquivo(nomeBase) + "_" + timestampArquivo() + ".xlsx";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, nomeArquivo);
            values.put(MediaStore.Downloads.MIME_TYPE,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

            ContentResolver resolver = context.getContentResolver();
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new IOException("Não foi possível criar o arquivo em Downloads.");
            }

            try (OutputStream outputStream = resolver.openOutputStream(uri)) {
                if (outputStream == null) {
                    throw new IOException("Não foi possível abrir o arquivo para escrita.");
                }
                workbook.write(outputStream);
            }
            return "Downloads/" + nomeArquivo;
        }

        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) {
            dir = context.getFilesDir();
        }
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta de exportação.");
        }

        File file = new File(dir, nomeArquivo);
        try (FileOutputStream outputStream = new FileOutputStream(file)) {
            workbook.write(outputStream);
        }
        return file.getAbsolutePath();
    }

    private static String nomeSeguroAba(String nome) {
        String seguro = nome == null || nome.trim().isEmpty() ? "Dados" : nome.trim();
        seguro = seguro.replaceAll("[\\\\/?*\\[\\]:]", " ");
        return seguro.length() > 31 ? seguro.substring(0, 31) : seguro;
    }

    private static String nomeSeguroArquivo(String nome) {
        String base = nome == null || nome.trim().isEmpty() ? "exportacao" : nome.trim();
        String semAcento = Normalizer.normalize(base, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return semAcento.replaceAll("[^a-zA-Z0-9_-]+", "_").replaceAll("_+", "_");
    }

    private static String timestampArquivo() {
        return new SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(new Date());
    }
}
