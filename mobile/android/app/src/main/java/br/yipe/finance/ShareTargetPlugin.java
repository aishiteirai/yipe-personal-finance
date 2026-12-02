package br.yipe.finance;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Recebe um extrato (OFX/CSV) compartilhado com o YIPE ("Compartilhar → YIPE" ou "Abrir com → YIPE")
 * e o entrega ao frontend, que abre a tela de importação com o arquivo já escolhido.
 *
 * JS: ShareTarget.getSharedFile() → { file?: { name, mimeType, base64 } } (consome o arquivo pendente)
 *     evento "sharedFile" quando o app já está aberto e recebe um novo arquivo.
 */
@CapacitorPlugin(name = "ShareTarget")
public class ShareTargetPlugin extends Plugin {

    /** Mesmo limite de upload do servidor. */
    private static final int MAX_BYTES = 20 * 1024 * 1024;

    private JSObject pending;

    @Override
    public void load() {
        pending = read(getActivity().getIntent());
        // Não processar de novo o mesmo intent se a Activity for recriada (ex.: girar a tela).
        getActivity().setIntent(new Intent(Intent.ACTION_MAIN));
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        JSObject file = read(intent);
        if (file != null) {
            pending = file;
            notifyListeners("sharedFile", new JSObject(), true);
        }
    }

    @PluginMethod
    public void getSharedFile(PluginCall call) {
        JSObject result = new JSObject();
        if (pending != null) {
            result.put("file", pending);
            pending = null;
        }
        call.resolve(result);
    }

    @SuppressWarnings("deprecation")
    private JSObject read(Intent intent) {
        if (intent == null) return null;
        Uri uri = null;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        } else if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            uri = intent.getData();
        }
        if (uri == null) return null;

        try (InputStream in = getContext().getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int total = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > MAX_BYTES) return null;
                out.write(buffer, 0, n);
            }
            JSObject file = new JSObject();
            file.put("name", displayName(uri));
            file.put("mimeType", intent.getType() != null ? intent.getType() : getContext().getContentResolver().getType(uri));
            file.put("base64", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
            return file;
        } catch (IOException | SecurityException e) {
            return null;
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContext().getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String name = c.getString(0);
                if (name != null) return name;
            }
        } catch (Exception ignored) {
            // alguns provedores não informam o nome
        }
        String last = uri.getLastPathSegment();
        return last != null ? last : "extrato";
    }
}
