package it.mdovideo.jarvis;

import android.app.Dialog;
import android.content.*;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import static it.mdovideo.jarvis.Home.*;

final class TomTomSetup extends Dialog {
 static final String KEYS="https://my.tomtom.com/keys";
 final Home home;
 WebView web;
 TextView message,activate;
 boolean checking;
 TomTomSetup(Home h){
  super(h,android.R.style.Theme_Material_NoActionBar);
  home=h;
  Window w=getWindow();
  w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  LinearLayout root=h.panel(false);root.setBackgroundColor(0xff090f11);
  root.setOnApplyWindowInsetsListener((v,i)->{
   v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
  });
  setContentView(root);
  LinearLayout row=h.panel(true);row.setPadding(h.dp(6),0,h.dp(6),0);root.addView(row);
  h.chip(row,"Chiudi",false,this::dismiss);
  h.chip(row,"Le mie chiavi",false,()->web.loadUrl(KEYS));
  h.chip(row,"Ricarica",false,()->web.reload());
  TextView domain=h.text(root,"my.tomtom.com",13,MINT,true);
  domain.setGravity(Gravity.CENTER);
  web=new WebView(h);
  web.setSaveEnabled(false);
  WebSettings s=web.getSettings();
  s.setAllowFileAccess(false);s.setAllowContentAccess(false);
  s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
  s.setJavaScriptCanOpenWindowsAutomatically(false);
  s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
  s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
  web.setWebChromeClient(new WebChromeClient());
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout footer=h.panel(false);footer.setBackground(h.surface(CARD,22));footer.setPadding(h.dp(8),0,h.dp(8),h.dp(6));root.addView(footer);
  message=h.text(footer,"Accedi con email e copia «My first API key». Se serve, tocca Le mie chiavi.",14,WHITE,false);
  message.setPadding(h.dp(16),h.dp(6),h.dp(16),h.dp(6));
  activate=h.chip(footer,"Incolla, verifica e attiva",true,this::paste);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
    if(!r.isForMainFrame()||allowed(r.getUrl()))return false;
    message.setText("Accesso esterno non supportato qui. Usa l’email o chiudi e scegli il browser.");
    return true;
   }
   @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){
    Uri uri=Uri.parse(url);
    if(!allowed(uri)){v.stopLoading();return;}
    domain.setText(uri.getHost());
   }
   @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
    if(r.isForMainFrame())message.setText("Pagina non disponibile. Ricarica o chiudi per usare il browser.");
   }
  });
  web.loadUrl(KEYS);
  setOnDismissListener(d->{
   web.stopLoading();((ViewGroup)web.getParent()).removeView(web);
   web.setWebChromeClient(null);web.destroy();
  });
 }
 static boolean allowed(Uri uri){
  String host=uri.getHost();
  return "https".equals(uri.getScheme())&&host!=null&&uri.getUserInfo()==null&&
    (uri.getPort()==-1||uri.getPort()==443)&&(host.equals("tomtom.com")||host.endsWith(".tomtom.com"));
 }
 void paste(){
  if(checking)return;
  ClipboardManager clipboard=home.getSystemService(ClipboardManager.class);
  ClipData data=clipboard.getPrimaryClip();
  CharSequence value=data==null||data.getItemCount()==0?null:data.getItemAt(0).getText();
  String token=value==null?"":value.toString().trim();
  if(!token.matches("[A-Za-z0-9._~-]{16,128}")){
   message.setText("Copia prima la chiave da API & SDK Keys, poi riprova.");return;
  }
  checking=true;activate.setEnabled(false);message.setText("Verifico la chiave su un percorso di esempio…");
  new Thread(()->{
   try{
    Traffic.request(home.getApplicationContext(),token,"42.46,14.21","42.47,14.20",System.currentTimeMillis());
    home.runOnUiThread(()->{
     if(!isShowing()||home.isDestroyed()||home.isFinishing())return;
     Traffic.settings(home).edit().putString("key",token).apply();
     dismiss();home.runSync();home.go(5);home.msg("Traffico TomTom attivo");
    });
   }catch(Exception e){
    home.runOnUiThread(()->{
     if(!isShowing())return;
     checking=false;activate.setEnabled(true);message.setText(Traffic.error(e)+" · Riprova");
    });
   }
  }).start();
 }
}