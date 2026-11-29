package com.example.meus_lugares;

public class Lugar {

    public static final String TIPO_FOTO = "FOTO";
    public static final String TIPO_VIDEO = "VIDEO";

    private long id;
    private String tipoMidia;
    private String caminhoArquivo;
    private String descricao;
    private String cep;
    private String endereco;
    private double latitude;
    private double longitude;
    private String dataCriacao;

    public Lugar() {
    }

    public Lugar(
            long id,
            String tipoMidia,
            String caminhoArquivo,
            String descricao,
            String cep,
            String endereco,
            double latitude,
            double longitude,
            String dataCriacao
    ) {
        this.id = id;
        this.tipoMidia = tipoMidia;
        this.caminhoArquivo = caminhoArquivo;
        this.descricao = descricao;
        this.cep = cep;
        this.endereco = endereco;
        this.latitude = latitude;
        this.longitude = longitude;
        this.dataCriacao = dataCriacao;
    }

    public Lugar(
            String tipoMidia,
            String caminhoArquivo,
            String descricao,
            String cep,
            String endereco,
            double latitude,
            double longitude,
            String dataCriacao
    ) {
        this(0, tipoMidia, caminhoArquivo, descricao, cep, endereco, latitude, longitude, dataCriacao);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTipoMidia() {
        return tipoMidia;
    }

    public void setTipoMidia(String tipoMidia) {
        this.tipoMidia = tipoMidia;
    }

    public String getCaminhoArquivo() {
        return caminhoArquivo;
    }

    public void setCaminhoArquivo(String caminhoArquivo) {
        this.caminhoArquivo = caminhoArquivo;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public String getCep() {
        return cep;
    }

    public void setCep(String cep) {
        this.cep = cep;
    }

    public String getEndereco() {
        return endereco;
    }

    public void setEndereco(String endereco) {
        this.endereco = endereco;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public String getDataCriacao() {
        return dataCriacao;
    }

    public void setDataCriacao(String dataCriacao) {
        this.dataCriacao = dataCriacao;
    }

    public boolean isVideo() {
        return TIPO_VIDEO.equals(tipoMidia);
    }
}
