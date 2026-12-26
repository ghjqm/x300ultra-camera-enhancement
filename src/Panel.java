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

public final class Panel extends Activity {
 private SharedPreferences store;
 private static volatile XposedService service;
 private static volatile java.lang.ref.WeakReference<Panel> current = new java.lang.ref.WeakReference<>(null);
 private static void update(XposedService s) {
  service = s;
  Panel p = current.get();
  if (p != null) p.runOnUiThread(() -> p.connect(s));
 }
 private static final XposedServiceHelper.OnServiceListener listener = new XposedServiceHelper.OnServiceListener() {
  public void onServiceBind(XposedService s) { update(s); }
  public void onServiceDied(XposedService s) { if (service == s) update(null); }
 };

 private int dp(int x) { return Math.round(x * getResources().getDisplayMetrics().density); }

 private GradientDrawable round(int color, int radiusDp, int strokeColor, int strokeDp) {
  GradientDrawable d = new GradientDrawable();
  d.setColor(color);
  d.setCornerRadius(dp(radiusDp));
  if (strokeDp > 0) d.setStroke(dp(strokeDp), strokeColor);
  return d;
 }

 private int checkLevel(String pkg) {
  try { return matchLevel(effectiveDevice(Build.DEVICE, draftDev), pkg, getPackageManager().getApplicationInfo(pkg, 0).sourceDir); }
  catch (Exception e) { return MATCH_NONE; }
 }
 private boolean check(String pkg) { return checkLevel(pkg) != MATCH_NONE; }


