package com.beyondthecosmos.smoke;

import com.beyondthecosmos.space.*;
import com.beyondthecosmos.spacecraft.*;
import com.google.gson.GsonBuilder;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="beyondthecosmos",value=Dist.CLIENT)
public final class PathfinderAutoflightClient {
    private static int phase,ticks,bodyIndex,checks;
    private static long start=System.nanoTime();
    private static CompletableFuture<?> pending;
    private static Vec3 pad;
    private static boolean ascentShot,spaceShot,approachShot,descentShot;
    private static final List<String> shots=new ArrayList<>(),log=new ArrayList<>();
    private static CelestialBody body(){return CelestialBodies.ALL.get(bodyIndex);}
    private static void require(boolean ok,String text){if(!ok)throw new AssertionError(text);checks++;}
    private static void next(){phase++;ticks=0;System.out.println("AUTOFLIGHT_CLIENT phase "+phase+" / "+body().id());}
    private static void server(Consumer<ServerPlayer> action){var mc=Minecraft.getInstance();var id=mc.player.getUUID();pending=mc.getSingleplayerServer().submit(()->action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));}
    private static boolean done(){if(pending==null||!pending.isDone())return false;pending.join();pending=null;return true;}
    private static PathfinderEntity craft(){var p=Minecraft.getInstance().player;return p!=null&&p.getVehicle() instanceof PathfinderEntity c?c:null;}
    private static void press(){var c=craft();require(c!=null,"Client must be seated");PacketDistributor.sendToServer(new PathfinderFlightAction(c.getId(),c.epoch()));}
    private static void setup(ServerPlayer p){
        var old=p.getVehicle();p.stopRiding();if(old!=null){for(var rider:new ArrayList<>(old.getPassengers()))rider.discard();old.discard();}
        var level=p.server.getLevel(body().surfaceDimension());
        var at=new BlockPos(4200,160,-1300);level.getChunk(at);p.teleportTo(level,4200.5,162,-1300.5,Set.of(),0,15);
        for(int x=-7;x<=7;x++)for(int z=-7;z<=7;z++)for(int y=0;y<=15;y++)
            level.setBlock(at.offset(x,y,z),(y==0?Blocks.SMOOTH_STONE:Blocks.AIR).defaultBlockState(),3);
        level.setDayTime(6000);p.server.overworld().setDayTime(6000);level.setWeatherParameters(6000,0,false,false);
        pad=new Vec3(4200.5,161,-1299.5);
        var c=SpacecraftContent.PATHFINDER.get().create(level);c.moveTo(pad,0,0);level.addFreshEntity(c);
        require(p.startRiding(c,true),"Pilot must board");
        var crew=EntityType.ARMOR_STAND.create(level);crew.moveTo(pad);level.addFreshEntity(crew);require(crew.startRiding(c,true),"Second seat boards");
        p.setYRot(0);p.setXRot(15);
        ascentShot=spaceShot=approachShot=descentShot=false;
    }
    private static void shot(String name){var mc=Minecraft.getInstance();String label=body().id()+"-"+name;Screenshot.grab(mc.gameDirectory,label+".png",mc.getMainRenderTarget(),c->{});shots.add(label);}
    private static void finish(Throwable error){
        try{Files.writeString(Path.of(System.getProperty("beyondthecosmos.autoflightResult")),new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("status",error==null?"PASS":"FAIL","phase",phase,"body",body().id(),"checks",checks,"error",error==null?"":error.toString(),"shots",shots,"log",log)));}catch(Exception e){e.printStackTrace();}
        phase=99;Minecraft.getInstance().stop();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("beyondthecosmos.autoflightClient")||phase==99)return;var mc=Minecraft.getInstance();ticks++;
        try{
            if(System.nanoTime()-start>600_000_000_000L)throw new AssertionError("Client test timeout at "+phase+" "+body().id());
            if(mc.player!=null)mc.mouseHandler.releaseMouse();
            if(ticks%100==0&&craft()!=null)System.out.println("AUTOFLIGHT_CLIENT tick "+ticks+" phase "+phase+" dimension "+mc.level.dimension().location()+" mode "+craft().autopilot().plan().phase()+" pos "+craft().position()+" speed "+craft().getDeltaMovement());
            switch(phase){
                case 0->{if(mc.screen instanceof TitleScreen&&mc.getOverlay()==null){
                    GLFW.glfwHideWindow(mc.getWindow().getWindow());mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.options.fov().set(75);mc.options.renderDistance().set(5);mc.options.simulationDistance().set(5);mc.options.framerateLimit().set(45);mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    var rules=new GameRules();rules.getRule(GameRules.RULE_DAYLIGHT).set(false,null);rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false,null);rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0,null);
                    mc.createWorldOpenFlows().createFreshLevel("Autoflight-"+System.currentTimeMillis(),new LevelSettings("Automatic flight test",GameType.CREATIVE,false,Difficulty.PEACEFUL,false,rules,WorldDataConfiguration.DEFAULT),new WorldOptions(20261022L,false,false),WorldPresets::createNormalWorldDimensions,new TitleScreen());next();
                }}
                case 1->{if(mc.player!=null&&mc.screen==null&&mc.player.tickCount>35){server(PathfinderAutoflightClient::setup);next();}}
                case 2->{if(done())next();}
                case 3->{if(craft()!=null&&mc.screen==null&&ticks>45){shot("parked");press();next();}}
                case 4->{
                    var c=craft();
                    if(c!=null){
                        if(!ascentShot&&c.autopilot().plan().phase()==PathfinderAutopilot.Phase.LAUNCH&&c.getY()>pad.y+35){shot("automatic-takeoff");ascentShot=true;}
                        if(mc.level.dimension().equals(CelestialBodies.SPACE)){
                            if(!spaceShot&&ticks%10==0){shot("orbit");spaceShot=true;}
                            if(!c.autopilot().active()&&ticks>90){server(p->{var s=(PathfinderEntity)p.getVehicle();require(s!=null&&s.getPassengers().size()==2,"Both seats arrive in space");require(s.getControllingPassenger()==p,"Pilot restored in space");require(body().distanceToSurface(CosmosClientSmoke.truly(s.position(),p.level().getGameTime()),p.level().getGameTime())>body().launchClearance()+20,"Clearance after automatic takeoff");});next();}
                        }
                    }
                    if(ticks>1500)throw new AssertionError("Takeoff timed out: "+(c==null?"no craft":c.autopilot().plan()+" "+c.position()));
                }
                case 5->{if(done()&&craft()!=null){log.add(body().id()+" takeoff passed");press();next();}}
                case 6->{
                    var c=craft();
                    if(c!=null){
                        if(!approachShot&&c.autopilot().plan().phase()==PathfinderAutopilot.Phase.APPROACH&&ticks>15){shot("automatic-approach");approachShot=true;}
                        if(mc.level.dimension().equals(body().surfaceDimension())){
                            if(!descentShot&&c.autopilot().plan().phase()==PathfinderAutopilot.Phase.TOUCHDOWN){shot("final-descent");descentShot=true;}
                            if(!c.autopilot().active()&&ticks>80){server(p->{var s=(PathfinderEntity)p.getVehicle();require(s!=null&&s.getPassengers().size()==2,"Both seats remain after landing");require(s.getControllingPassenger()==p,"Pilot retained after landing");require(PathfinderLandingSite.nearGround(s),"Actual touchdown must be on solid ground "+s.position());require(s.up().y>.999,"Landed craft is level");require(s.getDeltaMovement().length()<.001,"Craft stopped after landing");log.add(body().id()+" touchdown at "+s.position());});next();}
                        }
                    }
                    if(ticks>1800)throw new AssertionError("Landing timed out: "+(c==null?"no craft":c.autopilot().plan()+" "+c.position()));
                }
                case 7->{if(done()){log.add(body().id()+" landing passed");shot("touchdown");next();}}
                case 8->{if(ticks>25){require(craft()!=null&&craft().getPassengers().size()==2,"Client must see both seats after landing");if(++bodyIndex>=CelestialBodies.ALL.size()){bodyIndex--;finish(null);}else{server(PathfinderAutoflightClient::setup);phase=2;ticks=0;}}}
            }
        }catch(Throwable e){e.printStackTrace();finish(e);}
    }
}
