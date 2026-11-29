package com.example.meus_lugares;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.location.Location;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LugarAdapter extends BaseAdapter {

    private static final int TAMANHO_MINIATURA_PX = 160;

    private final LayoutInflater inflater;
    private final List<Lugar> lugares = new ArrayList<>();
    private final LruCache<String, Bitmap> cacheMiniaturas;
    private final ExecutorService executorMiniaturas = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Location ultimaPosicao;

    public LugarAdapter(Context context) {
        this.inflater = LayoutInflater.from(context);
        int memoriaMaxKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int tamanhoCacheKb = Math.max(2048, memoriaMaxKb / 16);
        this.cacheMiniaturas = new LruCache<String, Bitmap>(tamanhoCacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public void atualizarLista(List<Lugar> novosLugares) {
        lugares.clear();
        if (novosLugares != null) {
            lugares.addAll(novosLugares);
        }
        notifyDataSetChanged();
    }

    public void setUltimaPosicao(Location ultimaPosicao) {
        this.ultimaPosicao = ultimaPosicao;
        notifyDataSetChanged();
    }

    public void removerDoCache(String caminhoArquivo) {
        if (caminhoArquivo != null) {
            cacheMiniaturas.remove(caminhoArquivo);
        }
    }

    public void liberarRecursos() {
        executorMiniaturas.shutdownNow();
        cacheMiniaturas.evictAll();
    }

    @Override
    public int getCount() {
        return lugares.size();
    }

    @Override
    public Lugar getItem(int position) {
        return lugares.get(position);
    }

    @Override
    public long getItemId(int position) {
        return lugares.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_lugar, parent, false);
            holder = new ViewHolder(convertView);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        Lugar lugar = getItem(position);

        String tagTipo = lugar.isVideo() ? "[VÍDEO] " : "[FOTO] ";
        String descricao = lugar.getDescricao();
        if (descricao == null || descricao.trim().isEmpty()) {
            descricao = "Sem descrição";
        }
        holder.txtDescricao.setText(tagTipo + descricao);
        holder.txtEndereco.setText(formatarEnderecoExibicao(lugar));
        holder.txtDetalhes.setText(formatarDetalhes(lugar));

        carregarMiniatura(holder.imgMiniatura, lugar);

        return convertView;
    }

    private String formatarEnderecoExibicao(Lugar lugar) {
        String endereco = lugar.getEndereco() == null ? "" : lugar.getEndereco().trim();
        String cep = lugar.getCep() == null ? "" : lugar.getCep().trim();

        if (!endereco.isEmpty() && !cep.isEmpty()) {
            return endereco + " • CEP " + cep;
        }
        if (!endereco.isEmpty()) {
            return endereco;
        }
        if (!cep.isEmpty()) {
            return "CEP " + cep;
        }
        return "Endereço não informado";
    }

    private String formatarDetalhes(Lugar lugar) {
        StringBuilder sb = new StringBuilder();
        if (lugar.getDataCriacao() != null && !lugar.getDataCriacao().isEmpty()) {
            sb.append(lugar.getDataCriacao()).append(" • ");
        }
        sb.append(GeoUtils.formatarCoordenada(lugar.getLatitude()))
                .append(", ")
                .append(GeoUtils.formatarCoordenada(lugar.getLongitude()));

        if (ultimaPosicao != null) {
            double distanciaKm = GeoUtils.haversineKm(
                    ultimaPosicao.getLatitude(),
                    ultimaPosicao.getLongitude(),
                    lugar.getLatitude(),
                    lugar.getLongitude()
            );
            sb.append(" • ").append(GeoUtils.formatarDistancia(distanciaKm));
        }
        return sb.toString();
    }

    private void carregarMiniatura(ImageView imageView, Lugar lugar) {
        String caminho = lugar.getCaminhoArquivo();
        int iconePadrao = lugar.isVideo()
                ? android.R.drawable.ic_media_play
                : android.R.drawable.ic_menu_camera;

        if (caminho == null || caminho.isEmpty()) {
            imageView.setTag(null);
            imageView.setImageResource(iconePadrao);
            return;
        }

        imageView.setTag(caminho);

        Bitmap cached = cacheMiniaturas.get(caminho);
        if (cached != null) {
            imageView.setImageBitmap(cached);
            return;
        }

        imageView.setImageResource(iconePadrao);

        if (executorMiniaturas.isShutdown()) {
            return;
        }

        boolean isVideo = lugar.isVideo();
        executorMiniaturas.execute(() -> {
            Bitmap miniatura = isVideo
                    ? carregarFrameVideo(caminho)
                    : carregarFotoReduzida(caminho);

            if (miniatura != null) {
                cacheMiniaturas.put(caminho, miniatura);
            }

            mainHandler.post(() -> {
                if (caminho.equals(imageView.getTag())) {
                    if (miniatura != null) {
                        imageView.setImageBitmap(miniatura);
                    } else {
                        imageView.setImageResource(iconePadrao);
                    }
                }
            });
        });
    }

    private Bitmap carregarFotoReduzida(String caminho) {
        File arquivo = new File(caminho);
        if (!arquivo.exists()) {
            return null;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(caminho, options);

        if (options.outWidth <= 0 || options.outHeight <= 0) {
            return null;
        }

        options.inSampleSize = calcularInSampleSize(options, TAMANHO_MINIATURA_PX, TAMANHO_MINIATURA_PX);
        options.inJustDecodeBounds = false;

        Bitmap bitmap = BitmapFactory.decodeFile(caminho, options);
        if (bitmap == null) {
            return null;
        }

        return corrigirOrientacaoFoto(caminho, bitmap);
    }

    private Bitmap corrigirOrientacaoFoto(String caminho, Bitmap bitmap) {
        try {
            ExifInterface exif = new ExifInterface(caminho);
            int orientacao = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            int graus = 0;
            if (orientacao == ExifInterface.ORIENTATION_ROTATE_90) {
                graus = 90;
            } else if (orientacao == ExifInterface.ORIENTATION_ROTATE_180) {
                graus = 180;
            } else if (orientacao == ExifInterface.ORIENTATION_ROTATE_270) {
                graus = 270;
            }

            if (graus == 0) {
                return bitmap;
            }

            Matrix matrix = new Matrix();
            matrix.postRotate(graus);
            Bitmap rotacionado = Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.getWidth(),
                    bitmap.getHeight(),
                    matrix,
                    true
            );
            if (rotacionado != bitmap) {
                bitmap.recycle();
            }
            return rotacionado;
        } catch (IOException ignored) {
            return bitmap;
        }
    }

    private Bitmap carregarFrameVideo(String caminho) {
        File arquivo = new File(caminho);
        if (!arquivo.exists()) {
            return null;
        }

        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(caminho);
            Bitmap frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) {
                frame = retriever.getFrameAtTime();
            }
            if (frame == null) {
                return null;
            }
            Bitmap reduzido = Bitmap.createScaledBitmap(
                    frame,
                    TAMANHO_MINIATURA_PX,
                    TAMANHO_MINIATURA_PX,
                    true
            );
            if (reduzido != frame) {
                frame.recycle();
            }
            return reduzido;
        } catch (RuntimeException ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    private int calcularInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        int height = options.outHeight;
        int width = options.outWidth;
        int inSampleSize = 1;

        if (height > reqHeight || width > reqWidth) {
            int halfHeight = height / 2;
            int halfWidth = width / 2;
            while ((halfHeight / inSampleSize) >= reqHeight
                    && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
    }

    private static class ViewHolder {
        final ImageView imgMiniatura;
        final TextView txtDescricao;
        final TextView txtEndereco;
        final TextView txtDetalhes;

        ViewHolder(View view) {
            imgMiniatura = view.findViewById(R.id.imgMiniatura);
            txtDescricao = view.findViewById(R.id.txtDescricao);
            txtEndereco = view.findViewById(R.id.txtEndereco);
            txtDetalhes = view.findViewById(R.id.txtDetalhes);
        }
    }
}