 private static final String REPO_URL="https://github.com/ghjqm/x300ultra-camera-enhancement";
 private static final int BG=0xff191919, CARD=0xff2b2b2b, WHITE=0xfffafafa, DIM=0xffb3b3b3, INK=0xff191919, CYAN=0xff22bbed;
 private static final int FEATURES=47, RECOMMENDED=7;
 private final String[] names={"总览","拍照","录像","相册","关于"};
 private final String[] titles={"X300 系列相机增强","拍照与人文风格","录像电影风格","相册与调色","关于与排错"};
 private final int[][] groups={{0,1,2,3,5},{2,3},{5},{0,1},{}};
 private final Toggle[] switches=new Toggle[6];
 private final TextView[] labels=new TextView[6];
 private final LinearLayout[] tabs=new LinearLayout[5],presets=new LinearLayout[3];
 private final TextView[] counts=new TextView[3];
 private final int[] modes={RECOMMENDED,FEATURES,0};
 private final ScrollView[] pages=new ScrollView[5];
 private final TextView[] status=new TextView[5],detail=new TextView[5],saveTitle=new TextView[4],hint=new TextView[4],ratio=new TextView[4];
 private final LinearLayout[] save=new LinearLayout[4],undo=new LinearLayout[4];
 private final View[][] bars=new View[4][];
 private TextView number,mode,connection,camInfo,galInfo,devModeInfo,btnAutoDevLabel,btnManualDevLabel;
 private LinearLayout btnAutoDev,btnManualDev;
 private Dial dial;
 private int saved,draft,allowed,page;
 private String savedDev=DEV_AUTO,draftDev=DEV_AUTO;
 private boolean refreshing,loaded,camScope,galScope;
 private String message="";
 private String version(String pkg){
  try{return getPackageManager().getPackageInfo(pkg,0).versionName;}catch(Exception e){return "未读取";}
 }
 private LinearLayout box(boolean vertical){
  LinearLayout l=new LinearLayout(this);
  l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
  if(!vertical)l.setGravity(Gravity.CENTER_VERTICAL);
  return l;
 }
 private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
 private void add(LinearLayout parent,View v,int top){
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(parent.getOrientation()==LinearLayout.VERTICAL?-1:-2,-2);
  lp.topMargin=dp(top);parent.addView(v,lp);
 }
 private void flex(LinearLayout parent,View v){parent.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
 private TextView text(String s,float size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
  t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1);t.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
  return t;
 }
 private TextView line(LinearLayout l,String s,float size,int color,boolean bold,int top){
  TextView t=text(s,size,color,bold);add(l,t,top);return t;
 }
 private LinearLayout card(LinearLayout parent,int color){
  LinearLayout l=box(true);l.setBackground(round(color,26,0,0));pad(l,18,16);add(parent,l,12);return l;
 }
 private void heading(LinearLayout body,int i){
  LinearLayout row=box(false),left=box(true),right=box(true);
  pad(row,4,4);add(body,row,0);flex(row,left);add(row,right,0);
  line(left,i==0?Build.DEVICE+"   ·   相机 "+version(CAM):"X300 系列相机增强   ·   "+names[i],11,DIM,false,0).setLetterSpacing(.045f);
  TextView title=line(left,titles[i],26,WHITE,true,7);
  title.setMaxLines(1);title.setAutoSizeTextTypeUniformWithConfiguration(14,26,1,android.util.TypedValue.COMPLEX_UNIT_SP);
  right.setPadding(dp(5),dp(17),0,0);
  status[i]=line(right,"",12,WHITE,true,0);detail[i]=line(right,"",11,DIM,false,4);
  detail[i].setGravity(Gravity.END);status[i].setGravity(Gravity.END);
  if(i==0||i==4)return;
  LinearLayout progress=box(false);add(body,progress,12);
  bars[i]=new View[groups[i].length];
  for(int k=0;k<bars[i].length;k++){
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(5),1);if(k>0)lp.leftMargin=dp(5);
   progress.addView(bars[i][k]=new View(this),lp);
  }
 }
 private void hero(LinearLayout body){
  FrameLayout f=new FrameLayout(this);f.setBackground(round(CARD,27,0,0));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(260));lp.topMargin=dp(11);body.addView(f,lp);
  dial=new Dial(this);
  int size=Math.min(204,Math.round(getResources().getConfiguration().screenWidthDp*.54f));
  FrameLayout.LayoutParams dl=new FrameLayout.LayoutParams(dp(size),dp(size),Gravity.END|Gravity.TOP);
  dl.rightMargin=dp(4);dl.topMargin=dp(5);f.addView(dial,dl);
  LinearLayout info=box(true);pad(info,19,20);f.addView(info,new FrameLayout.LayoutParams(-2,-2));
  line(info,"X500 影像增强",12,WHITE,true,0);line(info,"共 5 项功能",11,DIM,false,7);
  mode=line(info,"",11,DIM,false,6);
  LinearLayout readout=box(false);readout.setGravity(Gravity.BOTTOM);readout.setPadding(dp(14),0,0,dp(12));
  number=line(readout,"0",121,WHITE,true,0);number.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
  number.setTextScaleX(.8f);number.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,121);
  TextView caption=line(readout,"功能\n已选择",17,WHITE,true,0);caption.setPadding(dp(6),0,0,dp(7));
  f.addView(readout,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM));
 }
 private LinearLayout action(LinearLayout row,String label,int icon){
  LinearLayout l=box(false);Mark mark=new Mark(this,icon);
  mark.setBackground(round(icon==4?INK:0xffececec,24,0,0));
  l.addView(mark,dp(38),dp(38));line(l,label,13,INK,true,0).setPadding(dp(8),0,0,0);
  l.setMinimumHeight(dp(48));add(row,l,0);return l;
 }
 private void config(LinearLayout body,int i){
  LinearLayout c=card(body,WHITE),top=box(false);add(c,top,0);
  flex(top,text("当前配置",11,0xff555555,false));ratio[i]=line(top,"",11,0xff555555,false,0);
  saveTitle[i]=line(c,"",23,INK,true,10);hint[i]=line(c,"",14,0xff4d4d4d,false,6);
  LinearLayout row=box(false);add(c,row,10);
  save[i]=action(row,"保存配置",4);save[i].setOnClickListener(v->persist());
  flex(row,new View(this));undo[i]=action(row,"撤销更改",5);undo[i].setOnClickListener(v->{draft=saved;draftDev=savedDev;message="";recomputeMatch();render();});
 }
 private void shortcuts(LinearLayout body){
  LinearLayout row=box(false);add(body,row,12);
  String[] tags={"推荐配置","全部开启","全部关闭"};
  for(int j=0;j<3;j++){
   final int k=j;LinearLayout l=presets[k]=box(true);pad(l,12,13);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(k>0)lp.leftMargin=dp(9);row.addView(l,lp);
   line(l,tags[k],12,DIM,false,0);LinearLayout r=box(false);add(l,r,3);
   counts[k]=line(r,"",37,WHITE,true,0);counts[k].setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
   line(r," 项",12,DIM,true,8);
   l.setOnClickListener(v->{draft=k==2?0:(draft&16)|(modes[k]&allowed);message="";render();});
  }
 }
 private void feature(LinearLayout body,int bit,String title,String desc,String tag,String stat){
  LinearLayout c=card(body,CARD),r=box(false);add(c,r,0);
  flex(r,text(title,19,WHITE,true));Toggle t=switches[bit]=new Toggle(this);t.setContentDescription(title);
  r.addView(t,dp(52),dp(45));
  t.setOnCheckedChangeListener((v,on)->{if(refreshing)return;draft=on?draft|(1<<bit):draft&~(1<<bit);message="";render();});
  c.setOnClickListener(v->{if(t.isEnabled())t.toggle();else Toast.makeText(this,"请在总览检查版本和 LSPosed 作用域",Toast.LENGTH_SHORT).show();});
  line(c,desc,15,DIM,false,6).setLineSpacing(dp(5),1);
  LinearLayout footer=box(false);add(c,footer,16);labels[bit]=line(footer,tag,11,DIM,false,0);labels[bit].setTag(tag);
  View rule=new View(this);rule.setBackgroundColor(0xff494949);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(1),1);lp.setMargins(dp(10),0,dp(10),0);footer.addView(rule,lp);
  line(footer,stat,15,WHITE,true,0);
 }
 private void overview(LinearLayout body){
  hero(body);config(body,0);shortcuts(body);
  LinearLayout c=card(body,CARD);
  line(c,"适配基线",19,WHITE,true,0);
  line(c,"vivo X300 Ultra   ·   PD2547",14,WHITE,true,12);
  line(c,"相机  ≥ 16.3.2.51（已验 .51 / .55，更高版本自动兼容）",13,DIM,false,4);
  line(c,"vivo X300 Pro   ·   PD2502",14,WHITE,true,10);
  line(c,"相机  ≥ 16.3.2.62（兼容 16.3.2.65+）",13,DIM,false,4);
  line(c,"原厂相册  ≥ 11.0.8.6（双机型通用）",13,DIM,false,8);
  View rule=new View(this);rule.setBackgroundColor(0xff494949);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(16);c.addView(rule,lp);
  line(c,"当前设备",16,WHITE,true,15);
  line(c,Build.MODEL+"   ·   "+Build.DEVICE+"   ·   Android "+Build.VERSION.RELEASE+"\n"+Build.DISPLAY,13,DIM,false,7);
  devModeInfo=line(c,"",13,CYAN,true,10);
  LinearLayout devRow=box(false);add(c,devRow,10);
  btnAutoDev=box(false);btnAutoDev.setGravity(Gravity.CENTER);btnAutoDev.setMinimumHeight(dp(44));pad(btnAutoDev,10,8);
  btnAutoDevLabel=text("自动验证",13,WHITE,true);btnAutoDev.addView(btnAutoDevLabel);
  LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(0,-2,1);alp.rightMargin=dp(6);devRow.addView(btnAutoDev,alp);
  btnManualDev=box(false);btnManualDev.setGravity(Gravity.CENTER);btnManualDev.setMinimumHeight(dp(44));pad(btnManualDev,10,8);
  btnManualDevLabel=text("手动选择",13,WHITE,true);btnManualDev.addView(btnManualDevLabel);
  LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(0,-2,1);mlp.leftMargin=dp(6);devRow.addView(btnManualDev,mlp);
  btnAutoDev.setOnClickListener(v->{
   draftDev=DEV_AUTO;message="";recomputeMatch();render();
   boolean okC=check(CAM),okG=check(GAL);
   String msg=isSupportedDevice(Build.DEVICE)
    ?(okC&&okG?"自动验证通过："+deviceLabel(Build.DEVICE):"自动识别为 "+Build.DEVICE+"，请核对上方相机/相册版本")
    :"本机 "+Build.DEVICE+" 未自动匹配，可点击手动选择";
   Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();
  });
  btnManualDev.setOnClickListener(v->{
   String[] items={"自动验证（按本机 "+Build.DEVICE+"）","vivo X300 Ultra（PD2547）","vivo X300 Pro（PD2502）"};
   String[] vals={DEV_AUTO,DEV_U,DEV_P};
   int checked=DEV_U.equals(draftDev)?1:DEV_P.equals(draftDev)?2:0;
   new AlertDialog.Builder(this)
    .setTitle("选择机型配置")
    .setSingleChoiceItems(items,checked,(d,which)->{
     draftDev=vals[which];message="";recomputeMatch();render();d.dismiss();
     String eff=effectiveDevice(Build.DEVICE,draftDev);
     String res=(check(CAM)&&check(GAL))?"（相机/相册已匹配）":"（请核对版本校验结果）";
     Toast.makeText(this,"已切换至 "+deviceLabel(eff)+res,Toast.LENGTH_SHORT).show();
    })
    .setNegativeButton("取消",null)
    .show();
  });
  camInfo=line(c,"",13,WHITE,false,12);galInfo=line(c,"",13,WHITE,false,5);connection=line(c,"",13,DIM,false,7);
  c=card(body,CARD);line(c,"注意事项",19,WHITE,true,0);
  note(c,"01   启用模块","在 LSPosed 中勾选相机和相册。系统更新后请重新核对版本，应用代码校验不通过时，对应开关会锁定。");
  note(c,"02   保存与生效","预设只改变当前选择。保存后，请在系统应用信息中强行停止对应应用，再重新打开。");
  note(c,"03   试拍与隐私","正式拍摄前请检查成片和录像回放。坐标水印会显示拍摄位置，分享前请留意。");
  note(c,"04   异常恢复","如遇黑屏或卡顿，请选“全部关闭”并保存，或在 LSPosed 停用模块，再强行停止并重开相机或相册。");
  feature(body,4,"诊断日志","记录模块加载与拍摄信息。仅在排查问题时打开，日常使用建议关闭。","独立开关 · 不计入功能数","LOG");
 }
 private void note(LinearLayout c,String title,String body){
  line(c,title,15,WHITE,true,16);line(c,body,14,DIM,false,5).setLineSpacing(dp(4),1);
 }
 private void about(LinearLayout body){
  LinearLayout c=card(body,CARD);
  line(c,"开源仓库",19,WHITE,true,0);
  line(c,"X300 系列相机增强模块，在保留原厂计算摄影能力的基础上扩展 X500 色彩风格、坐标水印与相册调色。",14,DIM,false,8).setLineSpacing(dp(4),1);
  TextView urlView=line(c,REPO_URL,13,CYAN,true,12);
  Runnable openRepo=()->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(REPO_URL)));}
   catch(RuntimeException e){Toast.makeText(this,"未找到可用浏览器",Toast.LENGTH_SHORT).show();}
  };
  urlView.setOnClickListener(v->openRepo.run());
  LinearLayout row=box(false);add(c,row,12);
  LinearLayout btnOpen=box(false);btnOpen.setGravity(Gravity.CENTER);btnOpen.setMinimumHeight(dp(44));pad(btnOpen,10,8);
  btnOpen.setBackground(round(WHITE,22,0,0));
  btnOpen.addView(text("打开 GitHub",13,INK,true));
  LinearLayout.LayoutParams olp=new LinearLayout.LayoutParams(0,-2,1);olp.rightMargin=dp(6);row.addView(btnOpen,olp);
  btnOpen.setOnClickListener(v->openRepo.run());
  LinearLayout btnCopy=box(false);btnCopy.setGravity(Gravity.CENTER);btnCopy.setMinimumHeight(dp(44));pad(btnCopy,10,8);
  btnCopy.setBackground(round(0xff393939,22,0xff5a5a5a,1));
  btnCopy.addView(text("复制地址",13,WHITE,true));
  LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(0,-2,1);clp.leftMargin=dp(6);row.addView(btnCopy,clp);
  btnCopy.setOnClickListener(v->{
   ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
   if(cm!=null)cm.setPrimaryClip(ClipData.newPlainText("GitHub",REPO_URL));
   Toast.makeText(this,"已复制 GitHub 地址",Toast.LENGTH_SHORT).show();
  });

  c=card(body,CARD);
  line(c,"可能失效或回落的情况",19,WHITE,true,0);
  note(c,"01   高效图像（HEIF）与 RAW","柔灰、浓彩、当代电影、晴天（及 X300 Pro 的暖光、冷影、人文银盐）走应用层成片套色，目前仅支持 JPEG。如开启「高效图像」或拍摄 RAW，成片会跳过套色并回落原片，请关闭高效图像改用 JPEG。");
  note(c,"02   系统 OTA 或更新相机/相册","高于基线版本的相机和相册会自动进入「兼容放行」模式，启动时动态定位内部类，无需等待适配；低于基线的旧版本仍会锁定。如大版本更新导致个别功能失效，请开诊断日志并反馈。");
  note(c,"03   保存后未重开或未勾作用域","修改开关或切换机型并保存后，必须在系统应用信息中「强行停止」对应应用再重开；同时需确保 LSPosed 已启用模块并勾选相机和相册。");
  note(c,"04   临时 Root 重启后失效","使用临时 Root 运行 LSPosed 时，手机重启会清除临时环境导致模块暂停工作；重新激活后强行停止并重开相机或相册即可恢复。");
  note(c,"05   特殊拍摄模式与慢拍限制","前置镜头、夜景/专业及超高像素模式不走后置基础风格列表；动态照片（实况）或耗时超过 30 秒的多帧慢拍也可能因底层打包链路导致成片套色漏掉。");
  note(c,"06   录像电影风格的机型差异","X300 Pro 等机型缺少部分原厂录像色表目录，录像风格依赖底层 HAL 对共享内存 3D LUT 的支持；如遇预览卡顿、黑屏或无色彩变化，请在「录像」页关闭该项并重开相机。");

  c=card(body,CARD);
  line(c,"问题反馈",19,WHITE,true,0);
  line(c,"如遇到成片回落、闪退或新版本未适配，请先在「总览」开启「诊断日志」复现一次，再前往 GitHub 提交 Issue，附上机型、相机/相册版本号以及拍摄设置（JPEG/HEIF、实况、像素档位）。",14,DIM,false,8).setLineSpacing(dp(4),1);
 }
 private void buildPage(FrameLayout root,int i){
  ScrollView scroll=pages[i]=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
  root.addView(scroll,-1,-1);LinearLayout body=box(true);body.setPadding(dp(16),dp(12),dp(16),dp(102));scroll.addView(body);
  heading(body,i);
  if(i==0){overview(body);return;}
  if(i==4){about(body);return;}
  if(i==1){
   feature(body,2,"拍照 / 人文 / 风光 / 人像风格","在后置拍照、人文、风光与人像模式中补齐 X500 基础色彩风格（暖光、冷影、晴天、经典电影、当代电影、柔灰、浓彩，人文含人文银盐）。","后置四模式   ·   基础","X500");
   feature(body,3,"坐标无框水印","在原厂相机的水印菜单中加入坐标无框模板。开启后，请到相机内选择模板。","照片水印   ·   位置","无框");
  }else if(i==2){
   feature(body,5,"X500 电影风格","为后置录像加入 6 款电影风格，以及暖光、冷影两款色表。","后置录像   ·   SDR / 杜比 HDR","8 款");
   LinearLayout c=card(body,CARD);line(c,"录制前检查",17,WHITE,true,0);
   line(c,"先录制一段短片，回放检查色彩和流畅度。如切换风格后预览卡住，请关闭本项并保存，再强行停止并重开相机。",14,DIM,false,9);
  }else{
   feature(body,0,"全量 bit 风格","在原厂相册编辑器中加入 X500 系列色彩预设，供拍摄后再次调色。","相册编辑   ·   色彩","X500");
   feature(body,1,"晴天风格","在相册中编辑照片时，可单独选择晴天滤镜并调整效果。","相册编辑   ·   滤镜","晴天");
  }
  config(body,i);
 }
 private void enabled(View v,boolean yes){v.setEnabled(yes);v.setAlpha(yes?1:.42f);}
 private void render(){
  refreshing=true;
  boolean ready=store!=null,dirty=draft!=saved||!draftDev.equals(savedDev);
  int active=draft&FEATURES,n=Integer.bitCount(active);
  number.setText(loaded?""+n:"–");dial.setCount(n);
  String preset="自定义配置";
  for(int j=0;j<3;j++){
   int mask=modes[j]&allowed;
   boolean chosen=ready&&active==mask&&(j==2||mask!=0)&&(j!=0||mask!=(FEATURES&allowed));
   if(chosen)preset=new String[]{"推荐配置","全部开启","全部关闭"}[j];
   counts[j].setText(ready?""+Integer.bitCount(mask):"–");
   presets[j].setBackground(round(chosen?0xff393939:CARD,21,0xff888888,chosen?1:0));
   enabled(presets[j],ready&&(j==2||mask!=0));
  }
  mode.setText(ready?preset:"等待连接");
  for(int i=0;i<6;i++){
   boolean ok=ready&&(allowed&(1<<i))!=0;
   enabled(switches[i],ok);switches[i].setChecked((draft&(1<<i))!=0);
   labels[i].setText(ok?(String)labels[i].getTag():ready?"未匹配 · 查看总览":"等待 LSPosed");
  }
  for(int i=0;i<4;i++){
   int total=0;
   if(i>0)for(int k=0;k<groups[i].length;k++){
    boolean on=(draft&(1<<groups[i][k]))!=0;if(on)total++;
    bars[i][k].setBackground(round(on?CYAN:0xff484848,5,0,0));
   }
   String state=!ready?"未连接":dirty?"待保存":"已保存";
   status[i].setText(i==0?(!ready?"未连接":dirty?"待保存":allowed==63?"配置就绪":"检查适配"):loaded?total+" / "+groups[i].length+" 已选":"未读取");
   detail[i].setText(i==0?"V "+version(MOD):state);
   ratio[i].setText(loaded?n+"  /  5 项":"未读取");
   saveTitle[i].setText(!ready?"等待 LSPosed":dirty?"待保存":"已保存");
   hint[i].setText(!ready?"请在 LSPosed 启用模块后重开面板。":!message.isEmpty()?message:dirty?"保存后请强行停止对应应用，再重新打开。":allowed!=63?"部分功能不可用，请查看总览中的版本与作用域。":"配置已读取。修改后请保存并重开对应应用。");
   enabled(save[i],ready&&dirty);enabled(undo[i],dirty);
  }
  status[4].setText("开源项目");
  detail[4].setText("V "+version(MOD));
  refreshing=false;
 }
 private void persist(){
  if(store==null)return;
  String s=Integer.toBinaryString(64|draft).substring(1);
  try{
   store.edit().putString(KEY_V2,s).putString(KEY_DEV,draftDev).apply();
   if(!s.equals(store.getString(KEY_V2,""))||!draftDev.equals(normalizeDevicePref(store.getString(KEY_DEV,DEV_AUTO))))throw new IllegalStateException();
   saved=draft;savedDev=draftDev;message="请强行停止对应应用，再重新打开以应用配置。";
  }catch(RuntimeException e){message="保存失败，请检查 LSPosed 连接。";}
  Toast.makeText(this,message,Toast.LENGTH_LONG).show();render();
 }
 private String report(String pkg,int level,boolean scope){
  String state=level==MATCH_NONE?"低于基线或不支持":level==MATCH_EXACT?(store==null?"已验证":scope?"已匹配":"未勾选作用域"):(store==null?"兼容放行":scope?"兼容放行（高于基线）":"未勾选作用域");
  return (pkg.equals(CAM)?"相机  ":"相册  ")+version(pkg)+"   ·   "+state;
 }
 private void recomputeMatch(){
  int g=checkLevel(GAL),c=checkLevel(CAM);
  if(store!=null){
   allowed=(g!=MATCH_NONE&&galScope?3:0)|(c!=MATCH_NONE&&camScope?44:0);
   if(allowed!=0)allowed|=16;
  }else{
   allowed=0;
  }
  camInfo.setText(report(CAM,c,camScope));
  galInfo.setText(report(GAL,g,galScope));
  boolean autoMode=DEV_AUTO.equals(draftDev);
  if(autoMode){
   devModeInfo.setText("当前模式：自动验证  ·  识别为 "+deviceLabel(Build.DEVICE)+(isSupportedDevice(Build.DEVICE)?"":"（未在适配列表）"));
  }else{
   devModeInfo.setText("当前模式：手动选择  ·  "+deviceLabel(draftDev)+(draftDev.equals(Build.DEVICE)?"":"（本机 "+Build.DEVICE+"）"));
  }
  btnAutoDev.setBackground(round(autoMode?WHITE:0xff393939,22,autoMode?0:0xff5a5a5a,autoMode?0:1));
  btnAutoDevLabel.setTextColor(autoMode?INK:WHITE);
  btnManualDev.setBackground(round(!autoMode?WHITE:0xff393939,22,!autoMode?0:0xff5a5a5a,!autoMode?0:1));
  btnManualDevLabel.setTextColor(!autoMode?INK:WHITE);
 }
 private void connect(XposedService s){
  if(isDestroyed())return;
  store=null;allowed=0;camScope=false;galScope=false;
  connection.setText("LSPosed 未连接");
  try{
   if(s!=null){
    java.util.List<String> scope=s.getScope();galScope=scope.contains(GAL);camScope=scope.contains(CAM);
    SharedPreferences prefs=s.getRemotePreferences(FILE);
    int mask=configV2(prefs.getString(KEY_V2,null),prefs.getString("photo_v1",null),prefs.getString(KEY,""));
    String storedDev=normalizeDevicePref(prefs.getString(KEY_DEV,DEV_AUTO));
    boolean clean=draft==saved&&draftDev.equals(savedDev);
    if(!loaded||clean||mask!=saved)draft=mask;
    if(!loaded||clean||!storedDev.equals(savedDev))draftDev=storedDev;
    saved=mask;savedDev=storedDev;loaded=true;
    connection.setText("LSPosed API "+s.getApiVersion()+"   ·   已连接");
    store=prefs;
   }
  }catch(RuntimeException e){connection.setText("LSPosed 读取失败，请重开面板");}
  recomputeMatch();render();
 }
 private void select(int i){
  if(i<0||i>=5)i=0;
  if(page==i)pages[i].smoothScrollTo(0,0);
  page=i;
  for(int j=0;j<5;j++){
   pages[j].setVisibility(i==j?View.VISIBLE:View.GONE);tabs[j].setSelected(i==j);
   tabs[j].setBackground(i==j?round(0xff414141,35,0,0):null);
  }
 }
 protected void onSaveInstanceState(Bundle b){
  super.onSaveInstanceState(b);b.putInt("page",page);b.putInt("saved",saved);b.putInt("draft",draft);b.putString("savedDev",savedDev);b.putString("draftDev",draftDev);b.putBoolean("loaded",loaded);
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  if(b!=null){page=b.getInt("page");saved=b.getInt("saved");draft=b.getInt("draft");savedDev=normalizeDevicePref(b.getString("savedDev"));draftDev=normalizeDevicePref(b.getString("draftDev"));loaded=b.getBoolean("loaded");}
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
  for(int i=0;i<5;i++)buildPage(root,i);
  LinearLayout nav=box(false);nav.setBackground(round(0xff292929,48,0xff101010,4));pad(nav,6,8);nav.setElevation(dp(10));
  for(int i=0;i<5;i++){
   final int k=i;LinearLayout t=tabs[i]=box(true);t.setGravity(Gravity.CENTER);t.setOnClickListener(v->select(k));
   t.addView(new Mark(this,i==4?6:i),dp(20),dp(20));line(t,names[i],11,WHITE,true,4).setGravity(Gravity.CENTER);
   nav.addView(t,new LinearLayout.LayoutParams(0,dp(56),1));
  }
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);lp.setMargins(dp(16),0,dp(16),dp(10));root.addView(nav,lp);
  root.setOnApplyWindowInsetsListener((v,w)->{
   v.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());return w;
  });
  setContentView(root);select(page);current=new java.lang.ref.WeakReference<>(this);
  connect(service);XposedServiceHelper.registerListener(listener);
 }
}
