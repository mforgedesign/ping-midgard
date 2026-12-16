package cine;

import java.nio.file.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.commands.Commands;
import static com.mojang.brigadier.arguments.DoubleArgumentType.*;

public class Cinema implements ModInitializer {
 public record Hello(java.util.UUID nonce) implements CustomPacketPayload {
  static final Type<Hello> ID=new Type<>(ResourceLocation.fromNamespaceAndPath("cinema_acer","hello_v1"));
  static final StreamCodec<RegistryFriendlyByteBuf,Hello> CODEC=StreamCodec.of((b,p)->b.writeUUID(p.nonce),b->new Hello(b.readUUID()));
  public Type<Hello> type(){return ID;}
 }
 private final java.util.Map<Object,java.util.UUID> viewers=new java.util.IdentityHashMap<>();
 private java.security.PrivateKey key;
 public record Sync(String url,double seconds,boolean playing,long stamp,byte[] proof) implements CustomPacketPayload {
  static final Type<Sync> ID=new Type<>(ResourceLocation.fromNamespaceAndPath("cinema_acer","session_v1"));
  static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of((b,p)->{
   b.writeUtf(p.url); b.writeDouble(p.seconds); b.writeBoolean(p.playing); b.writeLong(p.stamp); b.writeByteArray(p.proof);
  },b->new Sync(b.readUtf(512),b.readDouble(),b.readBoolean(),b.readLong(),b.readByteArray(64)));
  public Type<Sync> type(){return ID;}
 }
 private String url="";
 private long anchor;
 private double pos;
 private boolean running;
 private double now(){return pos+(running?(System.nanoTime()-anchor)/1e9:0);}
 private void broadcast(MinecraftServer s){
  for(var p:s.getPlayerList().getPlayers()) if(ServerPlayNetworking.canSend(p,Sync.ID))
   send(p);
 }
 private void send(net.minecraft.server.level.ServerPlayer p){
  var nonce=viewers.get(p.connection);
  if(nonce==null||key==null)return;
  double position=now();long stamp=System.currentTimeMillis();
  try{
   var proof=Room.sign(key,nonce,url,position,running,stamp);
   ServerPlayNetworking.send(p,new Sync(url,position,running,stamp,proof));
  }catch(Exception e){throw new IllegalStateException(e);}
 }
 private int control(MinecraftServer s,String action,double target){
  if(action.equals("play")){
   try {url=Files.readString(Path.of("filme.url")).strip();}
   catch(Exception e){s.getPlayerList().broadcastSystemMessage(Component.literal("Envie o arquivo primeiro."),false);return 0;}
   target=0;
  }
  pos=target<0?Math.max(0,now()):target;
  anchor=System.nanoTime();
  if(action.equals("stop"))url="";
  if(!action.equals("seek"))running=!action.equals("pause")&&!url.isEmpty();
  if(action.equals("play"))anchor+=14_000_000_000L;
  broadcast(s);
  return 1;
 }
 private void command(MinecraftServer s,String line){
  s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(),line);
 }
 public void onInitialize(){
  PayloadTypeRegistry.playC2S().register(Hello.ID,Hello.CODEC);
  PayloadTypeRegistry.playS2C().register(Sync.ID,Sync.CODEC);
  if(net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType()!=net.fabricmc.api.EnvType.SERVER)return;
  if(!Files.exists(Path.of("sala.txt")))return;
  try{key=Room.key();}catch(Exception ex){throw new IllegalStateException("Cinema: chave da sala indisponível",ex);}
  Seats.register();
  ServerPlayNetworking.registerGlobalReceiver(Hello.ID,(msg,ctx)->{
   var p=ctx.player();
   if(viewers.putIfAbsent(p.connection,msg.nonce())==null)send(p);
  });
  ServerPlayConnectionEvents.DISCONNECT.register((h,s)->viewers.remove(h));
  ServerLifecycleEvents.SERVER_STARTED.register(s->{
   url="";running=false;pos=0;
   if(!Files.exists(Path.of("sala.txt")))return;
   // The room is built only once: after that, whatever players build or change stays in the world.
   // Delete sala-montada.txt to rebuild it from sala.txt (this wipes their changes inside the room).
   Path built=Path.of("sala-montada.txt");
   if(Files.exists(built))return;
   try {
    for(String line:Files.readAllLines(Path.of("sala.txt")))if(!line.isBlank())command(s,line);
    Files.writeString(built,"Sala montada a partir de sala.txt. Apague este arquivo para remontar (apaga as construcoes da sala).\n");
   }
   catch(Exception e){throw new RuntimeException(e);}
  });
  ServerPlayConnectionEvents.JOIN.register((h,sender,s)->{
   if(!Files.exists(Path.of("sala.txt")))return;
   h.teleport(1.8,69,21.5,175,-3);
   broadcast(s);
  });
  ServerTickEvents.END_SERVER_TICK.register(s->{
   if(s.getTickCount()%20!=0||!Files.exists(Path.of("sala.txt")))return;
   Path f=Path.of("controle.txt");
   if(Files.exists(f))try{
    String line=Files.readString(f).strip();Files.delete(f);
    if(line.equals("desligar"))s.halt(false);
    else if(line.matches("(play|pause|resume|stop|seek [0-9]+)"))command(s,"cinema "+line);
   }catch(Exception e){System.err.println("Controle indisponivel");}
   if(!url.isEmpty())broadcast(s);
  });
  CommandRegistrationCallback.EVENT.register((d,r,e)->{
   var root=Commands.literal("cinema").requires(src->src.getEntity()==null && src.hasPermission(4));
   for(String a:new String[]{"play","pause","resume","stop"})
    root.then(Commands.literal(a).executes(c->control(c.getSource().getServer(),a,-1)));
   d.register(root.then(Commands.literal("seek").then(Commands.argument("seconds",doubleArg(0))
    .executes(c->control(c.getSource().getServer(),"seek",getDouble(c,"seconds"))))));
  });
 }
}
