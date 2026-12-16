package cine;

import java.nio.file.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import java.io.*;

final class Room {
 private static final String PUBLIC="MCowBQYDK2VwAyEAsrT8+QwoynOa6PkeUUoD4ZXqEaEqPTcjlQ3+Cf7IdnE=";
 static final long LIMIT=5_000_000_000L;
 static boolean allowed(String address){
  return address!=null&&address.trim().toLowerCase(Locale.ROOT).matches("(example[.]invalid(:25565|:50327)?|(localhost|127[.]0[.]0[.]1)(:25565)?)");
 }
 static PrivateKey key() throws Exception{
  var file=Path.of(System.getenv("LOCALAPPDATA"),"CinemaAcer","room.pk8");
  return KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(file)));
 }
 private static byte[] bytes(UUID nonce,String url,double seconds,boolean running,long stamp)throws IOException{
  var out=new ByteArrayOutputStream();
  var d=new DataOutputStream(out);
  d.writeUTF("cinema-acer-v1");d.writeLong(nonce.getMostSignificantBits());d.writeLong(nonce.getLeastSignificantBits());
  d.writeUTF(url);d.writeDouble(seconds);d.writeBoolean(running);d.writeLong(stamp);
  return out.toByteArray();
 }
 static byte[] sign(PrivateKey key,UUID nonce,String url,double seconds,boolean running,long stamp)throws Exception{
  var s=Signature.getInstance("Ed25519");s.initSign(key);
  s.update(bytes(nonce,url,seconds,running,stamp));return s.sign();
 }
 static boolean valid(UUID nonce,String url,double seconds,boolean running,long stamp,byte[] proof){
  if(nonce==null||!Double.isFinite(seconds)||proof.length!=64)return false;
  try{
   var k=KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC)));
   var s=Signature.getInstance("Ed25519");s.initVerify(k);
   s.update(bytes(nonce,url,seconds,running,stamp));return s.verify(proof);
  }catch(Exception ex){return false;}
 }
}
