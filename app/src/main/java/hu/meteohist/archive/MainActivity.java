package hu.meteohist.archive;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

public final class MainActivity extends Activity {
    private static final String ASSET = "file:///android_asset/index.html";
    private static final String ENDPOINT = "https://script.google.com/macros/s/AKfycbyr8kB9YucwhY1QgY3u88J1PJPcmRIcPNm_rsrrWNWbMVlArGA0sFNcfVx1yarAQCKK/exec";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private WebView web;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(systemDark()?Color.parseColor("#111820"):Color.WHITE);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.getSettings().setSupportZoom(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "NativeWeather");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) { return !ASSET.equals(req.getUrl().toString()); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                if (ASSET.equals(req.getUrl().toString())) return null;
                return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
            }
        });
        setContentView(web);
        syncSystemTheme();
        web.loadUrl(ASSET);
    }

    private boolean systemDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private void syncSystemTheme() {
        final boolean dark = systemDark();
        applyBars(dark);
        if (web != null) {
            web.setBackgroundColor(dark ? Color.parseColor("#111820") : Color.WHITE);
            web.evaluateJavascript("if(window.__applySystemTheme)window.__applySystemTheme();", null);
        }
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        syncSystemTheme();
    }

    @Override protected void onResume() {
        super.onResume();
        syncSystemTheme();
    }

    private void applyBars(boolean dark) {
        int color=Color.parseColor(dark?"#111820":"#FFFFFF");
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private static boolean validEndpoint(String url) {
        return url != null && url.matches("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]+/exec");
    }
    public final class Bridge {
        @JavascriptInterface public boolean isSystemDark() { return systemDark(); }
        @JavascriptInterface public void request(int id,String raw) {
            if(raw==null||raw.length()>1024)return;
            worker.execute(()->{
                JSONObject result;
                try {
                    JSONObject q=new JSONObject(raw);String method=q.optString("method");
                    if(!method.equals("getCities")&&!method.equals("getYear"))throw new Exception("Ismeretlen kérés.");
                    result=send(ENDPOINT,q.toString());
                } catch(Exception e) {
                    result=new JSONObject();try{result.put("ok",false).put("error",e.getMessage()==null?"Kapcsolati hiba.":e.getMessage());}catch(Exception ignored){}
                }
                final String payload=result.toString();
                runOnUiThread(()->{if(web!=null&&!isFinishing())web.evaluateJavascript("window.__nativeResult("+id+","+JSONObject.quote(payload)+")",null);});
            });
        }
    }

    private JSONObject send(String endpoint,String body) throws Exception {
        if(!validEndpoint(endpoint))throw new Exception("Érvénytelen adatkapcsolati cím.");
        URL url=new URL(endpoint);boolean post=true;
        for(int hops=0;hops<4;hops++){
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            try {
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(35000);
                c.setRequestProperty("Accept","application/json");c.setUseCaches(false);
                if(post){byte[] b=body.getBytes(StandardCharsets.UTF_8);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.setFixedLengthStreamingMode(b.length);try(java.io.OutputStream out=c.getOutputStream()){out.write(b);}}
                else c.setRequestMethod("GET");
                int status=c.getResponseCode();
                if(status==302||status==303||status==301){
                    String location=c.getHeaderField("Location");if(location==null)throw new Exception("Hibás átirányítás.");
                    URL next=new URL(url,location);
                    if(!"https".equals(next.getProtocol())||!"script.googleusercontent.com".equalsIgnoreCase(next.getHost())||(next.getPort()!=-1&&next.getPort()!=443)||next.getUserInfo()!=null)throw new Exception("Az adatkapcsolat nem érhető el. Ellenőrizd a mobil bevezetést.");
                    url=next;post=false;continue;
                }
                if(status!=200)throw new Exception("Kapcsolati hiba (HTTP "+status+").");
                String type=c.getContentType();if(type==null||!type.toLowerCase(java.util.Locale.ROOT).contains("json"))throw new Exception("A szerver nem adatokat adott vissza. Ellenőrizd a mobil bevezetést.");
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>1024*1024)throw new Exception("Túl nagy szerverválasz.");out.write(buf,0,n);}return new JSONObject(out.toString("UTF-8"));
                }
            } finally { c.disconnect(); }
        }
        throw new Exception("Túl sok átirányítás.");
    }
    @Override public void onBackPressed(){web.evaluateJavascript("(function(){let d=document.querySelector('dialog[open]');if(d){d.close();return true;}return false;})()",v->{if(!"true".equals(v))finish();});}
    @Override protected void onDestroy(){worker.shutdownNow();if(web!=null){web.removeJavascriptInterface("NativeWeather");web.destroy();web=null;}super.onDestroy();}
}
