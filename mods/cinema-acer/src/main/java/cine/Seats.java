package cine;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import java.util.*;

final class Seats {
 private static final Map<Vec3,ArmorStand> seats=new HashMap<>();
 private static final Map<ArmorStand,ServerPlayer> heads=new HashMap<>();
 private static final String CHAIR="cine_chair";
 private static InteractionResult sit(ServerPlayer p,Vec3 point,float yaw){
  if(p.isPassenger()||p.isSpectator()||seats.containsKey(point))return InteractionResult.FAIL;
  var level=p.serverLevel();
  ArmorStand stool=new ArmorStand(level,point.x,point.y,point.z);
  var nbt=new net.minecraft.nbt.CompoundTag();
  stool.saveWithoutId(nbt);
  for(String k:List.of("Invisible","Marker","NoGravity","Invulnerable","Silent"))nbt.putBoolean(k,true);
  stool.load(nbt);
  stool.addTag("cine_mount");
  stool.setYRot(yaw);
  if(!level.addFreshEntity(stool))return InteractionResult.FAIL;
  p.connection.teleport(point.x,point.y,point.z,yaw,-8);
  if(!p.startRiding(stool,true)){stool.discard();return InteractionResult.FAIL;}
  seats.put(point,stool);
  return InteractionResult.SUCCESS;
 }
 static void register(){
  UseBlockCallback.EVENT.register((player,level,hand,hit)->{
   if(!(player instanceof ServerPlayer p)||p.isShiftKeyDown())return InteractionResult.PASS;
   var pos=hit.getBlockPos();
   var state=level.getBlockState(pos);
   if(!(state.getBlock() instanceof StairBlock)||state.getValue(StairBlock.HALF)!=Half.BOTTOM)return InteractionResult.PASS;
   if(!level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty())return InteractionResult.FAIL;
   var dir=state.getValue(StairBlock.FACING).getOpposite();
   return sit(p,Vec3.atBottomCenterOf(pos).add(dir.getStepX()*.19,.51,dir.getStepZ()*.19),dir.toYRot());
  });
  UseEntityCallback.EVENT.register((player,level,hand,entity,hit)->{
   if(!(player instanceof ServerPlayer p)||p.isSpectator()||p.isShiftKeyDown())return InteractionResult.PASS;
   if(entity instanceof Interaction&&entity.getTags().contains(CHAIR))
    return sit(p,entity.position().add(0,.61,-.16),180);
   if(entity instanceof ServerPlayer other&&p!=other){
    if(other.isSpectator()||p.isPassenger()||heads.containsValue(other)||heads.containsValue(p)||heads.containsKey(other.getVehicle()))return InteractionResult.FAIL;
    Vec3 point=other.position().add(0,other.getBbHeight(),0);
    var result=sit(p,point,other.getYRot());
    if(result==InteractionResult.SUCCESS)heads.put(seats.get(point),other);
    return result;
   }
   return InteractionResult.PASS;
  });
  AttackEntityCallback.EVENT.register((p,l,h,e,hit)->e.getTags().contains(CHAIR)?InteractionResult.FAIL:InteractionResult.PASS);
  ServerTickEvents.END_SERVER_TICK.register(server->{
   seats.values().removeIf(stool->{
    ServerPlayer owner=heads.get(stool);
    if(!stool.isRemoved()&&stool.getFirstPassenger() instanceof ServerPlayer rider){
     if(!rider.getLastClientInput().shift()&&(owner==null||(owner.isAlive()&&!owner.isRemoved()&&owner.level()==rider.level()&&!owner.isSpectator()))){
      if(owner!=null)stool.setPos(owner.position().add(0,owner.getBbHeight(),0));
      return false;
     }
     rider.stopRiding();
    }
    var packet=new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(stool);
    for(var observer:server.getPlayerList().getPlayers())observer.connection.send(packet);
    heads.remove(stool);
    stool.discard();return true;
   });
  });
 }
}
