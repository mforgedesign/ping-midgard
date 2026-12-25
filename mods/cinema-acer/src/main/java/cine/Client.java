package cine;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.vertex.VertexConsumer;

public class Client implements ClientModInitializer {
 private static final ResourceLocation SCREEN=ResourceLocation.fromNamespaceAndPath("cinema_acer","screen");
 private Player player;
 private Youtube youtube;
 private int ytVolume=75;
 private boolean ccDown;
 private boolean hasPlayer(){return player!=null||youtube!=null;}
 private boolean imageReady(){return youtube!=null?youtube.ready:player!=null&&player.ready;}
 private DynamicTexture tex;
 private Cinema.Sync state;
 private long base,opened;
 private boolean warned;
 private boolean full,asked;
 private Cinema.Sync pending;
 private static final java.util.function.Supplier<java.nio.file.Path> DLL=()->FabricLoader.getInstance().getGameDir().resolve("cinema/libmpv-2.dll");
 private net.minecraft.client.KeyMapping toggle,volumeKey;
 private int filmVolume=150;
 private net.minecraft.client.multiplayer.ClientPacketListener owner;
 private java.util.UUID nonce;
 private long lastPacket,lastStamp;
 private boolean here(Minecraft c){
  var server=c.getCurrentServer();
  return owner!=null&&owner==c.getConnection()&&owner.getConnection().isConnected()
    &&c.level!=null&&c.player!=null&&server!=null&&Room.allowed(server.ip);
 }
 private boolean active(Minecraft c){
  return here(c)&&lastPacket!=0&&System.nanoTime()-lastPacket<Room.LIMIT;
 }
 private void leave(){
  owner=null;nonce=null;lastStamp=lastPacket=0;asked=false;clear();
 }
 private void receive(Cinema.Sync msg){
  if(!here(Minecraft.getInstance())||msg.stamp()<=lastStamp||
    !Room.valid(nonce,msg.url(),msg.seconds(),msg.playing(),msg.stamp(),msg.proof()))return;
  lastStamp=msg.stamp();lastPacket=System.nanoTime();
  accept(msg);
 }
 private void clear(){
  state=null;full=false;pending=null;
  if(youtube!=null){youtube.close();youtube=null;}
  if(player!=null){player.close();player=null;}
  if(tex!=null){Minecraft.getInstance().getTextureManager().release(SCREEN);tex=null;}
 }
 private void accept(Cinema.Sync msg){
  if(!active(Minecraft.getInstance()))return;
  if(msg.url().isEmpty()){clear();return;}
  if(Youtube.accepts(msg.url())){
   if(youtube==null||state==null||!state.url().equals(msg.url())){
    clear();
    tex=new DynamicTexture(Youtube.W,Youtube.H,true);
    Minecraft.getInstance().getTextureManager().register(SCREEN,tex);
    warned=false;youtube=new Youtube(msg.url());
   }
   state=msg;base=System.nanoTime();return;
  }
  if(!msg.url().matches("https://example[.]invalid/video[?]k=media-[0-9a-f-]+&t=[0-9]+&s=[0-9a-f]{64}"))return;
  if(!Lib.ready){
   Lib.ensure(DLL.get());
   if(!asked&&!Lib.failed){asked=true;notifyUser("Cinema: baixando o player de vídeo...");}
   pending=msg;return;
  }
  if(state==null||!state.url().equals(msg.url())){
   clear();state=msg;
   try{
    player=new Player(msg.url(),Lib.selected(DLL.get()));
    player.volume(filmVolume);
    tex=new DynamicTexture(Player.W,Player.H,true);
    Minecraft.getInstance().getTextureManager().register(SCREEN,tex);
    opened=System.nanoTime();warned=false;
   }catch(Throwable ex){
    ex.printStackTrace();
    if(ex instanceof UnsatisfiedLinkError&&!Lib.compatibility){
     clear();pending=msg;asked=true;
     notifyUser("Cinema: ativando player de compatibilidade (82 MB). Aguarde na sala.");
     Lib.fallback(DLL.get());
     return;
    }
    notifyUser("Cinema: confira cinema/libmpv-2.dll e a instalação do mod.");
    return;
   }
  }
  state=msg;base=System.nanoTime();
 }
 private void notifyUser(String msg){
  var p=Minecraft.getInstance().player;if(p!=null)p.displayClientMessage(Component.literal(msg),false);
 }
 private void vertex(VertexConsumer v,org.joml.Matrix4f matrix,float x,float y,float u,float t){
  v.addVertex(matrix,x,y,1.02f).setColor(255,255,255,255).setUv(u,t).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(0,0,1);
 }
 /** Adds "Cinema Acer" to the server list once; never re-adds it if the player deletes it, never touches other entries. */
 private static void addServer(Minecraft mc){
  try{
   var mark=FabricLoader.getInstance().getGameDir().resolve("cinema/servidor-adicionado");
   if(java.nio.file.Files.exists(mark))return;
   String host="example.invalid";
   var list=new net.minecraft.client.multiplayer.ServerList(mc);
   list.load();
   boolean has=false;
   for(int i=0;i<list.size();i++)if(list.get(i).ip.trim().toLowerCase().startsWith(host))has=true;
   if(!has){
    list.add(new net.minecraft.client.multiplayer.ServerData("Cinema Acer",host,net.minecraft.client.multiplayer.ServerData.Type.OTHER),false);
    list.save();
   }
   java.nio.file.Files.createDirectories(mark.getParent());
   java.nio.file.Files.writeString(mark,"ok");
  }catch(Exception e){System.err.println("[cinema_acer] could not add server: "+e);}
 }
 public void onInitializeClient(){
  volumeKey=net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
   new net.minecraft.client.KeyMapping("key.cinema_acer.volume",org.lwjgl.glfw.GLFW.GLFW_KEY_F12,"key.categories.cinema_acer"));
  toggle=net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
   new net.minecraft.client.KeyMapping("key.cinema_acer.fullscreen",org.lwjgl.glfw.GLFW.GLFW_KEY_F10,"key.categories.cinema_acer"));
  net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(Client::addServer);
  net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(c->leave());
  ClientPlayConnectionEvents.JOIN.register((h,sender,c)->{leave();owner=h;});
  ClientPlayNetworking.registerGlobalReceiver(Cinema.Sync.ID,(msg,ctx)->{
   if(ctx.player()==ctx.client().player&&ctx.player().connection==owner)receive(msg);
  });
  ClientPlayConnectionEvents.DISCONNECT.register((h,c)->{if(owner==h)leave();});
  ClientTickEvents.END_CLIENT_TICK.register(c->{
   if(!here(c)){
    if(state!=null||pending!=null||player!=null)clear();
    while(toggle.consumeClick()){} while(volumeKey.consumeClick()){}
    return;
   }
   if(nonce==null&&ClientPlayNetworking.canSend(Cinema.Hello.ID)){
    nonce=java.util.UUID.randomUUID();ClientPlayNetworking.send(new Cinema.Hello(nonce));
   }
   if(!active(c)&&(state!=null||pending!=null||player!=null))clear();
   if(pending!=null&&Lib.failed){if(asked){notifyUser("Cinema: falha no download. Nova tentativa em um minuto.");asked=false;} Lib.ensure(DLL.get());}
   if(pending!=null&&Lib.ready){var m=pending;pending=null;accept(m);}
   while(volumeKey.consumeClick())if(c.screen==null&&hasPlayer()&&state!=null&&here(c)){
    if(youtube!=null){ytVolume=ytVolume==0?100:ytVolume-25;notifyUser((youtube.live()?"Tela: ":"YouTube: ")+ytVolume+"%");continue;}
    int next=filmVolume<=50?150:filmVolume-25;
    if(player.volume(next)){filmVolume=next;notifyUser("Cinema: "+next+"%");}
   }
   while(toggle.consumeClick())if(c.screen==null&&hasPlayer()&&state!=null&&here(c))full=!full;
   if(youtube!=null&&state!=null){
    if(youtube.error!=null&&!warned){notifyUser(youtube.error);warned=true;}
    boolean pressed=c.screen==null&&!youtube.live()&&net.minecraft.client.gui.screens.Screen.hasControlDown()&&net.minecraft.client.gui.screens.Screen.hasShiftDown()&&com.mojang.blaze3d.platform.InputConstants.isKeyDown(c.getWindow().getWindow(),org.lwjgl.glfw.GLFW.GLFW_KEY_L);
    if(pressed&&!ccDown)notifyUser(youtube.cycleCaptions());
    ccDown=pressed;
    youtube.sync(state.seconds()+(state.playing()?(System.nanoTime()-base)/1e9:0),state.playing(),ytVolume);
    return;
   }
   if(player==null||state==null)return;
   long n=System.nanoTime();
   if(!warned&&!player.ready&&n-opened>15_000_000_000L){notifyUser("Cinema: vídeo ainda sem imagem. Confira a conexão ou reinicie a sessão.");warned=true;}
   player.sync(state.seconds()+(state.playing()?(n-base)/1e9:0),state.playing());
  });
  net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g,t)->{
   if(!full||!active(Minecraft.getInstance())||!imageReady())return;
   int w=g.guiWidth(),h=g.guiHeight(),dw=Math.min(w,h*16/9),dh=dw*9/16;
   g.fill(0,0,w,h,0xff000000);
   g.blit(RenderType::guiTextured,SCREEN,(w-dw)/2,(h-dh)/2,0f,0f,dw,dh,dw,dh);
  });
  WorldRenderEvents.AFTER_ENTITIES.register(ctx->{
   if(!active(Minecraft.getInstance())||!hasPlayer()||tex==null||ctx.consumers()==null||ctx.matrixStack()==null)return;
   if(youtube!=null)youtube.upload(tex);else player.upload(tex);if(!imageReady())return;
   var stack=ctx.matrixStack();var eye=ctx.camera().getPosition();
   stack.pushPose();stack.translate(-eye.x,-eye.y,-eye.z);
   var mat=stack.last().pose();
   var v=ctx.consumers().getBuffer(RenderType.entityCutoutNoCull(SCREEN));
   vertex(v,mat,-11.5f,65.4f,0,1);vertex(v,mat,12.5f,65.4f,1,1);vertex(v,mat,12.5f,78.9f,1,0);vertex(v,mat,-11.5f,78.9f,0,0);
   stack.popPose();
  });
 }
}
