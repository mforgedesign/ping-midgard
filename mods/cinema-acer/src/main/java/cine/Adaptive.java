package cine;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

final class Adaptive implements AutoCloseable {
 record Track(int height,int kbps,double[][] segments){}
 private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
 private final String source;
 private final String path="/"+UUID.randomUUID()+"/";
 private HttpServer server;
 private Track[] tracks;
 private int level=0;
 private final Map<Integer,byte[]> recent=new LinkedHashMap<>(8,.75f,true){
  protected boolean removeEldestEntry(Map.Entry<Integer,byte[]> e){return size()>5;}
 };
 private double estimate;
 private volatile boolean closed;
 private final ExecutorService executor=Executors.newVirtualThreadPerTaskExecutor();
 final CompletableFuture<String> location;
 Adaptive(String url){
  source=url;
  location=CompletableFuture.supplyAsync(()->{
   try{
    var request=HttpRequest.newBuilder(URI.create(source+"&q=index")).timeout(Duration.ofSeconds(6)).build();
    var res=HTTP.send(request,HttpResponse.BodyHandlers.ofString());
    if(res.statusCode()!=200)return source;
    tracks=new Gson().fromJson(res.body(),Track[].class);
    if(tracks.length==0||tracks[0].segments.length==0)return source;
    return start();
   }catch(Exception e){return source;}
  },executor);
 }
 private synchronized String start()throws IOException{
  if(closed)return source;
  server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext(path,this::handle);
  server.setExecutor(executor);
  server.start();
  return "http://127.0.0.1:"+server.getAddress().getPort()+path+"film.m3u8";
 }
 private String playlist(){
  StringBuilder list=new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-PLAYLIST-TYPE:VOD\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:0\n");
  int i=0;
  for(double[] s:tracks[0].segments)list.append("#EXTINF:").append(s[0]).append(",\n").append(i++).append(".ts\n");
  return list.append("#EXT-X-ENDLIST\n").toString();
 }
 private void handle(HttpExchange ex)throws IOException{
  try(ex){
   String name=ex.getRequestURI().getPath().substring(path.length());
   byte[] bytes;
   if(name.equals("film.m3u8")){
    bytes=playlist().getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type","application/vnd.apple.mpegurl");
   }else if(name.matches("[0-9]{1,7}[.]ts")){
    int i=Integer.parseInt(name.substring(0,name.length()-3));
    if(i>=tracks[0].segments.length){ex.sendResponseHeaders(404,-1);return;}
    try{bytes=segment(i);}catch(Exception e){ex.sendResponseHeaders(503,-1);return;}
    ex.getResponseHeaders().set("Content-Type","video/mp2t");
   }else{ex.sendResponseHeaders(404,-1);return;}
   ex.getResponseHeaders().set("Cache-Control","no-store");
   ex.sendResponseHeaders(200,bytes.length);
   ex.getResponseBody().write(bytes);
  }
 }
 private synchronized byte[] segment(int i)throws Exception{
  if(recent.containsKey(i))return recent.get(i);
  for(int attempt=0;attempt<2;attempt++){
   if(closed)throw new IOException();
   Track track=tracks[level];
   double[] part=track.segments[i];
   long size=(long)part[1],offset=(long)part[2];
   long begin=System.nanoTime();
   try{
    var request=HttpRequest.newBuilder(URI.create(source+"&q="+track.height))
     .header("Range","bytes="+offset+"-"+(offset+size-1))
     .timeout(Duration.ofSeconds(level>0?4:16)).build();
    var res=HTTP.send(request,HttpResponse.BodyHandlers.ofByteArray());
    if(res.statusCode()!=206||res.body().length!=size)throw new IOException();
    int cap=Integer.getInteger("cinema.qaKbps",0);
    if(cap>0)Thread.sleep(Math.max(0,size*8/cap-(System.nanoTime()-begin)/1000000));
    double seconds=(System.nanoTime()-begin)/1e9;
    double sample=size*.008/seconds;
    estimate=estimate==0||sample<estimate?sample:estimate*.45+sample*.55;
    int target=0;
    for(int j=1;j<tracks.length;j++){
     Track candidate=tracks[j];
     double[] next=candidate.segments[Math.min(i+1,candidate.segments.length-1)];
     double needed=Math.max(candidate.kbps,next[1]*.008/Math.max(.5,next[0]));
     if(needed<estimate*(j>level?.70:.86))target=j;
    }
    if(seconds>part[0]*.95)target=0;
    if(i==0||target!=level||Boolean.getBoolean("cinema.qa"))
     System.out.printf(Locale.ROOT,"Cinema ABR segment=%d %dp %.0f kbps next=%dp%n",i,track.height,sample,tracks[target].height);
    level=Math.min(level+1,target);
    recent.put(i,res.body());
    return res.body();
   }catch(IOException e){level=0;estimate=0;if(attempt!=0)throw e;}
  }
  throw new IOException();
 }
 public void close(){
  closed=true;
  executor.shutdownNow();
  synchronized(this){if(server!=null)server.stop(0);}
 }
}
