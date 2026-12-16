package cine;

import com.sun.jna.*;
import com.sun.jna.ptr.PointerByReference;
import java.nio.file.Path;
import java.util.*;
import org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.texture.DynamicTexture;

final class Player implements AutoCloseable {
 interface Mpv extends Library {
  Pointer mpv_create();
  int mpv_set_option_string(Pointer h,String k,String v);
  int mpv_initialize(Pointer h);
  int mpv_command(Pointer h,String[] args);
  int mpv_set_property_string(Pointer h,String key,String val);
  int mpv_get_property(Pointer h,String key,int format,Pointer out);
  int mpv_render_context_create(PointerByReference ctx,Pointer h,Pointer args);
  long mpv_render_context_update(Pointer ctx);
  int mpv_render_context_render(Pointer ctx,Pointer args);
  void mpv_render_context_free(Pointer ctx);
  void mpv_terminate_destroy(Pointer h);
 }
 static final int W=1920,H=1080;
 final Mpv api;
 final Pointer handle,ctx;
 final Memory raw=new Memory(W*H*4L+64),frame=raw.align(64),args=new Memory(80),size=new Memory(8),stride=new Memory(8),fmt=new Memory(8),out=new Memory(8);
 final String url;
 final Adaptive adaptive;
 boolean loaded;
 double speed=1;
 boolean paused=true,ready=false;
 long lastSeek;
 static void check(int n){if(n<0)throw new IllegalStateException("mpv "+n);}
 void param(int i,int k,Pointer v){args.setInt(i*16,k);args.setPointer(i*16+8,v);}
 Player(String source,Path dll){
  url=source;
  api=Native.load(dll.toAbsolutePath().toString(),Mpv.class);
  handle=api.mpv_create();
  if(handle==null)throw new IllegalStateException("mpv_create");
  try{
   for(String pair:new String[]{"vo=libmpv","config=no","load-scripts=no","ytdl=no","pause=yes","keep-open=yes","terminal=no","audio-pitch-correction=yes","volume-max=150","volume=150","cache=yes","demuxer-max-bytes=96MiB","network-timeout=15","tls-verify=yes","sub-auto=no","audio-file-auto=no","access-references=no"}){
    String[] p=pair.split("=");check(api.mpv_set_option_string(handle,p[0],p[1]));
   }
   check(api.mpv_initialize(handle));
   args.clear();fmt.setString(0,"sw");param(0,1,fmt);
   var ref=new PointerByReference();
   check(api.mpv_render_context_create(ref,handle,args));ctx=ref.getValue();
   args.clear();size.setInt(0,W);size.setInt(4,H);stride.setLong(0,W*4);fmt.setString(0,"rgb0");
   param(0,17,size);param(1,18,fmt);param(2,19,stride);param(3,20,frame);
   adaptive=new Adaptive(source);
  }catch(Throwable e){api.mpv_terminate_destroy(handle);throw e;}
 }
 boolean volume(int value){return api.mpv_set_property_string(handle,"volume",Integer.toString(value))>=0;}
 double position(){return api.mpv_get_property(handle,"time-pos",5,out)<0?-1:out.getDouble(0);}
 void sync(double target,boolean run){
  if(!loaded){
   if(!adaptive.location.isDone())return;
   String location=adaptive.location.join();
   if(!location.equals(url)){
    api.mpv_set_property_string(handle,"options/access-references","yes");
    api.mpv_set_property_string(handle,"options/demuxer-readahead-secs","12");
    api.mpv_set_property_string(handle,"options/cache-secs","12");
   }
   loaded=true;
   check(api.mpv_command(handle,new String[]{"loadfile",location,"replace",null}));
  }
  double t=position();if(t<0)return;
  if(api.mpv_get_property(handle,"duration",5,out)>=0&&out.getDouble(0)>0&&target>=out.getDouble(0)){
   target=Math.max(0,out.getDouble(0)-0.05);
   run=false;
  }
  boolean wait=!run||target<0;
  if(wait!=paused){api.mpv_set_property_string(handle,"pause",wait?"yes":"no");paused=wait;}
  double drift=Math.max(0,target)-t;
  double next=1;
  if(Math.abs(drift)>(wait?.25:1.35)){
   if(System.nanoTime()-lastSeek>2_000_000_000L){
    lastSeek=System.nanoTime();
    api.mpv_command(handle,new String[]{"seek",Double.toString(Math.max(0,target)),"absolute+exact",null});
   }
  }else if(!wait&&Math.abs(drift)>.24)next+=Math.copySign(Math.abs(drift)>.75?.03:.01,drift);
  if(next!=speed){speed=next;api.mpv_set_property_string(handle,"speed",Double.toString(next));}
 }
 boolean render(){
  if((api.mpv_render_context_update(ctx)&1)==0)return false;
  check(api.mpv_render_context_render(ctx,args));return true;
 }
 void upload(DynamicTexture texture){
  if(!render())return;
  int old=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
  int row=GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH),skip=GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS),x=GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
  GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,0);
  GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,0);
  GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,0);
  GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture.getId());
  if(!ready)GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,GL11.GL_RGB8,W,H,0,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,frame.getByteBuffer(0,W*H*4L));
  else GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,W,H,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,frame.getByteBuffer(0,W*H*4L));
  GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,row);
  GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,skip);
  GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,x);
  GL11.glBindTexture(GL11.GL_TEXTURE_2D,old);
  if(Boolean.getBoolean("cinema.qa")&&!ready){
   System.out.println("Cinema unpack "+row+" "+skip+" "+x);
   try{java.nio.file.Files.write(Path.of("frame.rgb0"),frame.getByteArray(0,W*H*4));}catch(Exception ignored){}
  }
  if(!ready)System.out.println("Cinema Acer: primeiro quadro 1920x1080");
  ready=true;
 }
 public void close(){adaptive.close();api.mpv_render_context_free(ctx);api.mpv_terminate_destroy(handle);raw.close();}
}
