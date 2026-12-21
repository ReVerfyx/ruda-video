package com.reverfyx.rudavideo;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.HashMap;

public class MainActivity extends Activity {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler ui=new Handler(Looper.getMainLooper());
 private LinearLayout root;
 private String token="", challenge="", proof="";
 private boolean polling=false;
 private VideoView player;
 interface Done { void accept(JSONObject data) throws Exception; }
 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  getWindow().setStatusBarColor(0xff111216);
  getWindow().setNavigationBarColor(0xff111216);
  token=getPreferences(MODE_PRIVATE).getString("session","");
  if(token.isEmpty()) login(); else profile();
 }
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void screen(String title,String subtitle){
  if(player!=null){player.stopPlayback();player=null;}
  ScrollView s=new ScrollView(this); s.setFillViewport(true); s.setBackgroundColor(0xff111216);
  root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(34),dp(20),dp(24));s.addView(root);setContentView(s);
  label(title,30,true);label(subtitle,15,false);
 }
 TextView label(String t,int size,boolean bold){
  TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(bold?Color.WHITE:0xffbbc0ca);
  if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);v.setPadding(0,dp(9),0,dp(9));root.addView(v);return v;
 }
 void button(String text,Runnable action){
  Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(Color.WHITE);
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff292d36);bg.setCornerRadius(dp(18));bg.setStroke(dp(1),0xff414752);b.setBackground(bg);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(55));lp.topMargin=dp(10);root.addView(b,lp);b.setOnClickListener(v->action.run());
 }
 void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
 void browser(String url){try{Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())||u.getHost()==null)throw new Exception();startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){toast("Не удалось открыть ссылку");}}
 JSONObject body(String... pairs){JSONObject j=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)j.put(pairs[i],pairs[i+1]);}catch(Exception e){throw new IllegalArgumentException(e);}return j;}
 void request(String path,JSONObject payload,Done done){
  final String session=token;
  worker.execute(()->{
   try {
    URL url=new URL(BuildConfig.API_URL+path);if(!url.getProtocol().equals("https"))throw new IOException("HTTPS required");
    HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(12000);
    c.setRequestProperty("Accept","application/json");
    if(!session.isEmpty())c.setRequestProperty("Authorization","Bearer "+session);
    if(payload!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes(StandardCharsets.UTF_8));}}
    int status=c.getResponseCode();
    if(status==401){ui.post(()->{if(!session.isEmpty()&&session.equals(token)){clear();login();}else toast("Сессия истекла");});c.disconnect();return;}
    if(status>=400)throw new IOException("HTTP "+status);
    ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}c.disconnect();
    JSONObject result=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));ui.post(()->{try{done.accept(result);}catch(Exception e){toast("Ошибка ответа сервера");}});
   }catch(Exception e){ui.post(()->toast("Сервер недоступен: "+e.getMessage()));}
  });
 }
 void clear(){token="";getPreferences(MODE_PRIVATE).edit().remove("session").apply();}
 void login(){
  polling=false;screen("RUDA Video","Вход только через Telegram. Профиль хранится на сервере.");
  button("Войти через Telegram",()->request("/auth/start",body(),data->{
   challenge=data.getString("challenge");proof=data.getString("proof");browser(data.getString("telegram_url"));polling=true;poll();
  }));
  label("После подтверждения в боте вернитесь сюда.",14,false);
  button("Проверить вход",()->{if(!challenge.isEmpty())poll();else toast("Сначала начните вход.");});
 }
 void poll(){
  if(!polling)return;
  request("/auth/poll",body("challenge",challenge,"proof",proof),data->{
   String state=data.getString("status");
   if("approved".equals(state)){polling=false;token=data.getString("token");getPreferences(MODE_PRIVATE).edit().putString("session",token).apply();profile();}
   else if("pending".equals(state)){ui.postDelayed(()->{if(polling)poll();},3000);}
   else{polling=false;toast("Срок входа истёк. Начните заново.");}
  });
 }
 void profile(){
  screen("RUDA Video","Загрузка аккаунта...");
  request("/me",null,data->{
   screen("RUDA Video","Личный профиль");
   label(data.optString("name","Пользователь"),23,true);
   label("Тариф RUDA: "+data.getString("plan")+" · "+data.getInt("max_height")+"p",17,true);
   label("Подписка действует только в RUDA Video. Не является YouTube Premium.",14,false);
   button("Каталог RUDA",()->catalog());
   button("Открыть YouTube",()->browser("https://www.youtube.com/"));
   button("История просмотров",this::history);
   button("Избранное",this::favorites);
   String botUrl=data.getString("bot_url");
   button("Тарифы и управление",()->browser(botUrl));
   button("Обновить профиль",this::profile);
   button("Выйти",()->request("/logout",body(),r->{clear();login();}));
  });
  button("Повторить",this::profile);
  button("Сбросить локальную сессию",()->{clear();login();});
 }
 void catalog(){
  screen("Каталог","Видео, доступные на сервере RUDA.");
  button("Назад",this::profile);
  request("/catalog",null,data->{
   JSONArray a=data.getJSONArray("videos");
   if(a.length()==0)label("Каталог пока пуст.",16,false);
   for(int i=0;i<a.length();i++){
    JSONObject v=a.getJSONObject(i);String id=v.getString("id"),title=v.getString("title");
    label(title,20,true);JSONArray q=v.getJSONArray("qualities");
    for(int k=0;k<q.length();k++){int height=q.getInt(k);button(height+"p",()->play(id,title,height));}
   }
  });
 }
 void history(){
  screen("История просмотров","Синхронизируется с сервером.");
  button("Назад",this::profile);
  button("Очистить историю",()->request("/history/clear",body(),r->history()));
  request("/history",null,r->{JSONArray a=r.getJSONArray("videos");if(a.length()==0)label("История пуста",16,false);for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);label(v.getString("title")+" · "+v.getInt("height")+"p",17,true);}});
 }
 void favorites(){
  screen("Избранное","Хранится на сервере RUDA.");
  button("Назад",this::profile);
  request("/favorites",null,r->{JSONArray a=r.getJSONArray("videos");if(a.length()==0)label("Избранное пусто",16,false);for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);String id=v.getString("id");label(v.getString("title"),18,true);button("Удалить",()->request("/favorites/remove",body("video_id",id),x->favorites()));}});
 }
 void play(String id,String title,int height){
  request("/play",body("video_id",id,"height",String.valueOf(height)),r->{
   screen(title,height+"p");
   player=new VideoView(this);root.addView(player,new LinearLayout.LayoutParams(-1,dp(240)));
   MediaController controls=new MediaController(this);controls.setAnchorView(player);player.setMediaController(controls);
   HashMap<String,String> headers=new HashMap<>();headers.put("Authorization","Bearer "+token);
   Uri source=Uri.parse(BuildConfig.API_URL+r.getString("path"));
   player.setVideoURI(source,headers);player.setOnErrorListener((p,a,b)->{toast("Не удалось воспроизвести видео");return true;});player.start();
   button("В избранное",()->request("/favorites/add",body("video_id",id),x->toast("Добавлено в избранное")));
   button("Назад в каталог",this::catalog);
  });
 }
 @Override protected void onDestroy(){polling=false;ui.removeCallbacksAndMessages(null);worker.shutdownNow();super.onDestroy();}
}
