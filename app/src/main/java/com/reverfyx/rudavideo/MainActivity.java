package com.reverfyx.rudavideo;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.cache.SimpleCache;
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.ui.PlayerView;
import androidx.media3.common.util.UnstableApi;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;
import java.util.ArrayList;
import android.os.ParcelFileDescriptor;

@UnstableApi
public class MainActivity extends Activity {
 static final int WHITE=0xfff5f5f5,MUTED=0xffaaaaaf,ACCENT=0xfff0f0f0,RED=0xffff4149;
 String displayName=""; boolean initialized=false; boolean searchVisible=false; LinearLayout homeSearch; EditText homeSearchInput; int shortIndex=0; String searchTask=""; Runnable pendingSearch;
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 final ExecutorService images=Executors.newFixedThreadPool(3);
 LinearLayout root,shell,nav,feed,filtersRef;
 FrameLayout stage;
 String token="",challenge="",proof="",telegramUrl="",tab="home",category="Все",query="";
 boolean polling=false,busy=false,destroyed=false,loading=false;
 int generation=0,loginEpoch=0,maxHeight=480;
 long loginDeadline=0;
 JSONObject account=new JSONObject();
 JSONArray videos=new JSONArray(),shortsVideos=new JSONArray();
 String playingShort=""; float touchStartX,touchStartY;
 ExoPlayer player;
 static SimpleCache guestCache;
 LibVLC vlc;
 MediaPlayer nativePlayer;
 ParcelFileDescriptor localFd;
 static final int PICK_VIDEO=31;
 Uri clipSource;
 static final int PICK_CLIP=41, SAVE_CLIP=42;
 TextView loginStatus,loginButton;
 ProgressBar loginProgress;
 interface Done {void accept(JSONObject data)throws Exception;}
 interface Failed {void accept(String message);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().setStatusBarColor(0xff141618);getWindow().setNavigationBarColor(0xff141618);
  if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
  token=getPreferences(MODE_PRIVATE).getString("session","");
  if(b!=null&&!b.getString("challenge","").isEmpty()&&token.isEmpty()){
   challenge=b.getString("challenge");proof=b.getString("proof");telegramUrl=b.getString("telegramUrl","");
   loginDeadline=b.getLong("deadline");polling=SystemClock.elapsedRealtime()<loginDeadline;
  }
  displayName=prefs().getString("display_name","");
  if(b!=null){launchHome();}else if(displayName.isEmpty()){welcome(true);}else if(prefs().getBoolean("daily",true)&&!today().equals(prefs().getString("welcome_date",""))){welcome(false);}else launchHome();
  if(polling)poll(loginEpoch);
 }
 @Override protected void onSaveInstanceState(Bundle b){
  super.onSaveInstanceState(b);b.putString("challenge",challenge);b.putString("proof",proof);b.putString("telegramUrl",telegramUrl);b.putLong("deadline",loginDeadline);
 }
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable glass(float radius,boolean strong){
  GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{strong?0xff292b2e:0xff232426,strong?0xff202123:0xff1d1e20});
  d.setCornerRadius(dp(radius));d.setStroke(dp(1),strong?0x35ffffff:0x16ffffff);return d;
 }
 GradientDrawable solid(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
 void add(LinearLayout p,View v,int w,int h,int top){LinearLayout.LayoutParams a=lp(w,h);a.topMargin=dp(top);p.addView(v,a);}
 TextView text(String t,int size,int color,boolean bold){
  TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setFontFeatureSettings("kern");
  v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1);return v;
 }
 TextView label(LinearLayout p,String t,int size,int color,boolean bold,int top){TextView v=text(t,size,color,bold);add(p,v,-1,-2,top);return v;}
 void spacer(LinearLayout p){p.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));}
 LinearLayout card(LinearLayout p,int top){LinearLayout l=col();l.setBackground(glass(24,false));l.setPadding(dp(16),dp(16),dp(16),dp(16));add(p,l,-1,-2,top);return l;}
 void tap(View v,Runnable r){
  v.setClickable(true);v.setFocusable(true);
  v.setOnClickListener(x->{if(!prefs().getBoolean("animations",true)){r.run();return;}x.animate().scaleX(.96f).scaleY(.96f).setDuration(65).withEndAction(()->x.animate().scaleX(1).scaleY(1).setDuration(130).start()).start();r.run();});
 }
 TextView button(LinearLayout p,String t,boolean primary,Runnable action){
  TextView b=text(t,15,primary?0xff11232f:WHITE,true);b.setGravity(Gravity.CENTER);
  b.setBackground(primary?solid(0xffa6e4ff,19):glass(19,true));b.setPadding(dp(12),0,dp(12),0);add(p,b,-1,52,10);tap(b,action);return b;
 }
 TextView pill(String t,boolean active){TextView v=text(t,13,active?0xff141618:WHITE,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(14),dp(7),dp(14),dp(7));v.setBackground(active?solid(0xffe6e6e6,18):glass(18,false));return v;}
 void fade(View v){if(!prefs().getBoolean("animations",true))return;v.setAlpha(0f);v.setTranslationY(dp(9));v.animate().alpha(1).translationY(0).setDuration(240).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
 class Backdrop extends View{
  final Paint p=new Paint(3);
  Backdrop(){super(MainActivity.this);}
  protected void onDraw(Canvas c){
   float w=getWidth(),h=getHeight();if(w==0||h==0)return;
   c.drawColor(0xff141618);
  }
 }
 class Glyph extends View{
  final String kind;final int color;final Paint p=new Paint(3);
  Glyph(String k,int c){super(MainActivity.this);kind=k;color=c;}
  protected void onDraw(Canvas canvas){
   canvas.save();canvas.scale(getWidth()/24f,getHeight()/24f);p.setColor(color);p.setStrokeWidth(1.7f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
   Path a=new Path();
   switch(kind){
    case "home":a.moveTo(3,10);a.lineTo(12,3);a.lineTo(21,10);a.lineTo(21,20);a.lineTo(15,20);a.lineTo(15,14);a.lineTo(9,14);a.lineTo(9,20);a.lineTo(3,20);a.close();canvas.drawPath(a,p);break;
    case "shorts":a.moveTo(15,3);a.lineTo(6,8);a.cubicTo(2,10,3,14,7,16);a.lineTo(4,18);a.cubicTo(2,22,7,24,11,21);a.lineTo(19,16);a.cubicTo(23,13,21,9,17,8);a.lineTo(20,6);a.cubicTo(22,2,18,1,15,3);a.close();canvas.drawPath(a,p);a.reset();a.moveTo(10,9);a.lineTo(15,12);a.lineTo(10,15);a.close();canvas.drawPath(a,p);break;
    case "subscriptions":case "plans":canvas.drawRoundRect(3,5,21,19,3,3,p);canvas.drawLine(3,10,21,10,p);canvas.drawLine(6,15,11,15,p);break;
    case "profile":canvas.drawCircle(12,7,3.8f,p);a.moveTo(4,21);a.lineTo(4,20);a.cubicTo(4,10,20,10,20,20);a.lineTo(20,21);canvas.drawPath(a,p);break;
    case "search":canvas.drawCircle(10,10,6,p);canvas.drawLine(15,15,21,21,p);break;
    case "back":a.moveTo(15,5);a.lineTo(8,12);a.lineTo(15,19);canvas.drawPath(a,p);break;
    case "play":p.setStyle(Paint.Style.FILL);a.moveTo(7,4);a.lineTo(20,12);a.lineTo(7,20);a.close();canvas.drawPath(a,p);break;
    case "lock":canvas.drawRoundRect(5,10,19,21,2,2,p);canvas.drawArc(8,3,16,15,180,180,false,p);canvas.drawLine(12,14,12,17,p);break;
    case "check":a.moveTo(5,12);a.lineTo(10,17);a.lineTo(19,7);canvas.drawPath(a,p);break;
    default:canvas.drawCircle(12,12,8,p);
   }canvas.restore();
  }
 }
 void screen(String title,String subtitle,boolean bottom){
  generation++;releasePlayback();playingShort="";
  stage=new FrameLayout(this);Backdrop backdrop=new Backdrop();stage.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
  if(Build.VERSION.SDK_INT>=31)backdrop.setRenderEffect(RenderEffect.createBlurEffect(dp(18),dp(18),Shader.TileMode.CLAMP));
  shell=col();shell.setPadding(0,dp(6),0,dp(2));stage.addView(shell,new FrameLayout.LayoutParams(-1,-1));
  if(Build.VERSION.SDK_INT>=35){
   shell.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(0,in.top+dp(6),0,in.bottom+dp(2));return i;});
  }
  LinearLayout header=row();header.setPadding(dp(16),0,dp(16),0);add(shell,header,-1,48,0);
  if(!bottom){Glyph back=new Glyph("back",WHITE);add(header,back,28,28,0);back.setContentDescription("Назад");tap(back,()->open("home"));}
  TextView logo=text("▶",15,WHITE,true);logo.setGravity(Gravity.CENTER);logo.setBackground(solid(RED,8));add(header,logo,32,24,0);
  TextView name=text(title,21,WHITE,true);name.setPadding(dp(6),0,0,0);add(header,name,-2,-2,0);spacer(header);
  if(bottom){if(tab.equals("home")){Glyph find=new Glyph("search",WHITE);add(header,find,26,26,0);find.setContentDescription("Поиск видео");tap(find,()->toggleSearch());}else{TextView gear=text("⚙",25,WHITE,false);gear.setGravity(Gravity.CENTER);add(header,gear,44,44,0);gear.setContentDescription("Настройки");tap(gear,this::settings);}TextView avatar=text(displayName.isEmpty()?"R":displayName.substring(0,1).toUpperCase(Locale.ROOT),16,WHITE,true);avatar.setGravity(Gravity.CENTER);avatar.setBackground(solid(0xff596c62,24));LinearLayout.LayoutParams avp=lp(34,34);avp.leftMargin=dp(12);header.addView(avatar,avp);tap(avatar,()->open("profile"));}
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
  LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,0,1);shell.addView(scroll,sl);root=col();root.setPadding(bottom&&(tab.equals("home")||tab.equals("shorts"))?0:dp(16),dp(6),bottom&&(tab.equals("home")||tab.equals("shorts"))?0:dp(16),dp(14));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
  if(!subtitle.isEmpty())label(root,subtitle,14,MUTED,false,6);
  if(bottom){
   nav=row();nav.setPadding(dp(4),dp(3),dp(4),dp(3));nav.setBackground(solid(0xff171819,0));add(shell,nav,-1,68,0);
   String[] names={"Главная","Shorts","Подписки","Вы"},keys={"home","shorts","subscriptions","profile"};
   for(int i=0;i<keys.length;i++){String key=keys[i];boolean active=tab.equals(key);LinearLayout item=col();item.setGravity(Gravity.CENTER);item.setPadding(0,dp(3),0,dp(3));if(active)item.setBackground(solid(0x22ffffff,20));nav.addView(item,new LinearLayout.LayoutParams(0,-1,1));Glyph g=new Glyph(key,active?ACCENT:MUTED);add(item,g,24,24,0);TextView t=text(names[i],11,active?WHITE:MUTED,active);t.setSingleLine(true);t.setIncludeFontPadding(true);t.setGravity(Gravity.CENTER);add(item,t,-1,22,1);item.setContentDescription(names[i]);tap(item,()->open(key));}
  }
  setContentView(stage);fade(root);
 }
 void toast(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
 void browser(String url){try{Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())||u.getHost()==null)throw new Exception();startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){toast("Не удалось открыть ссылку");}}
 JSONObject body(String... pairs){JSONObject j=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)j.put(pairs[i],pairs[i+1]);}catch(Exception e){throw new IllegalArgumentException(e);}return j;}
 void request(String path,JSONObject payload,Done done){request(path,payload,done,this::toast);}
 void request(String path,JSONObject payload,Done done,Failed fail){
  final String session=token;
  worker.execute(()->{
   HttpURLConnection c=null;
   try{
    URL url=new URL(BuildConfig.API_URL+path);if(!url.getProtocol().equals("https"))throw new IOException("HTTPS required");
    c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setRequestProperty("Accept","application/json");
    if(!session.isEmpty()&&!path.startsWith("/auth/"))c.setRequestProperty("Authorization","Bearer "+session);
    if(payload!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes(StandardCharsets.UTF_8));}}
    int status=c.getResponseCode();
    if(status==401&&!session.isEmpty()&&!path.startsWith("/auth/")){ui.post(()->{if(!destroyed&&session.equals(token)){clear();open("home");toast("Сессия истекла или аккаунт заблокирован");}});return;}
    if(status>=300){String msg=status==403?"Это качество недоступно для вашего тарифа":status==401?"Необходим вход":status==503?"Сервис пока не настроен":"Ошибка сервера "+status;ui.post(()->{if(!destroyed)fail.accept(msg);});return;}
    ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>4000000)throw new IOException("Response too large");out.write(buf,0,n);}}
    JSONObject result=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));ui.post(()->{if(!destroyed&&(path.startsWith("/auth/")||session.equals(token)))try{done.accept(result);}catch(Exception e){fail.accept("Некорректный ответ сервера");}});
   }catch(Exception e){ui.post(()->{if(!destroyed)fail.accept("Не удалось подключиться к RUDA");});}finally{if(c!=null)c.disconnect();}
  });
 }
 void clear(){token="";account=new JSONObject();maxHeight=480;getPreferences(MODE_PRIVATE).edit().remove("session").apply();}
 void enter(){
  final String current=token;
  request("/me",null,data->{if(!current.equals(token))return;account=data;maxHeight=data.optInt("max_height",480);open("home");},msg->{open("home");toast(msg);});
 }
 void open(String key){tab=key;switch(key){case "home":case "shorts":catalog();break;case "plans":plans();break;case "subscriptions":subscriptions();break;default:profile();}}
 void empty(LinearLayout parent,String title,String description,Runnable retry){
  LinearLayout c=card(parent,18);if(parent==feed){LinearLayout.LayoutParams cp=(LinearLayout.LayoutParams)c.getLayoutParams();cp.leftMargin=dp(12);cp.rightMargin=dp(12);c.setLayoutParams(cp);}label(c,title,20,WHITE,true,0);label(c,description,14,MUTED,false,8);if(retry!=null)button(c,"Обновить",false,retry);
 }
 void login(){
  tab="profile";screen("RUDA Video","",true);
  LinearLayout hero=card(root,20);hero.setGravity(Gravity.CENTER_HORIZONTAL);hero.setPadding(dp(23),dp(30),dp(23),dp(25));
  Glyph mark=new Glyph("play",ACCENT);mark.setBackground(glass(27,true));mark.setPadding(dp(14),dp(14),dp(14),dp(14));add(hero,mark,80,80,0);
  TextView title=label(hero,"Ваш RUDA",30,WHITE,true,20);title.setGravity(Gravity.CENTER);
  TextView desc=label(hero,"Один аккаунт. Все ваши видео, история и избранное.",15,MUTED,false,10);desc.setGravity(Gravity.CENTER);
  loginProgress=new ProgressBar(this);loginProgress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));add(hero,loginProgress,32,32,18);
  loginStatus=label(hero,"",14,MUTED,false,12);loginStatus.setGravity(Gravity.CENTER);
  loginButton=button(hero,"Продолжить через Telegram",true,this::startLogin);
  button(hero,"Продолжить без аккаунта",false,()->open("home"));
  button(hero,"Настройки",false,this::settings);
  TextView fine=label(root,"Бесплатный просмотр 360p и 480p не требует регистрации. Пароли и Google-аккаунты не запрашиваем.",13,MUTED,false,20);fine.setGravity(Gravity.CENTER);
  loginState();
 }
 void loginState(){
  if(!tab.equals("profile")||loginStatus==null)return;
  loginProgress.setVisibility(polling||busy?View.VISIBLE:View.GONE);
  loginStatus.setText(busy?"Создаём защищённую ссылку…":polling?"Подтвердите вход в боте. Приложение войдёт автоматически.":"Быстрый вход без пароля");
  loginButton.setText(polling?"Открыть Telegram":"Продолжить через Telegram");loginButton.setEnabled(!busy);
 }
 void startLogin(){
  if(busy)return;if(polling){browser(telegramUrl);return;}
  busy=true;loginState();final int epoch=++loginEpoch;
  request("/auth/start",body(),data->{if(epoch!=loginEpoch)return;busy=false;challenge=data.getString("challenge");proof=data.getString("proof");telegramUrl=data.getString("telegram_url");polling=true;loginDeadline=SystemClock.elapsedRealtime()+300000;loginState();browser(telegramUrl);poll(epoch);},msg->{if(epoch!=loginEpoch)return;busy=false;loginState();toast(msg);});
 }
 void poll(int epoch){
  if(!polling||epoch!=loginEpoch||destroyed)return;
  if(SystemClock.elapsedRealtime()>=loginDeadline){polling=false;loginState();toast("Ссылка истекла. Начните вход заново.");return;}
  request("/auth/poll",body("challenge",challenge,"proof",proof),data->{
   if(epoch!=loginEpoch||!polling)return;String state=data.getString("status");
   if("approved".equals(state)){polling=false;busy=false;challenge="";proof="";token=data.getString("token");getPreferences(MODE_PRIVATE).edit().putString("session",token).apply();enter();}
   else if("pending".equals(state)){ui.postDelayed(()->poll(epoch),2500);}
   else{polling=false;loginState();toast("Ссылка истекла или вход отклонён");}
  },msg->{if(polling&&epoch==loginEpoch){ui.postDelayed(()->poll(epoch),4000);}});
 }
 void catalog(){
  boolean shorts=tab.equals("shorts");screen(shorts?"Shorts":"RUDA Video","",true);
  if(!shorts){
   LinearLayout greetingBox=col();greetingBox.setPadding(dp(16),dp(6),dp(16),dp(4));add(root,greetingBox,-1,-2,0);label(greetingBox,greeting(),14,MUTED,false,0);
   LinearLayout search=row();search.setPadding(dp(13),0,dp(12),0);search.setBackground(glass(22,false));LinearLayout.LayoutParams searchLp=lp(-1,46);searchLp.setMargins(dp(12),dp(5),dp(12),0);root.addView(search,searchLp);homeSearch=search;search.setVisibility(searchVisible||!query.isEmpty()?View.VISIBLE:View.GONE);Glyph g=new Glyph("search",MUTED);add(search,g,22,22,0);
   EditText input=new EditText(this);input.setSingleLine(true);input.setTextSize(15);input.setTextColor(WHITE);input.setHintTextColor(MUTED);input.setHint("Поиск видео");input.setBackgroundColor(Color.TRANSPARENT);input.setPadding(dp(12),0,0,0);input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.addView(input,new LinearLayout.LayoutParams(0,-1,1));input.setText(query);homeSearchInput=input;
   input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int x){}public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();renderFeed();if(pendingSearch!=null)ui.removeCallbacks(pendingSearch);pendingSearch=()->{if(tab.equals("home"))loadCatalog(filtersRef,false);};ui.postDelayed(pendingSearch,550);}public void afterTextChanged(Editable e){}});
  }
  LinearLayout filters=row();filters.setPadding(dp(12),0,dp(12),0);HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);hs.addView(filters);if(!shorts)add(root,hs,-1,-2,5);
  feed=col();add(root,feed,-1,-2,8);
  filtersRef=filters;loadCatalog(filters,shorts);
  if(!shorts){final int g=generation;shortsVideos=new JSONArray();request("/catalog?kind=shorts&q=",null,r->{if(g!=generation)return;JSONArray arr=r.optJSONArray("videos");if(arr!=null)shortsVideos=arr;if(!loading&&query.isEmpty())renderFeed();},m->{});}
 }
 void toggleSearch(){if(homeSearch==null||!tab.equals("home"))return;searchVisible=homeSearch.getVisibility()!=View.VISIBLE;homeSearch.setVisibility(searchVisible?View.VISIBLE:View.GONE);android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(searchVisible){homeSearchInput.requestFocus();imm.showSoftInput(homeSearchInput,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}else{imm.hideSoftInputFromWindow(homeSearchInput.getWindowToken(),0);homeSearchInput.clearFocus();if(!query.isEmpty())homeSearchInput.setText("");}}
 void loadCatalog(LinearLayout filters,boolean shorts){
  final int gen=generation; final String term=query; loading=true;renderFeed();
  String path="/catalog?kind="+(shorts?"shorts":"videos")+"&q="+Uri.encode(shorts?"":term);
  request(path,null,data->{if(gen!=generation||(!shorts&&!term.equals(query)))return;loading=false;videos=data.optJSONArray("videos");if(videos==null)videos=new JSONArray();if(shorts)shortsVideos=videos;maxHeight=data.optInt("max_height",maxHeight);if(!shorts)renderFilters(filters);renderFeed();},msg->{if(gen!=generation||(!shorts&&!term.equals(query)))return;loading=false;feed.removeAllViews();empty(feed,"Нет соединения",msg+" · Проверьте адрес сервера и интернет.",this::catalog);});
 }
 void renderFilters(LinearLayout filters){
  filters.removeAllViews();LinkedHashSet<String> cats=new LinkedHashSet<>();cats.add("Все");for(int i=0;i<videos.length();i++){JSONObject v=videos.optJSONObject(i);if(v!=null){String cat=v.optString("category","Другое");if(!cat.equalsIgnoreCase("Музыка")&&!cat.equalsIgnoreCase("Music"))cats.add(cat);}}
  if(!cats.contains(category))category="Все";
  for(String cat:cats){TextView chip=pill(cat,cat.equals(category));LinearLayout.LayoutParams p=lp(-2,-2);p.rightMargin=dp(7);filters.addView(chip,p);tap(chip,()->{category=cat;renderFilters(filters);renderFeed();});}
 }
 void renderFeed(){
  if(feed==null||!(tab.equals("home")||tab.equals("shorts")))return;feed.removeAllViews();
  if(loading){ProgressBar bar=new ProgressBar(this);bar.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));LinearLayout.LayoutParams p=lp(32,32);p.gravity=Gravity.CENTER;p.topMargin=dp(36);feed.addView(bar,p);return;}
  boolean shorts=tab.equals("shorts");int count=0;
  if(!shorts&&query.isEmpty()&&category.equals("Все"))shortShelf();
  for(int i=0;i<videos.length();i++){JSONObject v=videos.optJSONObject(i);if(v==null||v.optBoolean("short",false)!=shorts||v.optBoolean("diagnostic",false)||v.optString("title").toLowerCase(Locale.ROOT).contains("(синтетика)"))continue;
   if(!shorts&&!category.equals("Все")&&!category.equals(v.optString("category","Другое")))continue;
   if(!shorts&&!v.optBoolean("remote",false)&&!(v.optString("title")+" "+v.optString("channel")+" "+v.optString("category")).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
   videoCard(feed,v);count++;
  }
  if(count==0)empty(feed,shorts?"Пока нет Shorts":"Пока нет видео",query.isEmpty()?"Сервер пока не вернул доступные видео.":"Ничего не найдено по этому запросу.",this::catalog);

 }
 void shortShelf(){
  int count=0;HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout shelf=row();hs.addView(shelf);
  for(int i=0;i<shortsVideos.length()&&count<10;i++){JSONObject v=shortsVideos.optJSONObject(i);if(v==null||!v.optBoolean("short",false))continue;count++;
   FrameLayout tile=new FrameLayout(this);tile.setBackground(solid(0xff27292b,14));tile.setClipToOutline(true);int width=Math.max(130,Math.round((getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density-6)/2));LinearLayout.LayoutParams lp=lp(width,Math.round(width*1.12f));lp.rightMargin=dp(4);shelf.addView(tile,lp);ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);tile.addView(img,new FrameLayout.LayoutParams(-1,-1));String thumb=v.optString("thumbnail","");if(thumb.startsWith("/thumbnail/"))loadImage(thumb,img);
   TextView title=text(v.optString("title","Shorts"),14,WHITE,true);title.setMaxLines(3);title.setPadding(dp(9),dp(14),dp(9),dp(10));title.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xd9000000}));tile.addView(title,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));tap(tile,()->playDefault(v));
  }
  if(count>0){add(feed,hs,-1,-2,3);}
 }
 void videoCard(LinearLayout parent,JSONObject v){
  LinearLayout card=col();card.setBackground(solid(0xff1d1e20,0));card.setClipToOutline(true);add(parent,card,-1,-2,12);
  FrameLayout cover=new FrameLayout(this);cover.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff395367,0xff1a2636}));add(card,cover,-1,Math.round((getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density)*9/16),0);
  ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(image,new FrameLayout.LayoutParams(-1,-1));

  String duration=v.optString("duration","");if(!duration.isEmpty()){TextView time=pill(duration,false);time.setBackground(solid(0xb9000000,8));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);p.setMargins(0,0,dp(10),dp(10));cover.addView(time,p);}
  String thumb=v.optString("thumbnail","");if(thumb.startsWith("/thumbnail/"))loadImage(thumb,image);
  LinearLayout info=col();info.setPadding(dp(12),dp(12),dp(12),dp(14));add(card,info,-1,-2,0);
  TextView videoTitle=label(info,v.optString("title","Видео"),16,WHITE,true,0);videoTitle.setMaxLines(2);
  LinearLayout meta=row();add(info,meta,-1,-2,9);ImageView av=new ImageView(this);av.setBackground(solid(0xff5b6568,22));av.setClipToOutline(true);av.setScaleType(ImageView.ScaleType.CENTER_CROP);add(meta,av,36,36,0);
  String avatar=v.optString("channel_avatar","");if(avatar.startsWith("/thumbnail/"))loadImage(avatar,av);
  LinearLayout details=col();details.setPadding(dp(10),0,dp(4),0);meta.addView(details,new LinearLayout.LayoutParams(0,-2,1));label(details,v.optString("channel",""),14,MUTED,true,0);
  label(details,v.optString("views","")+(v.optString("published","").isEmpty()?"":" · "+v.optString("published")),12,MUTED,false,4);
  TextView more=text("⋯",24,WHITE,true);add(meta,more,32,36,0);tap(more,()->new AlertDialog.Builder(this).setItems(new String[]{"Выбрать качество","В избранное"},(d,w)->{if(w==0)quality(v,0);else if(token.isEmpty())login();else request("/favorites/add",body("video_id",v.optString("id")),r->toast("Сохранено"));}).show());
  tap(card,()->playDefault(v));
 }
 void loadImage(String path,ImageView view){
  images.execute(()->{HttpURLConnection c=null;try{URL u=new URL(BuildConfig.API_URL+path);c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);if(c.getResponseCode()!=200)return;
   ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>3000000)return;out.write(b,0,n);}}byte[] bytes=out.toByteArray();BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);opts.inSampleSize=Math.max(1,Math.max(opts.outWidth,opts.outHeight)/900);opts.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(bitmap!=null)ui.post(()->{if(!destroyed&&view.isAttachedToWindow())view.setImageBitmap(bitmap);});
  }catch(Exception ignored){}finally{if(c!=null)c.disconnect();}});
 }
 boolean contains(JSONArray a,int h){if(a==null)return false;for(int i=0;i<a.length();i++)if(a.optInt(i)==h)return true;return false;}
 String tier(int h){return h<=480?"FREE":h<=1440?"PLUS":"ULTRA";}
 void quality(JSONObject video,int selected){
  if(video.optBoolean("remote")&&!video.has("resolved")){resolveRemote(video,v->quality(v,selected));return;}
  Dialog d=new Dialog(this);LinearLayout panel=col();panel.setPadding(dp(20),dp(12),dp(20),dp(22));panel.setBackground(glass(29,true));
  View handle=new View(this);handle.setBackground(solid(0x88dde7ef,4));LinearLayout.LayoutParams hp=lp(42,4);hp.gravity=Gravity.CENTER;panel.addView(handle,hp);
  label(panel,"Качество видео",23,WHITE,true,16);label(panel,token.isEmpty()?"FREE · гостевой доступ":account.optString("plan","FREE")+" · ваш тариф",13,MUTED,false,8);
  JSONArray offered=video.optJSONArray("offered_qualities");JSONArray allowed=video.optJSONArray("qualities");if(offered==null)offered=allowed;
  int[] heights={360,480,720,1080,1440,2160};String[] titles={"360p","480p","720p HD","1080p Full HD","1440p 2K","2160p 4K"};
  for(int i=0;i<heights.length;i++){
   final int h=heights[i];boolean available=contains(offered,h),locked=h>maxHeight||!contains(allowed,h);LinearLayout line=row();line.setPadding(dp(12),0,dp(12),0);if(h==selected)line.setBackground(solid(0x335da8cb,15));add(panel,line,-1,48,2);
   TextView t=text(titles[i],16,available?(h==selected?ACCENT:WHITE):MUTED,true);add(line,t,-2,-2,0);spacer(line);
   if(available&&locked){Glyph lock=new Glyph("lock",MUTED);add(line,lock,18,18,0);TextView tag=text("  "+tier(h),12,MUTED,true);add(line,tag,-2,-2,0);}
   else if(available&&h==selected){Glyph check=new Glyph("check",ACCENT);add(line,check,20,20,0);}
   else if(!available)add(line,text("Нет потока",12,MUTED,false),-2,-2,0);
   if(available)tap(line,()->{d.dismiss();if(locked){open("plans");toast("Требуется "+tier(h));}else play(video,h,player==null?0:(int)Math.min(Integer.MAX_VALUE,player.getCurrentPosition()));});
  }
  button(panel,"Закрыть",false,d::dismiss);
  d.setContentView(panel);Window w=d.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.55f);w.setGravity(Gravity.BOTTOM);w.setWindowAnimations(android.R.style.Animation_Dialog);w.setLayout(-1,-2);}
  d.show();if(w!=null)w.setLayout(-1,-2);fade(panel);
 }
 void play(JSONObject video,int height,int position){
  String id=video.optString("id"),title=video.optString("title","Видео");final int gen=generation;
  request("/play",body("video_id",id,"height",String.valueOf(height)),r->{if(gen!=generation)return;
   String path=r.getString("path");if(!path.startsWith("/media/"))throw new IOException("Invalid media path");screen("RUDA Video","",false);tab="player";playingShort=video.optBoolean("short",false)?id:"";
   streamPlayer(Uri.parse(BuildConfig.API_URL+path),height,position,false,r.optString("mime_type",""),r.optJSONArray("subtitles"),video.optBoolean("short",false));
   label(root,title,23,WHITE,true,16);label(root,video.optString("channel","RUDA"),14,MUTED,false,6);
   LinearLayout tools=card(root,16);String channelId=video.optString("channel_id","");if(!channelId.isEmpty())button(tools,"Подписаться на канал",false,()->{if(token.isEmpty())login();else request("/subscriptions/add",body("channel_id",channelId),x->toast("Подписка добавлена"));});button(tools,"Качество  ·  "+height+"p",true,()->quality(video,height));
   button(tools,"Субтитры",false,()->tracks(androidx.media3.common.C.TRACK_TYPE_TEXT));button(tools,"Озвучка",false,()->tracks(androidx.media3.common.C.TRACK_TYPE_AUDIO));button(tools,"Скорость",false,()->chooseSpeed());
   if(video.optBoolean("short",false))button(tools,"Следующий Shorts",false,()->nextShort(id));
   button(tools,"В избранное",false,()->{if(token.isEmpty())login();else request("/favorites/add",body("video_id",id),x->toast("Добавлено в избранное"));});
   LinearLayout comments=card(root,14);label(comments,"Комментарии",19,WHITE,true,0);button(comments,"Показать комментарии",false,()->showComments(id,comments));
  });
 }
 void releasePlayback(){
  if(player!=null){player.release();player=null;}
  if(nativePlayer!=null){nativePlayer.stop();nativePlayer.detachViews();nativePlayer.release();nativePlayer=null;}
  if(vlc!=null){vlc.release();vlc=null;}
  if(localFd!=null){try{localFd.close();}catch(IOException ignored){}localFd=null;}
 }
 synchronized SimpleCache cache(){
  if(guestCache==null)guestCache=new SimpleCache(new File(getCacheDir(),"guest-media-v1"),new LeastRecentlyUsedCacheEvictor(256L*1024*1024),new StandaloneDatabaseProvider(getApplicationContext()));
  return guestCache;
 }
 void streamPlayer(Uri uri,int height,int position,boolean local){streamPlayer(uri,height,position,local,"",null,false);}
 void streamPlayer(Uri uri,int height,int position,boolean local,String mime,JSONArray subtitles,boolean vertical){
  FrameLayout frame=new FrameLayout(this);frame.setBackground(solid(0xff000000,20));frame.setClipToOutline(true);add(root,frame,-1,vertical?Math.min(520,Math.round(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density*.62f)):Math.round(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density*9/16)-20,8);
  PlayerView view=new PlayerView(this);view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);view.setControllerAutoShow(true);frame.addView(view,new FrameLayout.LayoutParams(-1,-1));
  DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setConnectTimeoutMs(12000).setReadTimeoutMs(20000).setAllowCrossProtocolRedirects(false);
  if(!local&&!token.isEmpty()){HashMap<String,String> headers=new HashMap<>();headers.put("Authorization","Bearer "+token);http.setDefaultRequestProperties(headers);}
  androidx.media3.datasource.DataSource.Factory ds=new DefaultDataSource.Factory(this,http);
  // Only public guest streams are cached. Paid content must pass the server check each time.
  if(!local&&token.isEmpty()&&height<=480)ds=new CacheDataSource.Factory().setCache(cache()).setUpstreamDataSourceFactory(ds).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
  player=new ExoPlayer.Builder(this,new DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new DefaultMediaSourceFactory(this).setDataSourceFactory(ds)).build();
  view.setPlayer(player);MediaItem.Builder item=new MediaItem.Builder().setUri(uri);if(!mime.isEmpty())item.setMimeType(mime);ArrayList<MediaItem.SubtitleConfiguration> subs=new ArrayList<>();if(subtitles!=null)for(int i=0;i<subtitles.length();i++){JSONObject sub=subtitles.optJSONObject(i);if(sub==null)continue;String sp=sub.optString("path");if(!sp.startsWith("/media/"))continue;subs.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(BuildConfig.API_URL+sp)).setMimeType(sub.optString("mime_type","text/vtt")).setLanguage(sub.optString("language","")).build());}item.setSubtitleConfigurations(subs);player.setMediaItem(item.build());player.setPlaybackSpeed(prefs().getFloat("speed",1f));if(position>0)player.seekTo(position);
  player.addListener(new Player.Listener(){@Override public void onPlayerError(PlaybackException error){toast("Ошибка воспроизведения: "+error.getErrorCodeName());}});
  player.prepare();player.setPlayWhenReady(prefs().getBoolean("autoplay",true));
 }
 void mediaLab(){
  screen("Медиалаборатория","Локальный плеер, кодеки и диагностика устройства.",false);tab="lab";
  LinearLayout c=card(root,12);label(c,"RUDA Media Engine",22,WHITE,true,0);label(c,"Media3 / ExoPlayer · аппаратное декодирование · LibVLC",14,MUTED,false,8);
  button(c,"Открыть видео с устройства (VLC)",true,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK_VIDEO);});
  button(c,"Открыть видео с устройства (Media3)",false,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK_VIDEO+1);});
  button(c,"Вырезать первые 10 секунд MP4",false,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/mp4");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK_CLIP);});
  /* LinearLayout tests=card(root,12);label(tests,"Встроенные тесты",20,WHITE,true,0);label(tests,"Калибровка движения, цвета и декодирования. Это локальные тесты, не контент подписки.",13,MUTED,false,8);
  String[] files={"motion-4k.mp4","motion-1080.mp4","color-720.mp4"};String[] titles={"4K · тест движения","1080p60 · плавность","720p · цвет и звук"};
  for(int n=0;n<files.length;n++){String file=files[n],title=titles[n];button(tests,title,false,()->{screen(title,"Локальный тест · Media3",false);tab="labplayer";streamPlayer(Uri.parse("asset:///diagnostics/"+file),480,0,true);button(root,"Назад",false,this::mediaLab);});}
  */ LinearLayout settings=card(root,12);label(settings,"Кэш открытых видео",20,WHITE,true,0);label(settings,"До 256 МБ на диске. Платные потоки не сохраняются.",13,MUTED,false,8);
  button(settings,"Очистить кэш",false,()->{worker.execute(()->{try{SimpleCache sc=cache();for(String key:sc.getKeys())sc.removeResource(key);ui.post(()->toast("Кэш очищен"));}catch(Exception e){ui.post(()->toast("Не удалось очистить кэш"));}});});
  label(settings,"Архитектура: "+android.os.Build.SUPPORTED_ABIS[0],13,MUTED,false,12);
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  if(requestCode==PICK_CLIP){clipSource=uri;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("video/mp4");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"RUDA-clip.mp4");startActivityForResult(i,SAVE_CLIP);return;}
  if(requestCode==SAVE_CLIP){Uri source=clipSource;clipSource=null;if(source!=null){toast("Обработка видео…");worker.execute(()->exportClip(source,uri));}return;}
  if(requestCode==PICK_VIDEO+1){screen("Локальное видео","Media3 / ExoPlayer",false);tab="labplayer";streamPlayer(uri,480,0,true);button(root,"Назад",false,this::mediaLab);}
  else if(requestCode==PICK_VIDEO)openVlc(uri);
 }
 void exportClip(Uri src,Uri dest){
  android.media.MediaExtractor extractor=new android.media.MediaExtractor();
  android.media.MediaMuxer muxer=null;boolean started=false;
  try(ParcelFileDescriptor out=getContentResolver().openFileDescriptor(dest,"rwt")){
   if(out==null)throw new IOException("Output unavailable");
   extractor.setDataSource(this,src,null);
   muxer=new android.media.MediaMuxer(out.getFileDescriptor(),android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
   HashMap<Integer,Integer> map=new HashMap<>();
   int cap=2*1024*1024;
   for(int i=0;i<extractor.getTrackCount();i++){
    android.media.MediaFormat fmt=extractor.getTrackFormat(i);String mime=fmt.getString(android.media.MediaFormat.KEY_MIME);
    if("video/avc".equals(mime)||"video/hevc".equals(mime)||"audio/mp4a-latm".equals(mime)){
     map.put(i,muxer.addTrack(fmt));extractor.selectTrack(i);
     if(fmt.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE))cap=Math.max(cap,Math.min(32*1024*1024,fmt.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)));
    }
   }
   if(map.isEmpty())throw new IOException("No supported MP4 tracks");
   muxer.start();started=true;
   java.nio.ByteBuffer buf=java.nio.ByteBuffer.allocateDirect(cap);
   android.media.MediaCodec.BufferInfo info=new android.media.MediaCodec.BufferInfo();
   long first=-1;
   while(true){
    if(Thread.currentThread().isInterrupted())throw new IOException("Cancelled");
    int track=extractor.getSampleTrackIndex();if(track<0)break;
    long ts=extractor.getSampleTime();if(first<0)first=ts;if(ts-first>=10000000L)break;
    buf.clear();int size=extractor.readSampleData(buf,0);if(size<0)break;
    if(size>buf.capacity())throw new IOException("Sample too large");
    int flags=(extractor.getSampleFlags()&android.media.MediaExtractor.SAMPLE_FLAG_SYNC)!=0?android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
    info.set(0,size,Math.max(0,ts-first),flags);
    if(map.containsKey(track))muxer.writeSampleData(map.get(track),buf,info);
    extractor.advance();
   }
   muxer.stop();started=false;muxer.release();muxer=null;
   ui.post(()->{if(!destroyed)toast("Фрагмент сохранён");});
  }catch(Exception e){ui.post(()->{if(!destroyed)toast("Не удалось обработать MP4");});}
  finally{extractor.release();if(muxer!=null){if(started)try{muxer.stop();}catch(Exception ignored){}muxer.release();}}
 }
 void openVlc(Uri uri){
  screen("Локальное видео","LibVLC · нативные кодеки",false);tab="labplayer";
  try{
   localFd=getContentResolver().openFileDescriptor(uri,"r");if(localFd==null)throw new IOException("No file");
   ArrayList<String> opts=new ArrayList<>();opts.add("--no-video-title-show");
   vlc=new LibVLC(this,opts);nativePlayer=new MediaPlayer(vlc);
   VLCVideoLayout layout=new VLCVideoLayout(this);add(root,layout,-1,250,10);nativePlayer.attachViews(layout,null,false,false);
   Media media=new Media(vlc,localFd.getFileDescriptor());media.setHWDecoderEnabled(true,false);nativePlayer.setMedia(media);media.release();
   nativePlayer.setEventListener(event->{if(event.type==MediaPlayer.Event.EncounteredError)ui.post(()->toast("LibVLC не смог открыть файл"));});
   nativePlayer.play();
   button(root,"Пауза / продолжить",true,()->{if(nativePlayer!=null){if(nativePlayer.isPlaying())nativePlayer.pause();else nativePlayer.play();}});
   button(root,"−10 секунд",false,()->{if(nativePlayer!=null)nativePlayer.setTime(Math.max(0,nativePlayer.getTime()-10000));});
   button(root,"+10 секунд",false,()->{if(nativePlayer!=null)nativePlayer.setTime(nativePlayer.getTime()+10000);});
   button(root,"Назад",false,this::mediaLab);
  }catch(Exception|LinkageError e){releasePlayback();toast("Не удалось запустить нативный плеер");button(root,"Назад",false,this::mediaLab);}
 }
 @Override protected void onStop(){super.onStop();if(player!=null)player.pause();if(nativePlayer!=null&&nativePlayer.isPlaying())nativePlayer.pause();}
 void plans(){
  screen("Подписки","Больше качества. Один аккаунт RUDA.",true);
  String[] names={"FREE","PLUS","ULTRA"},caps={"До 480p","До 1440p · 2K","До 2160p · 4K"},details={"360p и 480p · без регистрации","720p HD, 1080p Full HD, 1440p 2K","Все разрешения, включая 4K"};
  for(int i=0;i<3;i++){final int index=i;LinearLayout c=card(root,12);LinearLayout r=row();add(c,r,-1,-2,0);add(r,text(names[i],22,i==2?0xfff0d7a2:ACCENT,true),-2,-2,0);spacer(r);add(r,pill(i==0?"Бесплатно":"Через Telegram",false),-2,-2,0);label(c,caps[i],20,WHITE,true,14);label(c,details[i],14,MUTED,false,7);
   boolean active=names[i].equals(token.isEmpty()?"FREE":account.optString("plan","FREE"));button(c,active?"Текущий тариф":i==0?"Смотреть бесплатно":token.isEmpty()?"Войти через Telegram":"Управление в Telegram",i>0&&!active,()->{if(index==0||active){open("home");return;}if(token.isEmpty()){login();return;}String url=account.optString("bot_url","");if(url.isEmpty())request("/me",null,data->{account=data;browser(data.getString("bot_url"));});else browser(url);});
  }
  label(root,"Тарифы действуют только для каталога RUDA. Оплата пока не подключена.",12,MUTED,false,15);
 }
 void profile(){
  if(token.isEmpty()){login();return;}
  screen("Профиль","Ваши данные синхронизируются с сервером.",true);final int gen=generation;
  LinearLayout hero=card(root,14);TextView avatar=text("R",34,ACCENT,true);avatar.setGravity(Gravity.CENTER);avatar.setBackground(glass(28,true));add(hero,avatar,70,70,0);
  TextView name=label(hero,account.optString("name","RUDA"),24,WHITE,true,12);TextView plan=label(hero,account.optString("plan","FREE")+" · до "+maxHeight+"p",14,ACCENT,true,8);
  request("/me",null,data->{if(gen!=generation)return;account=data;maxHeight=data.optInt("max_height",480);name.setText(data.optString("name","RUDA"));plan.setText(data.optString("plan","FREE")+" · до "+maxHeight+"p");avatar.setText(name.getText().length()>0?name.getText().subSequence(0,1):"R");});
  LinearLayout lib=card(root,14);button(lib,"История просмотров",false,()->library(false));button(lib,"Избранное",false,()->library(true));button(lib,"Мой тариф",false,()->open("plans"));button(lib,"Настройки",false,this::settings);button(lib,"Выйти",false,()->request("/logout",body(),r->{clear();open("home");}));
 }
 void library(boolean favorites){
  if(token.isEmpty()){login();return;}screen(favorites?"Избранное":"История","Хранится на сервере.",false);tab="library";final int gen=generation;button(root,"Назад в профиль",false,()->open("profile"));
  if(!favorites)button(root,"Очистить историю",false,()->new AlertDialog.Builder(this).setMessage("Удалить всю историю?").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->request("/history/clear",body(),r->library(false))).show());
  request(favorites?"/favorites":"/history",null,r->{if(gen!=generation)return;JSONArray a=r.getJSONArray("videos");if(a.length()==0)empty(root,"Здесь пока пусто","Видео появятся после просмотра или добавления.",null);
   for(int i=0;i<a.length();i++){JSONObject v=a.getJSONObject(i);LinearLayout c=card(root,10);String id=v.getString("id");label(c,v.optString("title"),17,WHITE,true,0);
    if(!favorites)label(c,v.optInt("height")+"p",13,MUTED,false,6);button(c,"Открыть",true,()->{if(id.startsWith("yt_")){try{playDefault(new JSONObject().put("id",id).put("remote",true));}catch(JSONException ex){toast("Ошибка видео");}return;}request("/catalog",null,data->{JSONArray list=data.getJSONArray("videos");for(int k=0;k<list.length();k++){JSONObject item=list.getJSONObject(k);if(id.equals(item.getString("id"))){quality(item,0);return;}}toast("Видео недоступно");});});
    if(favorites)button(c,"Удалить",false,()->request("/favorites/remove",body("video_id",id),x->library(true)));
   }
  });
 }

 android.content.SharedPreferences prefs(){return getPreferences(MODE_PRIVATE);}
 String today(){return java.time.LocalDate.now().toString();}
 String greeting(){int h=java.time.LocalTime.now().getHour();String n=displayName.isEmpty()?"":", "+displayName;String[] phrases={h<5?"Доброй ночи":h<12?"Доброе утро":h<18?"Добрый день":"Добрый вечер","Как дела","Рады видеть тебя","Самое время отдохнуть"};return phrases[java.time.LocalDate.now().getDayOfYear()%phrases.length]+n+(java.time.LocalDate.now().getDayOfYear()%phrases.length==1?"?":"!");}
 void launchHome(){if(token.isEmpty())open("home");else enter();}
 void welcome(boolean first){
  generation++;releasePlayback();tab="welcome";
  LinearLayout page=col();page.setGravity(Gravity.CENTER);page.setPadding(dp(26),dp(34),dp(26),dp(34));
  GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff345c74,0xff141a25,0xff513d3d});page.setBackground(bg);
  TextView brand=text("R U D A   V I D E O",16,WHITE,true);brand.setGravity(Gravity.CENTER);add(page,brand,-1,-2,0);
  page.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));
  TextView hello=text("Привет",64,WHITE,false);hello.setTypeface(Typeface.create("cursive",Typeface.NORMAL));hello.setGravity(Gravity.CENTER);add(page,hello,-1,110,0);
  TextView tagline=label(page,first?"Видео без границ":greeting(),17,WHITE,false,14);tagline.setGravity(Gravity.CENTER);
  EditText name=new EditText(this);name.setSingleLine(true);name.setTextColor(WHITE);name.setHintTextColor(MUTED);name.setHint("Как тебя называть?");name.setText(displayName);name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});name.setBackground(glass(18,true));name.setPadding(dp(16),dp(12),dp(16),dp(12));if(first)add(page,name,-1,55,26);
  page.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));
  Runnable finish=()->{if(first){displayName=name.getText().toString().trim();if(displayName.isEmpty())displayName="Гость";prefs().edit().putString("display_name",displayName).apply();}prefs().edit().putString("welcome_date",today()).apply();launchHome();};
  button(page,"Продолжить",false,finish);TextView tg=label(page,"Войти через Telegram",14,WHITE,false,18);tg.setGravity(Gravity.CENTER);tap(tg,()->{if(first){displayName=name.getText().toString().trim();if(displayName.isEmpty())displayName="Гость";prefs().edit().putString("display_name",displayName).apply();}prefs().edit().putString("welcome_date",today()).apply();login();});
  if(Build.VERSION.SDK_INT>=35)page.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(26),in.top+dp(24),dp(26),in.bottom+dp(24));return i;});
  setContentView(page);String[] words={"Привет","Hello","Bonjour","Hola","Ciao","Hallo","こんにちは","你好"};
  if(prefs().getBoolean("animations",true))ui.postDelayed(new Runnable(){int i=0;public void run(){if(destroyed||!tab.equals("welcome")||!hello.isAttachedToWindow())return;hello.animate().alpha(0).setDuration(220).withEndAction(()->{hello.setText(words[++i%words.length]);hello.animate().alpha(1).setDuration(300).start();}).start();ui.postDelayed(this,1700);}},1700);
 }
 void rename(){EditText input=new EditText(this);input.setSingleLine(true);input.setText(displayName);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});new AlertDialog.Builder(this).setTitle("Как тебя называть?").setView(input).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{String n=input.getText().toString().trim();if(!n.isEmpty()){displayName=n;prefs().edit().putString("display_name",n).apply();}settings();}).show();}
 void setting(LinearLayout group,String icon,String title,String value,Runnable action){LinearLayout r=row();r.setPadding(dp(2),dp(10),dp(2),dp(10));add(group,r,-1,-2,0);TextView i=text(icon,20,WHITE,false);i.setGravity(Gravity.CENTER);add(r,i,34,36,0);TextView t=text(title,15,WHITE,false);t.setPadding(dp(8),0,dp(8),0);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));if(!value.isEmpty()){TextView v=text(value,13,MUTED,false);v.setMaxWidth(dp(100));v.setGravity(Gravity.END);add(r,v,-2,-2,0);}TextView arrow=text(" ›",22,MUTED,false);add(r,arrow,20,36,0);tap(r,action);}
 LinearLayout group(String name){label(root,name,13,MUTED,true,22);return card(root,8);}
 void toggle(String key,boolean def){prefs().edit().putBoolean(key,!prefs().getBoolean(key,def)).apply();settings();}
 String on(String key,boolean def){return prefs().getBoolean(key,def)?"Вкл.":"Выкл.";}
 void choice(String title,String key,String[] values){new AlertDialog.Builder(this).setTitle(title).setItems(values,(d,w)->{prefs().edit().putString(key,values[w]).apply();settings();}).show();}
 void settings(){
  screen("Настройки","",false);tab="settings";
  LinearLayout a=group("Аккаунт");setting(a,"◎","Имя",displayName,this::rename);setting(a,"➤","Telegram",token.isEmpty()?"Войти":"Подключён",()->open("profile"));setting(a,"♔","Подписка",account.optString("plan","FREE"),()->open("plans"));
  LinearLayout b=group("Интерфейс");setting(b,"◐","Оформление","Матовое стекло",()->toast("Матовое стекло — текущая тема"));setting(b,"文","Язык","Русский",()->toast("Интерфейс пока доступен на русском"));setting(b,"✧","Анимации",on("animations",true),()->toggle("animations",true));setting(b,"☀","Ежедневное приветствие",on("daily",true),()->toggle("daily",true));setting(b,"▷","Посмотреть приветствие","",()->welcome(false));
  LinearLayout c=group("Воспроизведение");setting(c,"▤","Качество по умолчанию",prefs().getString("quality","480p"),()->choice("Качество","quality",new String[]{"360p","480p","720p","1080p","1440p","2160p"}));setting(c,"CC","Субтитры","В плеере",()->toast("Выбирайте доступную дорожку в плеере"));setting(c,"♫","Язык озвучки","В плеере",()->toast("Выбирайте доступную аудиодорожку в плеере"));setting(c,"↻","Автовоспроизведение",on("autoplay",true),()->toggle("autoplay",true));setting(c,"◷","Скорость",prefs().getFloat("speed",1f)+"×",this::chooseSpeed);
  LinearLayout d=group("Данные");setting(d,"▣","Очистить кэш","",()->{releasePlayback();worker.execute(()->{try{SimpleCache sc=cache();for(String k:sc.getKeys())sc.removeResource(k);ui.post(()->toast("Кэш очищен"));}catch(Exception e){ui.post(()->toast("Ошибка очистки"));}});});setting(d,"◷","История","",()->library(false));setting(d,"♡","Избранное","",()->library(true));
  LinearLayout e=group("Информация");setting(e,"♧","Политика конфиденциальности","",()->legal("Политика конфиденциальности","/legal/privacy"));setting(e,"≡","Условия использования","",()->legal("Условия использования","/legal/terms"));setting(e,"➤","Поддержка в Telegram","",()->request("/support",null,r->{String u=r.optString("telegram_url");if(u.startsWith("https://t.me/"))browser(u);else toast("Контакт поддержки не настроен");}));setting(e,"ⓘ","О приложении","1.0",()->new AlertDialog.Builder(this).setTitle("RUDA Video 1.0").setMessage("Независимый клиент. Воспроизведение Media3. Не связан с Google или YouTube.").setPositiveButton("OK",null).show());
 }
 void legal(String title,String endpoint){screen(title,"",false);tab="legal";final int g=generation;request(endpoint,null,r->{if(g==generation)label(root,r.getString("text"),15,WHITE,false,12);},m->{if(g==generation)empty(root,"Документ не опубликован","Оператор должен разместить актуальный текст на сервере.",()->legal(title,endpoint));});}
 void subscriptions(){screen("Подписки","Любимые каналы",true);if(token.isEmpty()){button(root,"Войти через Telegram",true,this::login);return;}final int g=generation;request("/subscriptions",null,r->{if(g!=generation)return;JSONArray channels=r.optJSONArray("channels");if(channels==null||channels.length()==0)empty(root,"Нет подписок","Подписки появятся после добавления каналов.",null);else for(int i=0;i<channels.length();i++){JSONObject c=channels.optJSONObject(i);if(c!=null){LinearLayout item=card(root,10);label(item,c.optString("name"),17,WHITE,true,0);button(item,"Отписаться",false,()->request("/subscriptions/remove",body("channel_id",c.optString("id")),x->subscriptions()));}}},m->{if(g==generation)empty(root,"Подписки недоступны",m,this::subscriptions);});}
 void playDefault(JSONObject v){if(v.optBoolean("remote")&&!v.has("resolved")){resolveRemote(v,this::playDefault);return;}int desired=480;try{desired=Integer.parseInt(prefs().getString("quality","480p").replace("p",""));}catch(Exception ignored){}JSONArray a=v.optJSONArray("qualities");int best=0;if(a!=null)for(int i=0;i<a.length();i++){int h=a.optInt(i);if(h<=Math.min(desired,maxHeight)&&h>best)best=h;}if(best>0)play(v,best,0);else quality(v,0);}
 void resolveRemote(JSONObject source,Done action){int g=generation;toast("Получаем доступные качества…");request("/details/"+Uri.encode(source.optString("id")),null,r->{if(g!=generation)return;r.put("resolved",true);r.put("short",source.optBoolean("short",r.optBoolean("short")));JSONArray offered=r.optJSONArray("offered_qualities");if(offered==null||offered.length()==0){toast("Источник не предоставил совместимых потоков");return;}action.accept(r);});}
 void nextShort(String id){boolean seen=false;for(int i=0;i<shortsVideos.length();i++){JSONObject v=shortsVideos.optJSONObject(i);if(v==null||!v.optBoolean("short",false))continue;if(seen){playDefault(v);return;}if(id.equals(v.optString("id")))seen=true;}open("shorts");}
 void showComments(String id,LinearLayout target){final int g=generation;request("/comments?video_id="+Uri.encode(id),null,r->{if(g!=generation)return;target.removeAllViews();label(target,"Комментарии",19,WHITE,true,0);JSONArray items=r.optJSONArray("comments");if(items==null||items.length()==0){label(target,"Нет доступных комментариев",14,MUTED,false,12);return;}for(int i=0;i<items.length()&&i<100;i++){JSONObject c=items.optJSONObject(i);if(c!=null){label(target,c.optString("author",""),14,WHITE,true,16);label(target,c.optString("text",""),14,MUTED,false,5);}}},m->toast("Комментарии недоступны")); }
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){if(!playingShort.isEmpty()){if(e.getActionMasked()==MotionEvent.ACTION_DOWN){touchStartX=e.getX();touchStartY=e.getY();}else if(e.getActionMasked()==MotionEvent.ACTION_UP){float dy=e.getY()-touchStartY,dx=e.getX()-touchStartX;if(touchStartY<getResources().getDisplayMetrics().heightPixels*.60f&&dy<-dp(100)&&Math.abs(dy)>Math.abs(dx)*1.5){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();nextShort(playingShort);return true;}}}return super.dispatchTouchEvent(e);}
 void tracks(int type){if(player==null)return;new androidx.media3.ui.TrackSelectionDialogBuilder(this,type==androidx.media3.common.C.TRACK_TYPE_AUDIO?"Озвучка":"Субтитры",player,type).setShowDisableOption(type==androidx.media3.common.C.TRACK_TYPE_TEXT).build().show();}
 void chooseSpeed(){String[] names={"0.5×","0.75×","1×","1.25×","1.5×","2×"};float[] speeds={.5f,.75f,1f,1.25f,1.5f,2f};new AlertDialog.Builder(this).setTitle("Скорость воспроизведения").setItems(names,(d,w)->{prefs().edit().putFloat("speed",speeds[w]).apply();if(player!=null)player.setPlaybackSpeed(speeds[w]);else settings();}).show();}

 @Override public void onBackPressed(){if(!tab.equals("home"))open("home");else super.onBackPressed();}
 @Override protected void onDestroy(){destroyed=true;polling=false;ui.removeCallbacksAndMessages(null);releasePlayback();worker.shutdownNow();images.shutdownNow();super.onDestroy();}
}
