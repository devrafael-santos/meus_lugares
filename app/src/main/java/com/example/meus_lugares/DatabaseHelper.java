package com.example.meus_lugares;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "meus_lugares.db";
    private static final int DATABASE_VERSION = 1;

    private static final String TABELA_LUGARES = "lugares";
    private static final String COL_ID = "id";
    private static final String COL_TIPO_MIDIA = "tipo_midia";
    private static final String COL_CAMINHO_ARQUIVO = "caminho_arquivo";
    private static final String COL_DESCRICAO = "descricao";
    private static final String COL_CEP = "cep";
    private static final String COL_ENDERECO = "endereco";
    private static final String COL_LATITUDE = "latitude";
    private static final String COL_LONGITUDE = "longitude";
    private static final String COL_DATA_CRIACAO = "data_criacao";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABELA_LUGARES + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TIPO_MIDIA + " TEXT NOT NULL, "
                + COL_CAMINHO_ARQUIVO + " TEXT NOT NULL, "
                + COL_DESCRICAO + " TEXT, "
                + COL_CEP + " TEXT, "
                + COL_ENDERECO + " TEXT, "
                + COL_LATITUDE + " REAL NOT NULL, "
                + COL_LONGITUDE + " REAL NOT NULL, "
                + COL_DATA_CRIACAO + " TEXT NOT NULL"
                + ")";
        db.execSQL(sql);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABELA_LUGARES);
        onCreate(db);
    }

    public long inserir(Lugar lugar) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_TIPO_MIDIA, lugar.getTipoMidia());
        values.put(COL_CAMINHO_ARQUIVO, lugar.getCaminhoArquivo());
        values.put(COL_DESCRICAO, lugar.getDescricao());
        values.put(COL_CEP, lugar.getCep());
        values.put(COL_ENDERECO, lugar.getEndereco());
        values.put(COL_LATITUDE, lugar.getLatitude());
        values.put(COL_LONGITUDE, lugar.getLongitude());
        values.put(COL_DATA_CRIACAO, lugar.getDataCriacao());

        long id = db.insert(TABELA_LUGARES, null, values);
        if (id != -1) {
            lugar.setId(id);
        }
        return id;
    }

    public List<Lugar> listarTodos() {
        List<Lugar> lista = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABELA_LUGARES,
                null,
                null,
                null,
                null,
                null,
                COL_ID + " DESC"
        )) {
            int idxId = cursor.getColumnIndexOrThrow(COL_ID);
            int idxTipo = cursor.getColumnIndexOrThrow(COL_TIPO_MIDIA);
            int idxCaminho = cursor.getColumnIndexOrThrow(COL_CAMINHO_ARQUIVO);
            int idxDescricao = cursor.getColumnIndexOrThrow(COL_DESCRICAO);
            int idxCep = cursor.getColumnIndexOrThrow(COL_CEP);
            int idxEndereco = cursor.getColumnIndexOrThrow(COL_ENDERECO);
            int idxLatitude = cursor.getColumnIndexOrThrow(COL_LATITUDE);
            int idxLongitude = cursor.getColumnIndexOrThrow(COL_LONGITUDE);
            int idxData = cursor.getColumnIndexOrThrow(COL_DATA_CRIACAO);

            while (cursor.moveToNext()) {
                Lugar lugar = new Lugar(
                        cursor.getLong(idxId),
                        cursor.getString(idxTipo),
                        cursor.getString(idxCaminho),
                        cursor.getString(idxDescricao),
                        cursor.getString(idxCep),
                        cursor.getString(idxEndereco),
                        cursor.getDouble(idxLatitude),
                        cursor.getDouble(idxLongitude),
                        cursor.getString(idxData)
                );
                lista.add(lugar);
            }
        }

        return lista;
    }

    public int atualizarDescricao(long id, String novaDescricao, String novoCep, String novoEndereco) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_DESCRICAO, novaDescricao);
        values.put(COL_CEP, novoCep);
        values.put(COL_ENDERECO, novoEndereco);
        return db.update(TABELA_LUGARES, values, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public int excluir(long id) {
        SQLiteDatabase db = getWritableDatabase();
        return db.delete(TABELA_LUGARES, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public int contar() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABELA_LUGARES, null)) {
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }
        return 0;
    }
}
