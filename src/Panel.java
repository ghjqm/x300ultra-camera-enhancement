package cn.pd2547.x500;
import android.app.*;
import io.github.libxposed.service.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.widget.*;
import android.view.*;
import static cn.pd2547.x500.Profile.*;
public final class Panel extends Activity{
 private LinearLayout box;
 private SharedPreferences store;
 private final java.util.List<Button> buttons=new java.util.ArrayList<>();
 private static volatile XposedService service;
 private static volatile java.lang.ref.WeakReference<Panel> current=new java.lang.ref.WeakReference<>(null);
 private static void update(XposedService s){
  service=s; Panel p=current.get();if(p!=null)p.runOnUiThread(()->p.connect(s));
 }
 private static final XposedServiceHelper.OnServiceListener listener=new XposedServiceHelper.OnServiceListener(){
  public void onServiceBind(XposedService s){update(s);}
  public void onServiceDied(XposedService s){if(service==s)update(null);}
 };
 private void connect(XposedService s){
  if(isDestroyed())return;
  store=null;boolean g=false,c=false;int mask=0;
  String message="等待 LSPosed 服务连接。请确认模块已启用并重开面板。";
  try{
   if(s!=null){
    java.util.List<String> scope=s.getScope();
    g=scope.contains(GAL)&&check(GAL);c=scope.contains(CAM)&&check(CAM);
    SharedPreferences prefs=s.getRemotePreferences(FILE);
    mask=configV2(prefs.getString(KEY_V2,null),prefs.getString("photo_v1",null),prefs.getString(KEY,""));store=prefs;
    message="LSPosed API "+s.getApiVersion()+" 已连接 · 相册"+(g?"已匹配":"未匹配")+" · 相机"+(c?"已匹配":"未匹配")+"。保存后需重开目标应用。";
   }
  }catch(RuntimeException e){message="服务读取失败，请重开面板。";}
  for(int i=0;i<toggles.length;i++){toggles[i].setEnabled(store!=null&&(i<2?g:i==4?g||c:c));toggles[i].setChecked((mask&(1<<i))!=0);}
  for(Button b:buttons)b.setEnabled(store!=null);
  status.setText(message);status.setTextColor(store==null?0xffab4223:0xff47655d);
 }
 private final Switch[] toggles=new Switch[6];
 private TextView status;
 private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private TextView label(String s,int size,int color){
  TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);
  v.setPadding(0,dp(9),0,dp(6));v.setLineSpacing(dp(2),1);box.addView(v);return v;
 }
 private void item(int i,String name,int bits,boolean ok){
  Switch sw=new Switch(this);toggles[i]=sw;sw.setText(name);sw.setTextSize(16);sw.setTextColor(0xff173936);
  sw.setChecked((bits&(1<<i))!=0);sw.setEnabled(ok&&store!=null);sw.setMinHeight(dp(56));box.addView(sw);
 }
 private boolean check(String pkg){
  try{return matches(Build.DEVICE,pkg,getPackageManager().getApplicationInfo(pkg,0).sourceDir);}catch(Exception e){return false;}
 }
 private void button(String title,boolean clear){
  Button b=new Button(this);b.setText(title);b.setTextColor(clear?0xff234944:Color.WHITE);
  GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(16));bg.setColor(clear?0xffdfebe6:0xff126254);b.setBackground(bg);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));lp.topMargin=dp(10);box.addView(b,lp);
  buttons.add(b);b.setEnabled(store!=null);
  b.setOnClickListener(v->{
   String s="";
   for(int i=0;i<toggles.length;i++){Switch sw=toggles[i];if(clear)sw.setChecked(false);s=(sw.isEnabled()&&sw.isChecked()?"1":"0")+s;}
   boolean saved=false;try{store.edit().putString(KEY_V2,s).apply();saved=s.equals(store.getString(KEY_V2,""));}catch(RuntimeException ignored){}
   status.setText(saved?"已保存。请强行停止对应应用后重开，当前进程仍使用旧配置。":"保存失败，请检查框架状态。");
   Toast.makeText(this,saved?"已保存，请重开目标应用":"保存失败",Toast.LENGTH_LONG).show();
  });
 }
 @SuppressWarnings("deprecation") public void onCreate(Bundle state){
  super.onCreate(state);
  ScrollView sc=new ScrollView(this);sc.setBackgroundColor(0xfff6f8f5);
  box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);sc.addView(box);setContentView(sc);
  sc.setOnApplyWindowInsetsListener((v,w)->{box.setPadding(dp(22),w.getSystemWindowInsetTop()+dp(18),dp(22),dp(24)+w.getSystemWindowInsetBottom());return w;});

  int bits=store==null?0:bits(store.getString(KEY,""));
  boolean g=check(GAL),c=check(CAM);
  label("PD2547   /   实验版 0.4.1",13,0xff357768);
  label("X500 影像增强",27,0xff133731).setTypeface(Typeface.DEFAULT_BOLD);
  status=label("正在连接 LSPosed",14,0xff47655d);
  label("相册 11.0.8.6  ·  "+(g?"版本匹配":"不匹配或不可见"),14,0xff267566);
  item(0,"全量 bit 风格",bits,g);item(1,"晴天风格",bits,g);
  label("相机 16.3.2.51  ·  "+(c?"版本匹配":"不匹配或不可见"),14,0xff267566);
  item(2,"拍照与人文 · 基础风格",bits,c);item(3,"坐标无框水印",bits,c);item(5,"录像 · X500 电影与暖光冷影",bits,c);
  label("后置拍照与人文基础风格（含银盐、晴天/暖光/冷影原厂色表渲染），以及后置录像 6 款 X500 电影风格（SDR/杜比 HDR）与暖光/冷影。",13,0xff526660);
  item(4,"记录本次进程诊断",bits,c||g);
  button("保存配置",false);button("全部关闭并保存",true);
  label("首次使用建议只开相册两项与诊断。遇到异常，在 LSPosed 停用模块并强行停止目标应用，再重新打开。",13,0xff526660);
   current=new java.lang.ref.WeakReference<>(this);
  connect(service);
  XposedServiceHelper.registerListener(listener);
 }
}
