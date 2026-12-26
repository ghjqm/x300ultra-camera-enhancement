package cn.pd2547.x500;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

final class DexLocator {
 static final String[] CAMERA_SOURCES={
  "FilterParameter.java",
  "VivoCaptureRequestKey.java",
  "BaseProcessRequestCallback.java",
  "GalleryConnectWrapper.java",
  "VideoBaseContext.java",
  "NormalVideoContext.java",
  "AdvancedModuleUtil.java",
  "NightStyleFilterTypeInfoBuilder.java",
  "PortraitStyleFilterTypeInfoBuilder.java",
  "PhotoSavingRequest.java",
  "ThumbnailSavingRequest.java",
  "UFSThumbnailSavingRequest.java",
  "PhotoBaseContext.java",
  "ColorFilterTypeInfo.java",
  "ColorFilterTypeInfoFactory.java",
  "NormalRenderRequestBuilder.java",
  "PreviewRenderRequestBuilder.java",
  "RenderEngineCore.java",
  "StateRecordingCapturing_VideoBase.java",
  "StateRecording_VideoBase.java",
  "VMediaRecorderEncoder.java"
 };

 private DexLocator(){}

 private static int u32(byte[] d,int off){
  return (d[off]&0xff)|((d[off+1]&0xff)<<8)|((d[off+2]&0xff)<<16)|((d[off+3]&0xff)<<24);
 }

 private static int skipUleb(byte[] d,int pos){
  while(pos<d.length&&(d[pos++]&0x80)!=0){}
  return pos;
 }

 private static byte[] readEntry(ZipFile z,ZipEntry e)throws IOException{
  long sz=e.getSize();
  if(sz>64L*1024L*1024L)return null;
  try(InputStream in=z.getInputStream(e)){
   if(sz>0){
    int len=(int)sz;
    byte[] buf=new byte[len];
    int off=0;
    while(off<len){
     int r=in.read(buf,off,len-off);
     if(r<0)break;
     off+=r;
    }
    return off==len?buf:Arrays.copyOf(buf,off);
   }
   ByteArrayOutputStream baos=new ByteArrayOutputStream();
   byte[] tmp=new byte[8192];
   int r;
   while((r=in.read(tmp))>0)baos.write(tmp,0,r);
   return baos.toByteArray();
  }
 }

 static Map<String,String> locate(String apkPath,String[] sourceFiles){
  Map<String,String> out=new HashMap<>();
  if(apkPath==null||sourceFiles==null||sourceFiles.length==0)return out;
  int total=sourceFiles.length;
  byte[][] targetBytes=new byte[total][];
  for(int i=0;i<total;i++)targetBytes[i]=sourceFiles[i].getBytes(StandardCharsets.UTF_8);
  try(ZipFile z=new ZipFile(apkPath)){
   Enumeration<? extends ZipEntry> en=z.entries();
   while(en.hasMoreElements()&&out.size()<total){
    ZipEntry e=en.nextElement();
    String name=e.getName();
    if(!name.matches("classes[0-9]*\\.dex"))continue;
    try{
     byte[] d=readEntry(z,e);
     if(d==null||d.length<112)continue;
     if(d[0]!='d'||d[1]!='e'||d[2]!='x'||d[3]!='\n')continue;
     int strCnt=u32(d,56),strOff=u32(d,60);
     int typCnt=u32(d,64),typOff=u32(d,68);
     int clsCnt=u32(d,96),clsOff=u32(d,100);
     if(strCnt<=0||strOff<0||strOff+(long)strCnt*4L>d.length)continue;
     if(typCnt<=0||typOff<0||typOff+(long)typCnt*4L>d.length)continue;
     if(clsCnt<=0||clsOff<0||clsOff+(long)clsCnt*32L>d.length)continue;

     int minLen=Integer.MAX_VALUE,maxLen=0,need=0;
     boolean[] active=new boolean[total];
     for(int t=0;t<total;t++){
      if(!out.containsKey(sourceFiles[t])){
       active[t]=true;need++;
       int l=targetBytes[t].length;
       if(l<minLen)minLen=l;
       if(l>maxLen)maxLen=l;
      }
     }
     if(need==0)break;

     Map<Integer,String> sidxToSrc=new HashMap<>();
     for(int i=0;i<strCnt;i++){
      int off=u32(d,strOff+i*4);
      if(off<0||off>=d.length)continue;
      int p=skipUleb(d,off);
      int end=p;
      while(end<d.length&&d[end]!=0)end++;
      int len=end-p;
      if(len<minLen||len>maxLen)continue;
      for(int t=0;t<total;t++){
       if(!active[t])continue;
       byte[] tb=targetBytes[t];
       if(tb.length!=len)continue;
       boolean eq=true;
       for(int k=0;k<len;k++){
        if(d[p+k]!=tb[k]){eq=false;break;}
       }
       if(eq){
        sidxToSrc.put(i,sourceFiles[t]);
        break;
       }
      }
     }
     if(sidxToSrc.isEmpty())continue;

     for(int c=0;c<clsCnt;c++){
      int rec=clsOff+c*32;
      int srcIdx=u32(d,rec+16);
      String srcName=sidxToSrc.get(srcIdx);
      if(srcName==null||out.containsKey(srcName))continue;
      int clsIdx=u32(d,rec);
      if(clsIdx<0||clsIdx>=typCnt)continue;
      int descStrIdx=u32(d,typOff+clsIdx*4);
      if(descStrIdx<0||descStrIdx>=strCnt)continue;
      int soff=u32(d,strOff+descStrIdx*4);
      if(soff<0||soff>=d.length)continue;
      int p=skipUleb(d,soff);
      int end=p;
      while(end<d.length&&d[end]!=0)end++;
      int len=end-p;
      if(len<3||d[p]!='L'||d[end-1]!=';')continue;
      boolean inner=false;
      for(int k=p+1;k<end-1;k++){
       if(d[k]=='$'){inner=true;break;}
      }
      if(inner)continue;
      String cls=new String(d,p+1,len-2,StandardCharsets.UTF_8).replace('/','.');
      out.put(srcName,cls);
     }
    }catch(Throwable ignored){}
   }
  }catch(Throwable ignored){}
  return out;
 }
}
