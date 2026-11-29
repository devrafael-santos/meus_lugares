package com.example.meus_lugares;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class ViaCepService {

    private static final int TIMEOUT_MS = 10000;

    private ViaCepService() {
    }

    public static String limparCep(String cep) {
        return cep == null ? "" : cep.replaceAll("\\D", "");
    }

    public static String formatarCep(String cep) {
        String limpo = limparCep(cep);
        if (limpo.length() == 8) {
            return limpo.substring(0, 5) + "-" + limpo.substring(5);
        }
        return limpo;
    }

    public static String buscarEnderecoPorCep(String cep) throws IOException {
        String cepLimpo = limparCep(cep);
        if (cepLimpo.length() != 8) {
            throw new IOException("Informe um CEP válido com 8 dígitos.");
        }

        HttpURLConnection conexao = null;
        try {
            URL url = new URL("https://viacep.com.br/ws/" + cepLimpo + "/json/");
            conexao = (HttpURLConnection) url.openConnection();
            conexao.setRequestMethod("GET");
            conexao.setConnectTimeout(TIMEOUT_MS);
            conexao.setReadTimeout(TIMEOUT_MS);
            conexao.setRequestProperty("Accept", "application/json");

            int status = conexao.getResponseCode();
            if (status == HttpURLConnection.HTTP_BAD_REQUEST) {
                throw new IOException("CEP inválido (HTTP 400).");
            }
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Erro ao consultar ViaCEP (HTTP " + status + ").");
            }

            StringBuilder resposta = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conexao.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String linha;
                while ((linha = reader.readLine()) != null) {
                    resposta.append(linha);
                }
            }

            JSONObject json = new JSONObject(resposta.toString());
            if (json.optBoolean("erro", false)) {
                throw new IOException("CEP não encontrado na ViaCEP.");
            }

            String logradouro = json.optString("logradouro", "").trim();
            String bairro = json.optString("bairro", "").trim();
            String localidade = json.optString("localidade", "").trim();
            String uf = json.optString("uf", "").trim();

            StringBuilder endereco = new StringBuilder();
            if (!logradouro.isEmpty()) {
                endereco.append(logradouro);
            }
            if (!bairro.isEmpty()) {
                if (endereco.length() > 0) {
                    endereco.append(", ");
                }
                endereco.append(bairro);
            }

            String cidadeUf = localidade;
            if (!uf.isEmpty()) {
                cidadeUf = cidadeUf.isEmpty() ? uf : cidadeUf + "/" + uf;
            }
            if (!cidadeUf.isEmpty()) {
                if (endereco.length() > 0) {
                    endereco.append(" - ");
                }
                endereco.append(cidadeUf);
            }

            if (endereco.length() == 0) {
                throw new IOException("Endereço não informado pela ViaCEP.");
            }

            return endereco.toString();
        } catch (JSONException e) {
            throw new IOException("Resposta inválida recebida da ViaCEP.", e);
        } finally {
            if (conexao != null) {
                conexao.disconnect();
            }
        }
    }
}
