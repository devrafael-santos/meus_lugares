package com.example.meus_lugares;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.location.LocationListenerCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.MapTileIndex;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.infowindow.InfoWindow;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String USER_AGENT_OSMDROID = "MeusLugaresApp/1.0 (br.edu.meuslugares)";
    private static final String STATE_CAMINHO_PENDENTE = "caminho_pendente";
    private static final String STATE_TIPO_PENDENTE = "tipo_pendente";
    private static final String STATE_LAT_SELECIONADA = "lat_selecionada";
    private static final String STATE_LNG_SELECIONADA = "lng_selecionada";

    private static final GeoPoint PONTO_SALVADOR = new GeoPoint(-12.9714, -38.5014);
    private static final String[] PERMISSOES_LOCALIZACAO = new String[]{
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
    };

    private TextView txtStatusPermissoes;
    private TextView txtCoordenadaAtual;
    private TextView txtContador;
    private MapView mapView;
    private ListView listaLugares;
    private TextView txtVazio;

    private DatabaseHelper dbHelper;
    private LugarAdapter adapter;
    private final List<Lugar> lugaresAtuais = new ArrayList<>();
    private final Map<Long, Marker> marcadoresPorLugarId = new HashMap<>();

    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LocationManager locationManager;
    private LocationListenerCompat locationListener;
    private Location ultimaPosicao;
    private GeoPoint coordenadaSelecionada = PONTO_SALVADOR;
    private boolean pontoManualSelecionado = false;

    private MapEventsOverlay mapEventsOverlay;
    private Polygon circuloPrecisao;
    private Marker marcadorUsuario;
    private Marker marcadorPontoSelecionado;

    private String acaoCameraPendente;
    private String caminhoArquivoPendente;
    private String tipoMidiaPendente;

    private final ActivityResultLauncher<String> launcherPermissaoCamera =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedida -> {
                atualizarStatusPermissoes();
                if (concedida) {
                    if (acaoCameraPendente != null) {
                        String tipo = acaoCameraPendente;
                        acaoCameraPendente = null;
                        abrirCamera(tipo);
                    }
                } else {
                    acaoCameraPendente = null;
                    if (!ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA)) {
                        mostrarDialogoConfiguracoes(getString(R.string.msg_camera_negada_config));
                    } else {
                        Toast.makeText(this, "Permissão de câmera negada.", Toast.LENGTH_SHORT).show();
                    }
                }
            });

    private final ActivityResultLauncher<String[]> launcherPermissaoLocalizacao =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), resultados -> {
                atualizarStatusPermissoes();
                if (temPermissaoLocalizacao()) {
                    obterLocalizacaoAtual();
                } else {
                    boolean mostrarExplicacaoFine = ActivityCompat.shouldShowRequestPermissionRationale(
                            this,
                            Manifest.permission.ACCESS_FINE_LOCATION
                    );
                    boolean mostrarExplicacaoCoarse = ActivityCompat.shouldShowRequestPermissionRationale(
                            this,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    );
                    if (!mostrarExplicacaoFine && !mostrarExplicacaoCoarse) {
                        mostrarDialogoConfiguracoes(getString(R.string.msg_gps_negado_config));
                    } else {
                        Toast.makeText(this, "Permissão de localização negada.", Toast.LENGTH_SHORT).show();
                    }
                }
            });

    private final ActivityResultLauncher<Uri> launcherTirarFoto =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), sucesso ->
                    tratarRetornoCamera(Boolean.TRUE.equals(sucesso))
            );

    private final ActivityResultLauncher<Uri> launcherGravarVideo =
            registerForActivityResult(new ActivityResultContracts.CaptureVideo(), sucesso ->
                    tratarRetornoCamera(Boolean.TRUE.equals(sucesso))
            );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefsOsmdroid = getSharedPreferences("osmdroid_prefs", MODE_PRIVATE);
        File pastaOsmdroid = new File(getCacheDir(), "osmdroid");
        File pastaTiles = new File(pastaOsmdroid, "tiles");
        IConfigurationProvider config = Configuration.getInstance();
        config.load(getApplicationContext(), prefsOsmdroid);
        config.setOsmdroidBasePath(pastaOsmdroid);
        config.setOsmdroidTileCache(pastaTiles);
        config.getAdditionalHttpRequestProperties().clear();
        config.setUserAgentValue(USER_AGENT_OSMDROID);
        config.save(getApplicationContext(), prefsOsmdroid);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        if (savedInstanceState != null) {
            caminhoArquivoPendente = savedInstanceState.getString(STATE_CAMINHO_PENDENTE);
            tipoMidiaPendente = savedInstanceState.getString(STATE_TIPO_PENDENTE);
            if (savedInstanceState.containsKey(STATE_LAT_SELECIONADA)
                    && savedInstanceState.containsKey(STATE_LNG_SELECIONADA)) {
                coordenadaSelecionada = new GeoPoint(
                        savedInstanceState.getDouble(STATE_LAT_SELECIONADA),
                        savedInstanceState.getDouble(STATE_LNG_SELECIONADA)
                );
            }
        }

        inicializarComponentes();
        configurarMapa();
        configurarEventos();
        atualizarStatusPermissoes();
        atualizarTextoCoordenada(null);
        recarregarLugares();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (caminhoArquivoPendente != null) {
            outState.putString(STATE_CAMINHO_PENDENTE, caminhoArquivoPendente);
        }
        if (tipoMidiaPendente != null) {
            outState.putString(STATE_TIPO_PENDENTE, tipoMidiaPendente);
        }
        if (coordenadaSelecionada != null) {
            outState.putDouble(STATE_LAT_SELECIONADA, coordenadaSelecionada.getLatitude());
            outState.putDouble(STATE_LNG_SELECIONADA, coordenadaSelecionada.getLongitude());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
        atualizarStatusPermissoes();
    }

    @Override
    protected void onPause() {
        super.onPause();
        pararAtualizacoesLocalizacao();
        mapView.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pararAtualizacoesLocalizacao();
        executorService.shutdownNow();
        if (adapter != null) {
            adapter.liberarRecursos();
        }
        if (dbHelper != null) {
            dbHelper.close();
        }
    }

    private void inicializarComponentes() {
        txtStatusPermissoes = findViewById(R.id.txtStatusPermissoes);
        txtCoordenadaAtual = findViewById(R.id.txtCoordenadaAtual);
        txtContador = findViewById(R.id.txtContador);
        mapView = findViewById(R.id.mapView);
        listaLugares = findViewById(R.id.listaLugares);
        txtVazio = findViewById(R.id.txtVazio);

        dbHelper = new DatabaseHelper(this);
        adapter = new LugarAdapter(this);
        listaLugares.setAdapter(adapter);
        listaLugares.setEmptyView(txtVazio);

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        locationListener = new LocationListenerCompat() {
            @Override
            public void onLocationChanged(@NonNull Location location) {
                atualizarPosicaoUsuario(location, true);
                pararAtualizacoesLocalizacao();
            }
        };
    }

    private void configurarMapa() {
        OnlineTileSourceBase fonteMapa = new OnlineTileSourceBase(
                "ArcGISWorldStreetMap",
                0,
                19,
                256,
                ".png",
                new String[]{"https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"}
        ) {
            @Override
            public String getTileURLString(long pMapTileIndex) {
                return getBaseUrl()
                        + MapTileIndex.getZoom(pMapTileIndex) + "/"
                        + MapTileIndex.getY(pMapTileIndex) + "/"
                        + MapTileIndex.getX(pMapTileIndex);
            }
        };
        mapView.setTileSource(fonteMapa);
        mapView.setMultiTouchControls(true);
        mapView.getController().setZoom(13.5);
        mapView.getController().setCenter(coordenadaSelecionada);

        mapEventsOverlay = new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                InfoWindow.closeAllInfoWindowsOn(mapView);
                coordenadaSelecionada = p;
                pontoManualSelecionado = true;
                atualizarTextoCoordenada(null);
                atualizarOverlaysDoMapa();
                Toast.makeText(
                        MainActivity.this,
                        "Ponto selecionado: "
                                + GeoUtils.formatarCoordenada(p.getLatitude())
                                + ", "
                                + GeoUtils.formatarCoordenada(p.getLongitude()),
                        Toast.LENGTH_SHORT
                ).show();
                return true;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                return false;
            }
        });
    }

    private void configurarEventos() {
        Button btnOndeEstou = findViewById(R.id.btnOndeEstou);
        Button btnTirarFoto = findViewById(R.id.btnTirarFoto);
        Button btnGravarVideo = findViewById(R.id.btnGravarVideo);

        btnOndeEstou.setOnClickListener(v -> solicitarLocalizacao());
        btnTirarFoto.setOnClickListener(v -> solicitarCameraParaAcao(Lugar.TIPO_FOTO));
        btnGravarVideo.setOnClickListener(v -> solicitarCameraParaAcao(Lugar.TIPO_VIDEO));

        listaLugares.setOnItemClickListener((parent, view, position, id) -> {
            Lugar lugar = adapter.getItem(position);
            centralizarMapaNoLugar(lugar);
        });

        listaLugares.setOnItemLongClickListener((parent, view, position, id) -> {
            Lugar lugar = adapter.getItem(position);
            mostrarMenuOpcoesLugar(lugar);
            return true;
        });
    }

    private boolean temPermissaoCamera() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean temPermissaoLocalizacao() {
        boolean fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        return fine || coarse;
    }

    private void atualizarStatusPermissoes() {
        boolean cameraOk = temPermissaoCamera();
        boolean gpsOk = temPermissaoLocalizacao();

        String statusCamera = cameraOk ? "Concedida" : "Pendente";
        String statusGps = gpsOk ? "Concedida" : "Pendente";

        txtStatusPermissoes.setText("Permissões — Câmera: " + statusCamera + " | GPS: " + statusGps);
        int corTexto = (cameraOk && gpsOk)
                ? ContextCompat.getColor(this, R.color.cor_permissao_ok)
                : ContextCompat.getColor(this, R.color.cor_permissao_pendente);
        txtStatusPermissoes.setTextColor(corTexto);
    }

    private void solicitarCameraParaAcao(String tipoMidia) {
        acaoCameraPendente = tipoMidia;
        if (temPermissaoCamera()) {
            acaoCameraPendente = null;
            abrirCamera(tipoMidia);
            return;
        }

        if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.titulo_justificativa_camera)
                    .setMessage(R.string.msg_justificativa_camera)
                    .setPositiveButton(R.string.acao_permitir, (d, w) ->
                            launcherPermissaoCamera.launch(Manifest.permission.CAMERA)
                    )
                    .setNegativeButton(R.string.acao_cancelar, (d, w) -> acaoCameraPendente = null)
                    .show();
        } else {
            launcherPermissaoCamera.launch(Manifest.permission.CAMERA);
        }
    }

    private void solicitarLocalizacao() {
        if (temPermissaoLocalizacao()) {
            obterLocalizacaoAtual();
            return;
        }

        boolean precisaExplicacao =
                ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION)
                        || ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_COARSE_LOCATION);

        if (precisaExplicacao) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.titulo_justificativa_gps)
                    .setMessage(R.string.msg_justificativa_gps)
                    .setPositiveButton(R.string.acao_permitir, (d, w) ->
                            launcherPermissaoLocalizacao.launch(PERMISSOES_LOCALIZACAO)
                    )
                    .setNegativeButton(R.string.acao_cancelar, null)
                    .show();
        } else {
            launcherPermissaoLocalizacao.launch(PERMISSOES_LOCALIZACAO);
        }
    }

    private void mostrarDialogoConfiguracoes(String mensagem) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.titulo_permissao_negada)
                .setMessage(mensagem)
                .setPositiveButton(R.string.acao_abrir_configuracoes, (d, w) -> abrirConfiguracoesApp())
                .setNegativeButton(R.string.acao_cancelar, null)
                .show();
    }

    private void abrirConfiguracoesApp() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void obterLocalizacaoAtual() {
        if (locationManager == null || !temPermissaoLocalizacao()) {
            return;
        }

        boolean gpsAtivo = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
        boolean redeAtiva = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);

        if (!gpsAtivo && !redeAtiva) {
            Toast.makeText(
                    this,
                    "Ative o GPS ou a localização do dispositivo para continuar.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        Location melhorConhecida = null;
        String[] provedores = new String[]{
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
        };

        for (String provedor : provedores) {
            try {
                if (locationManager.isProviderEnabled(provedor)) {
                    Location loc = locationManager.getLastKnownLocation(provedor);
                    if (loc != null && (melhorConhecida == null || loc.getTime() > melhorConhecida.getTime())) {
                        melhorConhecida = loc;
                    }
                }
            } catch (SecurityException ignored) {
            }
        }

        if (melhorConhecida != null) {
            atualizarPosicaoUsuario(melhorConhecida, true);
        } else {
            Toast.makeText(this, "Buscando sinal de GPS...", Toast.LENGTH_SHORT).show();
        }

        pararAtualizacoesLocalizacao();
        try {
            if (gpsAtivo) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        2000L,
                        1f,
                        locationListener,
                        Looper.getMainLooper()
                );
            }
            if (redeAtiva) {
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        2000L,
                        1f,
                        locationListener,
                        Looper.getMainLooper()
                );
            }
        } catch (SecurityException ignored) {
        }
    }

    private void pararAtualizacoesLocalizacao() {
        if (locationManager != null && locationListener != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (SecurityException ignored) {
            }
        }
    }

    private void atualizarPosicaoUsuario(Location location, boolean centralizar) {
        ultimaPosicao = location;
        coordenadaSelecionada = new GeoPoint(location.getLatitude(), location.getLongitude());
        pontoManualSelecionado = false;

        adapter.setUltimaPosicao(location);
        atualizarTextoCoordenada(location);
        atualizarOverlaysDoMapa();

        if (centralizar) {
            mapView.getController().animateTo(coordenadaSelecionada, 16.0, 500L);
        }
    }

    private void atualizarTextoCoordenada(Location locationGps) {
        String latStr = GeoUtils.formatarCoordenada(coordenadaSelecionada.getLatitude());
        String lngStr = GeoUtils.formatarCoordenada(coordenadaSelecionada.getLongitude());

        if (locationGps != null) {
            long precisao = Math.round(locationGps.getAccuracy());
            txtCoordenadaAtual.setText("GPS atual: " + latStr + ", " + lngStr + " (±" + precisao + " m)");
        } else if (pontoManualSelecionado) {
            txtCoordenadaAtual.setText("Ponto no mapa: " + latStr + ", " + lngStr);
        } else {
            txtCoordenadaAtual.setText("Coordenada ativa: " + latStr + ", " + lngStr + " (use GPS ou toque no mapa)");
        }
    }

    private void abrirCamera(String tipoMidia) {
        File arquivo;
        try {
            arquivo = criarArquivoMidia(tipoMidia);
        } catch (IOException e) {
            Toast.makeText(this, "Erro ao preparar arquivo de mídia.", Toast.LENGTH_SHORT).show();
            return;
        }

        Uri uriArquivo = FileProvider.getUriForFile(
                this,
                getPackageName() + ".fileprovider",
                arquivo
        );

        caminhoArquivoPendente = arquivo.getAbsolutePath();
        tipoMidiaPendente = tipoMidia;

        try {
            if (Lugar.TIPO_VIDEO.equals(tipoMidia)) {
                launcherGravarVideo.launch(uriArquivo);
            } else {
                launcherTirarFoto.launch(uriArquivo);
            }
        } catch (ActivityNotFoundException e) {
            apagarArquivoSilenciosamente(caminhoArquivoPendente);
            caminhoArquivoPendente = null;
            tipoMidiaPendente = null;
            Toast.makeText(this, "Nenhum aplicativo de câmera disponível.", Toast.LENGTH_SHORT).show();
        }
    }

    private File criarArquivoMidia(String tipoMidia) throws IOException {
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        boolean isVideo = Lugar.TIPO_VIDEO.equals(tipoMidia);
        File diretorio = getExternalFilesDir(
                isVideo ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES
        );
        if (diretorio == null) {
            throw new IOException("Diretório externo indisponível.");
        }
        if (!diretorio.exists() && !diretorio.mkdirs()) {
            throw new IOException("Não foi possível criar diretório de mídia.");
        }
        String nomeArquivo = (isVideo ? "VIDEO_" : "FOTO_") + timestamp + (isVideo ? ".mp4" : ".jpg");
        return new File(diretorio, nomeArquivo);
    }

    private void tratarRetornoCamera(boolean sucesso) {
        String caminho = caminhoArquivoPendente;
        String tipo = tipoMidiaPendente;
        caminhoArquivoPendente = null;
        tipoMidiaPendente = null;

        if (!sucesso || caminho == null || tipo == null) {
            apagarArquivoSilenciosamente(caminho);
            return;
        }

        File arquivo = new File(caminho);
        if (!arquivo.exists() || arquivo.length() == 0L) {
            apagarArquivoSilenciosamente(caminho);
            return;
        }

        mostrarDialogoLugar(null, tipo, caminho);
    }

    private void mostrarDialogoLugar(Lugar lugarExistente, String tipoMidia, String caminhoArquivo) {
        boolean modoEdicao = lugarExistente != null;
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_lugar, null);

        EditText edtDescricao = dialogView.findViewById(R.id.edtDescricao);
        EditText edtCep = dialogView.findViewById(R.id.edtCep);
        Button btnBuscarCep = dialogView.findViewById(R.id.btnBuscarCep);
        ProgressBar progressCep = dialogView.findViewById(R.id.progressCep);
        EditText edtEndereco = dialogView.findViewById(R.id.edtEndereco);
        TextView txtInfoCoordenadas = dialogView.findViewById(R.id.txtInfoCoordenadas);
        TextView txtStatusCep = dialogView.findViewById(R.id.txtStatusCep);

        double latitude = modoEdicao ? lugarExistente.getLatitude() : coordenadaSelecionada.getLatitude();
        double longitude = modoEdicao ? lugarExistente.getLongitude() : coordenadaSelecionada.getLongitude();

        txtInfoCoordenadas.setText(
                "Coordenadas: "
                        + GeoUtils.formatarCoordenada(latitude)
                        + ", "
                        + GeoUtils.formatarCoordenada(longitude)
        );

        if (modoEdicao) {
            edtDescricao.setText(lugarExistente.getDescricao());
            edtCep.setText(lugarExistente.getCep());
            edtEndereco.setText(lugarExistente.getEndereco());
        }

        btnBuscarCep.setOnClickListener(v -> {
            String cepDigitado = edtCep.getText().toString().trim();
            progressCep.setVisibility(View.VISIBLE);
            btnBuscarCep.setEnabled(false);
            txtStatusCep.setVisibility(View.GONE);

            executorService.execute(() -> {
                try {
                    String enderecoEncontrado = ViaCepService.buscarEnderecoPorCep(cepDigitado);
                    String cepFormatado = ViaCepService.formatarCep(cepDigitado);
                    mainHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        progressCep.setVisibility(View.GONE);
                        btnBuscarCep.setEnabled(true);
                        edtCep.setText(cepFormatado);
                        edtEndereco.setText(enderecoEncontrado);
                        txtStatusCep.setText("Endereço preenchido pela ViaCEP.");
                        txtStatusCep.setTextColor(ContextCompat.getColor(this, R.color.cor_permissao_ok));
                        txtStatusCep.setVisibility(View.VISIBLE);
                    });
                } catch (IOException e) {
                    String erro = e.getMessage() != null ? e.getMessage() : "Erro ao consultar ViaCEP.";
                    mainHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        progressCep.setVisibility(View.GONE);
                        btnBuscarCep.setEnabled(true);
                        txtStatusCep.setText(erro);
                        txtStatusCep.setTextColor(ContextCompat.getColor(this, R.color.cor_permissao_pendente));
                        txtStatusCep.setVisibility(View.VISIBLE);
                    });
                }
            });
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(modoEdicao ? R.string.titulo_editar_lugar : R.string.titulo_novo_lugar)
                .setView(dialogView)
                .setCancelable(modoEdicao)
                .setPositiveButton(R.string.acao_salvar, null)
                .setNegativeButton(R.string.acao_cancelar, (d, w) -> {
                    if (!modoEdicao) {
                        apagarArquivoSilenciosamente(caminhoArquivo);
                    }
                })
                .create();

        dialog.setOnShowListener(d -> {
            Button btnSalvar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnSalvar.setOnClickListener(v -> {
                String descricao = edtDescricao.getText().toString().trim();
                if (descricao.isEmpty()) {
                    edtDescricao.setError("Informe uma descrição para o lugar.");
                    edtDescricao.requestFocus();
                    return;
                }

                String cepRaw = edtCep.getText().toString().trim();
                String cepSalvar = cepRaw.isEmpty() ? "" : ViaCepService.formatarCep(cepRaw);
                String endereco = edtEndereco.getText().toString().trim();

                if (modoEdicao) {
                    dbHelper.atualizarDescricao(lugarExistente.getId(), descricao, cepSalvar, endereco);
                    recarregarLugares();
                    Toast.makeText(this, "Lugar atualizado!", Toast.LENGTH_SHORT).show();
                } else {
                    String dataAgora = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR"))
                            .format(new Date());
                    Lugar novoLugar = new Lugar(
                            tipoMidia,
                            caminhoArquivo,
                            descricao,
                            cepSalvar,
                            endereco,
                            latitude,
                            longitude,
                            dataAgora
                    );
                    dbHelper.inserir(novoLugar);
                    vibrarAoSalvar();
                    recarregarLugares();
                    centralizarMapaNoLugar(novoLugar);
                    Toast.makeText(this, "Lugar salvo com sucesso!", Toast.LENGTH_SHORT).show();
                }
                dialog.dismiss();
            });
        });

        dialog.show();
    }

    private void recarregarLugares() {
        lugaresAtuais.clear();
        lugaresAtuais.addAll(dbHelper.listarTodos());
        adapter.atualizarLista(lugaresAtuais);

        int total = dbHelper.contar();
        txtContador.setText("Meus lugares salvos (" + total + ")");

        atualizarOverlaysDoMapa();
    }

    private void atualizarOverlaysDoMapa() {
        InfoWindow.closeAllInfoWindowsOn(mapView);
        mapView.getOverlays().clear();
        marcadoresPorLugarId.clear();

        mapView.getOverlays().add(mapEventsOverlay);

        if (ultimaPosicao != null) {
            GeoPoint pontoUsuario = new GeoPoint(ultimaPosicao.getLatitude(), ultimaPosicao.getLongitude());
            double raioPrecisao = Math.max(ultimaPosicao.getAccuracy(), 15.0);

            circuloPrecisao = new Polygon(mapView);
            circuloPrecisao.setPoints(Polygon.pointsAsCircle(pontoUsuario, raioPrecisao));
            circuloPrecisao.getFillPaint().setColor(
                    ContextCompat.getColor(this, R.color.cor_circulo_preenchimento)
            );
            circuloPrecisao.getOutlinePaint().setColor(
                    ContextCompat.getColor(this, R.color.cor_circulo_borda)
            );
            circuloPrecisao.getOutlinePaint().setStrokeWidth(3f);
            mapView.getOverlays().add(circuloPrecisao);

            marcadorUsuario = new Marker(mapView);
            marcadorUsuario.setPosition(pontoUsuario);
            marcadorUsuario.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            marcadorUsuario.setIcon(criarIconePonto(Color.parseColor("#1976D2"), 18));
            marcadorUsuario.setTitle("Você está aqui");
            marcadorUsuario.setSnippet(
                    GeoUtils.formatarCoordenada(pontoUsuario.getLatitude())
                            + ", "
                            + GeoUtils.formatarCoordenada(pontoUsuario.getLongitude())
                            + " (±" + Math.round(ultimaPosicao.getAccuracy()) + " m)"
            );
            mapView.getOverlays().add(marcadorUsuario);
        }

        if (pontoManualSelecionado && coordenadaSelecionada != null) {
            marcadorPontoSelecionado = new Marker(mapView);
            marcadorPontoSelecionado.setPosition(coordenadaSelecionada);
            marcadorPontoSelecionado.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            marcadorPontoSelecionado.setIcon(criarIconePonto(Color.parseColor("#F57C00"), 16));
            marcadorPontoSelecionado.setTitle("Ponto selecionado");
            marcadorPontoSelecionado.setSnippet(
                    GeoUtils.formatarCoordenada(coordenadaSelecionada.getLatitude())
                            + ", "
                            + GeoUtils.formatarCoordenada(coordenadaSelecionada.getLongitude())
            );
            mapView.getOverlays().add(marcadorPontoSelecionado);
        }

        for (Lugar lugar : lugaresAtuais) {
            GeoPoint ponto = new GeoPoint(lugar.getLatitude(), lugar.getLongitude());
            Marker marker = new Marker(mapView);
            marker.setPosition(ponto);
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            marker.setTitle(lugar.getDescricao());

            StringBuilder snippet = new StringBuilder();
            if (lugar.getEndereco() != null && !lugar.getEndereco().trim().isEmpty()) {
                snippet.append(lugar.getEndereco());
            } else {
                snippet.append(GeoUtils.formatarCoordenada(lugar.getLatitude()))
                        .append(", ")
                        .append(GeoUtils.formatarCoordenada(lugar.getLongitude()));
            }
            if (ultimaPosicao != null) {
                double km = GeoUtils.haversineKm(
                        ultimaPosicao.getLatitude(),
                        ultimaPosicao.getLongitude(),
                        lugar.getLatitude(),
                        lugar.getLongitude()
                );
                snippet.append(" • ").append(GeoUtils.formatarDistancia(km));
            }
            marker.setSnippet(snippet.toString());

            mapView.getOverlays().add(marker);
            marcadoresPorLugarId.put(lugar.getId(), marker);
        }

        mapView.invalidate();
    }

    private GradientDrawable criarIconePonto(int corPreenchimento, int tamanhoDp) {
        float densidade = getResources().getDisplayMetrics().density;
        int tamanhoPx = Math.round(tamanhoDp * densidade);
        int bordaPx = Math.max(2, Math.round(3 * densidade));

        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(corPreenchimento);
        drawable.setStroke(bordaPx, Color.WHITE);
        drawable.setSize(tamanhoPx, tamanhoPx);
        return drawable;
    }

    private void centralizarMapaNoLugar(Lugar lugar) {
        GeoPoint ponto = new GeoPoint(lugar.getLatitude(), lugar.getLongitude());
        mapView.getController().animateTo(ponto, 17.0, 500L);

        Marker marker = marcadoresPorLugarId.get(lugar.getId());
        if (marker != null) {
            InfoWindow.closeAllInfoWindowsOn(mapView);
            marker.showInfoWindow();
        }
    }

    private void mostrarMenuOpcoesLugar(Lugar lugar) {
        String[] opcoes = new String[]{
                getString(R.string.opcao_abrir_midia),
                getString(R.string.opcao_ver_mapa),
                getString(R.string.opcao_editar),
                getString(R.string.opcao_excluir)
        };

        new AlertDialog.Builder(this)
                .setTitle(lugar.getDescricao())
                .setItems(opcoes, (dialog, which) -> {
                    if (which == 0) {
                        abrirMidiaExterna(lugar);
                    } else if (which == 1) {
                        centralizarMapaNoLugar(lugar);
                    } else if (which == 2) {
                        mostrarDialogoLugar(lugar, lugar.getTipoMidia(), lugar.getCaminhoArquivo());
                    } else if (which == 3) {
                        confirmarExclusaoLugar(lugar);
                    }
                })
                .show();
    }

    private void abrirMidiaExterna(Lugar lugar) {
        File arquivo = new File(lugar.getCaminhoArquivo());
        if (!arquivo.exists()) {
            Toast.makeText(this, "Arquivo de mídia não encontrado.", Toast.LENGTH_SHORT).show();
            return;
        }

        Uri uri = FileProvider.getUriForFile(
                this,
                getPackageName() + ".fileprovider",
                arquivo
        );
        String mimeType = lugar.isVideo() ? "video/mp4" : "image/jpeg";

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, mimeType);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Nenhum aplicativo encontrado para abrir esta mídia.", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmarExclusaoLugar(Lugar lugar) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.titulo_confirmar_exclusao)
                .setMessage(R.string.msg_confirmar_exclusao)
                .setPositiveButton(R.string.acao_excluir, (d, w) -> {
                    dbHelper.excluir(lugar.getId());
                    apagarArquivoSilenciosamente(lugar.getCaminhoArquivo());
                    adapter.removerDoCache(lugar.getCaminhoArquivo());
                    recarregarLugares();
                    Toast.makeText(this, "Lugar excluído.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.acao_cancelar, null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private void vibrarAoSalvar() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager manager = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (manager != null) {
                    Vibrator vibrator = manager.getDefaultVibrator();
                    vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } else {
                Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (vibrator != null && vibrator.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE));
                    } else {
                        vibrator.vibrate(120);
                    }
                }
            }
        } catch (SecurityException ignored) {
        }
    }

    private void apagarArquivoSilenciosamente(String caminho) {
        if (caminho != null && !caminho.isEmpty()) {
            File arquivo = new File(caminho);
            if (arquivo.exists()) {
                arquivo.delete();
            }
        }
    }
}
