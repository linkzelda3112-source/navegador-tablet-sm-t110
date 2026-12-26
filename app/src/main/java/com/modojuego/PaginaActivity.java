package com.modojuego;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

/** Plan B: muestra la página de MediaFire y captura la descarga cuando tocas "Download". */
public class PaginaActivity extends Activity {
    private WebView web;

    private static boolean esMediafire(Uri u) {
        String h = u.getHost();
        return "https".equals(u.getScheme()) && h != null
                && (h.equals("mediafire.com") || h.endsWith(".mediafire.com"));
    }

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        Uri pagina = Uri.parse(getIntent().getStringExtra("pagina").replaceFirst("^http:", "https:"));
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // Los anuncios que intentan sacarte de MediaFire se ignoran.
                return !esMediafire(r.getUrl());
            }
        });
        web.setDownloadListener((url, agente, disposicion, tipo, largo) -> {
            if (!esMediafire(Uri.parse(url))) return;
            setResult(RESULT_OK, new Intent()
                    .putExtra("pagina", getIntent().getStringExtra("pagina"))
                    .putExtra("url", url)
                    .putExtra("agente", agente)
                    .putExtra("cookie", CookieManager.getInstance().getCookie(url)));
            finish();
        });
        Toast.makeText(this, "Toca el botón Download de MediaFire", Toast.LENGTH_LONG).show();
        web.loadUrl(pagina.toString());
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
