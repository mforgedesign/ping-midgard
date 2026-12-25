package cine;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;

/** An isolated Chromium instance for the official IFrame player. Never uses the user's browser profile. */
final class Youtube implements AutoCloseable,WebSocket.Listener {
 static final String SCREEN_ROOT="https://example.invalid/screen/";
 static boolean accepts(String url){
  return url.matches(java.util.regex.Pattern.quote(ROOT)+"[A-Za-z0-9_-]{11}")||
         url.matches(java.util.regex.Pattern.quote(SCREEN_ROOT)+"[a-f0-9]{32}");
 }
 static final int W=1280,H=720;
 static final String ROOT="https://example.invalid/yt/";
 private final AtomicInteger serial=new AtomicInteger();
 private final AtomicReference<String> jpeg=new AtomicReference<>();
 private final AtomicReference<ByteBuffer> latest=new AtomicReference<>(),pool=new AtomicReference<>();
 private final StringBuilder fragments=new StringBuilder();
 private final String url;
 boolean live(){return url.startsWith(SCREEN_ROOT);}
 private volatile boolean closed;
 private volatile Process process;
 private volatile WebSocket ws;
 private volatile int syncId;
 private volatile long next;
 private volatile CompletableFuture<WebSocket> sending=CompletableFuture.completedFuture(null);
 private int prev=-9;
 private int ccOverride=-1;
 private boolean roomCC;
 String cycleCaptions(){
  ccOverride=ccOverride<0?(roomCC?0:1):ccOverride==1?0:-1;
  return "Legendas: "+(ccOverride<0?"seguir sala":ccOverride==1?"ligadas":"desligadas");
 }
 private volatile boolean started;
 volatile String error;
 boolean ready;
 Youtube(String url){
  if(!accepts(url))throw new IllegalArgumentException();
  this.url=url;
  Thread.ofPlatform().daemon().name("Cinema-YouTube").start(this::run);
 }
 private static Path browser()throws IOException{
  for(String relative:List.of("Google/Chrome/Application/chrome.exe","Microsoft/Edge/Application/msedge.exe"))
   for(String key:List.of("ProgramFiles","ProgramFiles(x86)","LOCALAPPDATA")){
    String folder=System.getenv(key);
    if(folder!=null&&Files.isRegularFile(Path.of(folder,relative)))return Path.of(folder,relative);
   }
  throw new IOException("Instale o Chrome ou o Edge.");
 }
 private void run(){
  Path dir=null;
  try{
   Path exe=browser();
   dir=Files.createTempDirectory("cinema-yt-");
   if(closed)return;
   process=new ProcessBuilder(exe.toString(),"--headless=new","--no-first-run","--no-default-browser-check",
    "--disable-quic","--disable-extensions","--disable-background-networking","--disable-sync","--disable-breakpad",
    "--autoplay-policy=no-user-gesture-required","--user-data-dir="+dir,"--window-size=1280,720",
    "--remote-debugging-address=127.0.0.1","--remote-debugging-port=0","about:blank")
    .redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
   Path portFile=dir.resolve("DevToolsActivePort");
   for(int i=0;!closed&&process.isAlive()&&!Files.exists(portFile)&&i<300;i++)Thread.sleep(50);
   if(closed)return;
   int port=Integer.parseInt(Files.readAllLines(portFile).getFirst());
   var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
   String endpoint="127.0.0.1:"+port;
   var targets=client.send(HttpRequest.newBuilder(URI.create("http://"+endpoint+"/json/list")).timeout(Duration.ofSeconds(5)).build(),HttpResponse.BodyHandlers.ofString()).body();
   String page=null;
   for(var target:JsonParser.parseString(targets).getAsJsonArray()){
    var o=target.getAsJsonObject();
    if("page".equals(o.get("type").getAsString())&&"about:blank".equals(o.get("url").getAsString()))page=o.get("id").getAsString();
   }
   if(page==null||!page.matches("[A-Za-z0-9-]+"))throw new IOException("Navegador indisponível");
   ws=client.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(6)).buildAsync(URI.create("ws://"+endpoint+"/devtools/page/"+page),this).join();
   send("Emulation.setDeviceMetricsOverride","{\"width\":1280,\"height\":720,\"mobile\":false,\"deviceScaleFactor\":1}");
   send("Page.navigate","{\"url\":\""+url+"\"}");
   send("Page.startScreencast","{\"format\":\"jpeg\",\"quality\":85,\"maxWidth\":1280,\"maxHeight\":720,\"everyNthFrame\":1}");
   long begin=System.nanoTime();
   while(!closed&&process.isAlive()&&!ws.isInputClosed()){
    String frame=jpeg.getAndSet(null);
    if(frame!=null)decode(frame);
    if(!started&&error==null&&System.nanoTime()-begin>30_000_000_000L)error=live()?"Aguardando sinal da transmissão.":"YouTube não iniciou. Confira o telão ou tente outro vídeo.";
    Thread.sleep(12);
   }
   if(!closed)throw new IOException("Navegador encerrado");
  }catch(Exception e){
   if(!closed){System.err.println("Cinema YouTube: "+e);error="Falha ao abrir o YouTube. Confira o Chrome ou Edge.";}
  }finally{
   closed=true;
   if(ws!=null)try{send("Browser.close","{}");}catch(Exception ignored){}
   if(process!=null)try{
    if(!process.waitFor(2,TimeUnit.SECONDS))process.destroy();
    process.waitFor(3,TimeUnit.SECONDS);
   }catch(Exception ignored){}
   if(dir!=null&&(process==null||!process.isAlive()))removeProfile(dir);
  }
 }
 private static void removeProfile(Path dir){
  try{
   if(!dir.getFileName().toString().startsWith("cinema-yt-")||Files.isSymbolicLink(dir))return;
   Files.walkFileTree(dir,new SimpleFileVisitor<Path>(){
    public FileVisitResult visitFile(Path f,BasicFileAttributes a)throws IOException{Files.delete(f);return FileVisitResult.CONTINUE;}
    public FileVisitResult postVisitDirectory(Path d,IOException e)throws IOException{if(e!=null)throw e;Files.delete(d);return FileVisitResult.CONTINUE;}
   });
  }catch(IOException ignored){}
 }
 private synchronized int send(String method,String params){
  int id=serial.incrementAndGet();
  String text="{\"id\":"+id+",\"method\":\""+method+"\",\"params\":"+params+"}";
  sending=sending.thenCompose(x->ws.sendText(text,true));
  return id;
 }
 public CompletionStage<?> onText(WebSocket socket,CharSequence data,boolean last){
  fragments.append(data);
  if(last){
   try{
    JsonObject msg=JsonParser.parseString(fragments.toString()).getAsJsonObject();
    if(msg.has("method")&&msg.get("method").getAsString().equals("Page.screencastFrame")){
     var p=msg.getAsJsonObject("params");
     send("Page.screencastFrameAck","{\"sessionId\":"+p.get("sessionId").getAsInt()+"}");
     jpeg.set(p.get("data").getAsString());
    }else if(msg.has("id")&&msg.get("id").getAsInt()==syncId&&msg.has("result")){
     var result=msg.getAsJsonObject("result").getAsJsonObject("result");
     if(result!=null&&result.has("value")&&result.get("value").isJsonObject()){
      var v=result.getAsJsonObject("value");
      if(v.has("ccRoom"))roomCC=v.get("ccRoom").getAsBoolean();
      int code=v.get("error").getAsInt(),state=v.get("state").getAsInt();
      if(code!=0&&prev!=code){error=code==5?"YouTube: falha de reprodução. Tente iniciar novamente.":"YouTube "+code+": vídeo indisponível ou incorporação bloqueada.";prev=code;}
      else if(code==0&&state!=prev){
       prev=state;
       System.out.println("Cinema web: estado="+state+" tempo="+v.get("position")+" duracao="+v.get("duration"));
      }
      started|=state==1||state==2;
     }
    }
   }catch(Exception ignored){}finally{fragments.setLength(0);}
  }
  socket.request(1);return null;
 }
 void sync(double t,boolean play,int volume){
  if(ws==null||closed||System.nanoTime()<next)return;
  next=System.nanoTime()+350_000_000L;
  String cc=ccOverride<0?"null":Boolean.toString(ccOverride==1);
  String expr="typeof cinema==='function' && cinema("+t+","+play+","+volume+","+cc+")";
  syncId=send("Runtime.evaluate","{\"returnByValue\":true,\"expression\":\""+expr+"\"}");
 }
 private void decode(String frame)throws IOException{
  var in=new MemoryCacheImageInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(frame)));
   BufferedImage img=ImageIO.read(in);
   if(img==null||img.getWidth()!=W||img.getHeight()!=H||img.getType()!=BufferedImage.TYPE_3BYTE_BGR)return;
   var buffer=pool.getAndSet(null);
   if(buffer==null)buffer=ByteBuffer.allocateDirect(W*H*3);
   buffer.clear().put(((DataBufferByte)img.getRaster().getDataBuffer()).getData()).flip();
   var old=latest.getAndSet(buffer);if(old!=null)pool.set(old);
 }
 void upload(DynamicTexture texture){
  var frame=latest.getAndSet(null);if(frame==null)return;
  int binding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),row=GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
  int x=GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS),y=GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
  try{
   GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,0);GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,0);GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,0);
   GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture.getId());
   GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,W,H,0x80E0,GL11.GL_UNSIGNED_BYTE,frame);
   if(!ready)System.out.println("Cinema web: primeiro quadro 1280x720");
   ready=true;
  }finally{
   GL11.glBindTexture(GL11.GL_TEXTURE_2D,binding);GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH,row);
   GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS,x);GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS,y);pool.set(frame);
  }
 }
 public void close(){closed=true;if(ws!=null)try{send("Browser.close","{}");}catch(Exception ignored){}}
}
