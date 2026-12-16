package cine;

import java.io.InputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Baixa o libmpv-2.dll do R2 do cinema quando falta ou está diferente. */
final class Lib {
 static final String URL="https://example.invalid/lib/libmpv-2.dll";
 static final String SHA="0cdea144d82472c0fa7b74e6184d30cbea123d2bcad9f4f8dec9bded4fccb62a";
 static final String COMPAT_URL="https://api.nuget.org/v3-flatcontainer/endpne.libmpv.windows/0.41.0/endpne.libmpv.windows.0.41.0.nupkg";
 static final String COMPAT_SHA="38acd030006062830d792a958c5f2adc293fa965996797980ec73d9610c309f4";
 static volatile boolean ready, failed, compatibility;
 static Path selected(Path normal){return compatibility?normal.resolveSibling("libmpv-compat-041.dll"):normal;}
 static synchronized void fallback(Path normal){
  worker=null;compatibility=true;ready=false;lastFail=0;
  ensure(normal);
 }
 private static volatile long lastFail;
 private static Thread worker;

 static synchronized void ensure(Path normal){
  if(ready||(worker!=null&&worker.isAlive())||System.currentTimeMillis()-lastFail<60000)return;
  boolean alt=compatibility;
  Path dll=selected(normal);
  String expected=alt?COMPAT_SHA:SHA;
  failed=false;
  worker=new Thread(()->{
   try{
    if(Files.exists(dll)&&sha(dll).equals(expected)){ready=true;return;}
    Files.createDirectories(dll.getParent());
    Path tmp=dll.resolveSibling(dll.getFileName()+".baixando");
    var http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(20)).build();
    if(alt){
     var req=HttpRequest.newBuilder(URI.create(COMPAT_URL)).timeout(java.time.Duration.ofMinutes(6)).build();
     Path zip=Files.createTempFile(dll.getParent(),"mpv-", ".nupkg");
     try{
      var response=http.send(req,HttpResponse.BodyHandlers.ofFile(zip));
      if(response.statusCode()!=200)throw new IOException("NuGet HTTP "+response.statusCode());
      try(var archive=new java.util.zip.ZipFile(zip.toFile())){
       var entry=archive.getEntry("build/x64/libmpv-2.dll");
       if(entry==null||entry.getSize()!=117052928L)throw new IOException("Invalid player package");
       try(var stream=archive.getInputStream(entry)){Files.copy(stream,tmp,StandardCopyOption.REPLACE_EXISTING);}
      }
     }finally{Files.deleteIfExists(zip);}
    }else{
    var r=http.send(HttpRequest.newBuilder(URI.create(URL)).GET().build(),HttpResponse.BodyHandlers.ofFile(tmp));
    if(r.statusCode()!=200)throw new IllegalStateException("HTTP "+r.statusCode());
    }
    if(!sha(tmp).equals(expected)){Files.deleteIfExists(tmp);throw new IllegalStateException("SHA diferente");}
    try{Files.move(tmp,dll,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
    catch(AtomicMoveNotSupportedException e){Files.move(tmp,dll,StandardCopyOption.REPLACE_EXISTING);}
    ready=true;
   }catch(Throwable t){failed=true;lastFail=System.currentTimeMillis();System.err.println("[cinema_acer] libmpv: "+t);}
  },"cinema-acer-libmpv");
  worker.setDaemon(true);worker.start();
 }

 private static String sha(Path p)throws Exception{
  var md=MessageDigest.getInstance("SHA-256");
  try(InputStream in=Files.newInputStream(p)){byte[] b=new byte[1<<16];int n;while((n=in.read(b))>0)md.update(b,0,n);}
  return HexFormat.of().formatHex(md.digest());
 }
}
