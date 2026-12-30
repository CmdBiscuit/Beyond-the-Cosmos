package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.spacecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;

@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PathfinderAutoflightTests {
    private static BlockPos pad(GameTestHelper h) {
        var center=h.absolutePos(new BlockPos(6,125,6));
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)for(int y=0;y<35;y++)
            h.getLevel().setBlock(center.offset(x,y,z),(y==0?Blocks.SMOOTH_STONE:Blocks.AIR).defaultBlockState(),3);
        return center.above();
    }
    @GameTest(template="empty")
    public static void autopilot_rejects_unsafe_landing_surfaces(GameTestHelper h) {
        var p=pad(h);var level=h.getLevel();
        h.assertTrue(PathfinderLandingSite.probe(level,null,p.getX(),p.getZ())!=null,"Clear patch must be safe");
        for(var bad:new Block[]{Blocks.WATER,Blocks.LAVA,Blocks.OAK_LEAVES,Blocks.MAGMA_BLOCK,Blocks.POWDER_SNOW}) {
            level.setBlock(p.below(),bad.defaultBlockState(),3);
            h.assertTrue(PathfinderLandingSite.probe(level,null,p.getX(),p.getZ())==null,"Reject "+bad);
            level.setBlock(p.below(),Blocks.SMOOTH_STONE.defaultBlockState(),3);
        }
        level.setBlock(p.offset(1,1,0),Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(PathfinderLandingSite.probe(level,null,p.getX(),p.getZ())==null,"Reject occupied hull space");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=1600)
    public static void autopilot_lands_levels_and_keeps_both_seats(GameTestHelper h) {
        var p=pad(h);var level=h.getLevel();var chunk=new ChunkPos(p);
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)level.getChunk(chunk.x+x,chunk.z+z);
        long begun=level.getGameTime();long[] started={0};var flown=new PathfinderEntity[1];var pilots=new Player[1];
        h.startSequence().thenWaitUntil(()->h.assertTrue(level.isPositionEntityTicking(p),"The pad's chunk must tick")).thenExecute(()->{
            started[0]=level.getGameTime();
            var craft=flown[0]=SpacecraftContent.PATHFINDER.get().create(level);
            craft.moveTo(Vec3.atBottomCenterOf(p).add(0,24,0),35,0);level.addFreshEntity(craft);
            craft.setAttitude(PathfinderEntity.level(35).rotateZ(.3));
            var pilot=pilots[0]=h.makeMockPlayer(GameType.CREATIVE);var passenger=h.makeMockPlayer(GameType.CREATIVE);
            pilot.startRiding(craft,true);passenger.startRiding(craft,true);
            h.assertTrue(craft.autopilot().toggle(pilot),"Pilot can request landing");
        }).thenWaitUntil(()->{
            var craft=flown[0];
            h.assertTrue(!craft.autopilot().active(),"Automatic landing must finish (ticks flown "+craft.tickCount+", "+craft.autopilot().plan().phase()
                +", at "+craft.position().subtract(Vec3.atBottomCenterOf(p))+" from the pad, up "+craft.up().y+", chunk ticking "+level.isPositionEntityTicking(craft.blockPosition())+")");
        }).thenExecute(()->{
            var craft=flown[0];long took=level.getGameTime()-started[0];
            System.out.println("COSMOS_TEST: autopilot: down "+took+" ticks after it was asked; the pad's chunk ticked "+(started[0]-begun)+" ticks into the test");
            h.assertTrue(took<=400,"Automatic landing must finish within 400 ticks: "+took);
            h.assertTrue(Math.abs(craft.getY()-p.getY())<.05,"Feet must touch the pad: "+craft.getY()+" / "+p.getY());
            h.assertTrue(craft.up().y>.9999,"Ship must be upright at touchdown");
            h.assertTrue(craft.getPassengers().size()==2&&craft.getControllingPassenger()==pilots[0],"Both seats and pilot retained");
            h.assertTrue(craft.getDeltaMovement().length()<.001,"Landed craft must be stopped");
            craft.discard();
        }).thenSucceed();
    }
    @GameTest(template="empty",timeoutTicks=80)
    public static void autopilot_authorizes_pilot_and_manual_input_cancels(GameTestHelper h) {
        var p=pad(h);var craft=SpacecraftContent.PATHFINDER.get().create(h.getLevel());
        craft.moveTo(Vec3.atBottomCenterOf(p));h.getLevel().addFreshEntity(craft);
        var pilot=h.makeMockPlayer(GameType.CREATIVE);var passenger=h.makeMockPlayer(GameType.CREATIVE);
        pilot.startRiding(craft,true);passenger.startRiding(craft,true);
        h.assertTrue(!craft.autopilot().toggle(passenger),"Passenger must not engage the autopilot");
        h.assertTrue(craft.autopilot().toggle(pilot),"Pilot starts takeoff");
        h.assertTrue(craft.autopilot().plan().phase()==PathfinderAutopilot.Phase.PREPARE,"Grounded craft should take off");
        craft.receiveInput(pilot,1,0,0,false);
        h.assertTrue(!craft.autopilot().active(),"Manual thrust must cancel immediately");
        craft.receiveInput(pilot,0,0,0,false);craft.discard();h.succeed();
    }
    @GameTest(template="empty")
    public static void autopilot_aligns_to_a_planet_side_face(GameTestHelper h) {
        var body=CelestialBodies.EARTH;
        var level=h.getLevel().getServer().getLevel(CelestialBodies.SPACE);
        long time=level.getGameTime();
        var frame=body.faceFrame(CubeFace.EAST,time);
        var craft=SpacecraftContent.PATHFINDER.get().create(level);
        craft.moveTo(body.center(time).add(frame.up().scale(body.halfSize()+400)));level.addFreshEntity(craft);
        Vec3 here=body.center(time).add(frame.up().scale(body.halfSize()+400));
        for(float yaw=0;yaw<360;yaw+=45){
            craft.setYRot(yaw);craft.attitude();Vec3 nose=craft.nose();boolean clear=true;
            for(var other:CelestialBodies.ALL){
                if(other==body)continue;
                Vec3 to=other.center(time).subtract(here);
                if(Math.acos(Math.max(-1,Math.min(1,nose.dot(to.normalize()))))-Math.atan(other.halfSize()/Math.max(1,to.length()))<Math.toRadians(14))clear=false;
            }
            if(clear)break;
        }
        var pilot=h.makeMockPlayer(GameType.CREATIVE);pilot.startRiding(craft,true);
        h.assertTrue(craft.autopilot().toggle(pilot),"A nearby side-face approach must be available (the nose is aimed at "+(craft.hyperdriveAim()==null?"no world":craft.hyperdriveAim().id())+")");
        h.assertTrue(craft.autopilot().plan().phase()==PathfinderAutopilot.Phase.APPROACH,"Space request must start an approach");
        var attitude=new Quaterniond(craft.attitude());
        for(int tick=0;tick<100;tick++)craft.autopilot().steer(attitude);
        var up=attitude.transform(new Vector3d(0,1,0));
        h.assertTrue(new Vec3(up.x,up.y,up.z).dot(frame.up())>.9999,"Landing feet must face the chosen cube surface");
        craft.discard();h.succeed();
    }
    @GameTest(template="empty")
    public static void autopilot_second_press_cancels_without_delay(GameTestHelper h) {
        var p=pad(h);var craft=SpacecraftContent.PATHFINDER.get().create(h.getLevel());
        craft.moveTo(Vec3.atBottomCenterOf(p));h.getLevel().addFreshEntity(craft);
        var pilot=h.makeMockPlayer(GameType.CREATIVE);pilot.startRiding(craft,true);
        h.assertTrue(craft.autopilot().toggle(pilot),"Pilot starts takeoff");
        int epoch=craft.epoch();
        h.assertTrue(craft.autopilot().toggle(pilot)&&!craft.autopilot().active(),"A second press must cancel immediately");
        craft.acceptPilotState(pilot,epoch,new Quaterniond(craft.attitude()),new Vec3(0,-1,0));
        h.assertTrue(craft.getDeltaMovement().lengthSqr()==0,"Stale reports must not restore automatic descent momentum");
        craft.discard();h.succeed();
    }
    @GameTest(template="empty")
    public static void autopilot_will_not_launch_through_a_roof(GameTestHelper h) {
        var p=pad(h);var craft=SpacecraftContent.PATHFINDER.get().create(h.getLevel());
        craft.moveTo(Vec3.atBottomCenterOf(p));h.getLevel().addFreshEntity(craft);
        var pilot=h.makeMockPlayer(GameType.CREATIVE);pilot.startRiding(craft,true);
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)h.getLevel().setBlock(p.offset(x,6,z),Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(!craft.autopilot().toggle(pilot),"Roof blocks takeoff");
        h.assertTrue(!craft.autopilot().active(),"Must stay parked under a roof");craft.discard();h.succeed();
    }
}
