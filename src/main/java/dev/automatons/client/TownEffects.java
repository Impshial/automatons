package dev.automatons.client;

import com.mojang.blaze3d.vertex.*;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;

@Mod.EventBusSubscriber(modid=Automatons.ID,value=Dist.CLIENT)
public final class TownEffects {
  private record Burst(Vec3 at,double born){}
  private static final List<Burst> bursts=new ArrayList<>();
  private static final float[][][] GLYPHS = {
      {{0,-.8f,0,.8f},{0,.6f,-.45f,0},{-.45f,0,0,-.6f},{0,-.6f,.45f,0},{.45f,0,0,.6f},{-.6f,0,.6f,0}},
      {{0,-.8f,0,.8f},{-.5f,.65f,0,.15f},{0,.15f,.5f,.65f},{-.5f,-.2f,0,-.65f},{0,-.65f,.5f,-.2f}},
      {{-.4f,-.75f,.35f,-.15f},{.35f,-.15f,-.35f,.15f},{-.35f,.15f,.4f,.75f},{-.55f,.4f,-.55f,.8f},{-.55f,.8f,-.15f,.8f},{.55f,-.4f,.55f,-.8f},{.55f,-.8f,.15f,-.8f}}
  };
  private static final int[][] CORNERS = {{0,0},{1,0},{1,1},{0,1}};
  private static final Vec3[] MOTES = new Vec3[384];
  static {
    // Even spherical coverage, reused for every burst without spawning hundreds of entities.
    for(int i=0;i<MOTES.length;i++) {
      double y=1-2*(i+.5)/MOTES.length,angle=i*Math.PI*(3-Math.sqrt(5));
      double horizontal=Math.sqrt(1-y*y);
      MOTES[i]=new Vec3(Math.cos(angle)*horizontal,y,Math.sin(angle)*horizontal);
    }
  }
  private static Object world;
  private static long clock;
  private static long particlesAt = Long.MIN_VALUE;
  private static final RenderType LIGHT=RenderType.entityTranslucentEmissive(Automatons.id("textures/misc/lumina_light.png"));
  public static void receive(CompoundTag n) {
    var mc=Minecraft.getInstance();if(mc.level==null)return;
    if(world!=mc.level){world=mc.level;bursts.clear();particlesAt=Long.MIN_VALUE;clock=0;}
    if(bursts.size()>=8)bursts.remove(0);
    bursts.add(new Burst(new Vec3(n.getDouble("X"),n.getDouble("Y"),n.getDouble("Z")),clock));
  }
  static int reviewAge() {
    var mc=Minecraft.getInstance();
    return mc.level==null||bursts.isEmpty()?-1:(int)(clock-bursts.get(bursts.size()-1).born);
  }
  @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
    if(event.phase!=TickEvent.Phase.END)return;
    var mc=Minecraft.getInstance();
    if(world!=mc.level){bursts.clear();world=mc.level;particlesAt=Long.MIN_VALUE;clock=0;}
    if(mc.level==null||mc.getCameraEntity()==null)return;
    if(mc.isPaused())return;
    long now=++clock;
    bursts.removeIf(b->now-b.born>=TownBalance.BURST_VISUAL_TICKS||now<b.born);
    // Reuse Minecraft's short-lived scene lighting, respecting its lightning-flash option.
    // The timer expires naturally; no light blocks, sky/weather changes or saved state.
    if(!mc.options.hideLightningFlash().get() && bursts.stream().anyMatch(b ->
        now-b.born<TownBalance.BURST_FLASH_TICKS && mc.getCameraEntity().position().distanceToSqr(b.at)
            <=TownBalance.BURST_FLASH_RANGE*TownBalance.BURST_FLASH_RANGE))
      mc.level.setSkyFlashTime(Math.max(2,mc.level.getSkyFlashTime()));
    if(particlesAt==now)return;
    particlesAt=now;
    int budget=TownBalance.BURST_PARTICLES_PER_TICK;
    for(Burst b:bursts) {
      long age=(long)(now-b.born);
      if(age<0||age>=30||mc.getCameraEntity().position().distanceToSqr(b.at)>64*64)continue;
      int count=switch(mc.options.particles().get()) {
        case MINIMAL -> age%4==0?1:0;
        case DECREASED -> 2;
        default -> 4;
      };
      for(int i=0;i<count&&budget>0;i++,budget--) {
        var random=mc.level.random;
        double angle=random.nextDouble()*Math.PI*2,up=random.nextDouble()*1.2-.3;
        Vec3 direction=new Vec3(Math.cos(angle),up,Math.sin(angle)).normalize();
        double radius=TownBalance.BURST_RADIUS*Math.min(1,age/(double)TownBalance.BURST_EXPAND_TICKS);
        Vec3 at=b.at.add(direction.scale(radius*(.7+random.nextDouble()*.3)));
        var particle=mc.particleEngine.createParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
            at.x,at.y,at.z,direction.x*.25,direction.y*.25+.02,direction.z*.25);
        if(particle!=null){particle.setColor(.78f,.42f,1);particle.setLifetime(10+random.nextInt(10));}
      }
    }
  }
  @SubscribeEvent public static void render(RenderLevelStageEvent event) {
    var mc=Minecraft.getInstance();if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||mc.level==null)return;
    if(world!=mc.level){bursts.clear();world=mc.level;return;}
    double now=clock+(mc.isPaused()?0:event.getPartialTick());bursts.removeIf(b->now-b.born>=TownBalance.BURST_VISUAL_TICKS||now<b.born);
    var pose=event.getPoseStack();Vec3 camera=event.getCamera().getPosition();var buffers=mc.renderBuffers().bufferSource();
    for(Burst b:bursts) {
      double ticks=now-b.born;
      float fade=(float)Math.max(0,Math.min(1,(TownBalance.BURST_SPHERE_TICKS-ticks)
          /(TownBalance.BURST_SPHERE_TICKS-TownBalance.BURST_SPHERE_FADE_START)));
      pose.pushPose();pose.translate(b.at.x-camera.x,b.at.y-camera.y,b.at.z-camera.z);
      float expansion=(float)Math.min(1,ticks/TownBalance.BURST_EXPAND_TICKS);
      float radius=TownBalance.BURST_RADIUS*(1-(1-expansion)*(1-expansion));
      if(fade>0) {
        particleBall(pose,buffers,event.getCamera(),Math.max(.25f,radius),ticks,fade);
      }
      if(ticks<TownBalance.BURST_RING_TICKS) {
        float progress=(float)Math.min(1,ticks/TownBalance.BURST_RING_EXPAND_TICKS);
        float ringRadius=TownBalance.BURST_RING_RADIUS*(1-(1-progress)*(1-progress));
        float ringFade=(float)Math.pow(1-ticks/TownBalance.BURST_RING_TICKS,.7);
        ring(pose,buffers,ringRadius,2.6f,.2f*ringFade);
        ring(pose,buffers,ringRadius,.7f,.75f*ringFade);
      }
      if(ticks<TownBalance.BURST_RUNE_TICKS) {
        float alpha=(float)(Math.min(1,ticks/4)*Math.min(1,(TownBalance.BURST_RUNE_TICKS-ticks)/16));
        for(int i=0;i<TownBalance.BURST_RUNES;i++) {
          double angle=i*Math.PI*2/TownBalance.BURST_RUNES+ticks*.012;
          double elevation=.05+(i%3)*.24,spread=radius*1.035*Math.sqrt(1-elevation*elevation);
          pose.pushPose();pose.translate(Math.cos(angle)*spread,elevation*radius,Math.sin(angle)*spread);
          pose.mulPose(event.getCamera().rotation());
          rune(pose,buffers,i%3,alpha);
          pose.popPose();
        }
      }
      pose.popPose();
    }
    buffers.endBatch(LIGHT);
  }
  private static void particleBall(PoseStack pose,MultiBufferSource buffers,net.minecraft.client.Camera camera,
      float radius,double age,float alpha) {
    var out=buffers.getBuffer(LIGHT);var transform=pose.last();
    var left=camera.getLeftVector();var up=camera.getUpVector();
    double turn=age*.015,cos=Math.cos(turn),sin=Math.sin(turn);
    for(int i=0;i<MOTES.length;i++) {
      Vec3 direction=MOTES[i];float shell=.78f+(i%7)*.035f;
      float x=(float)(direction.x*cos-direction.z*sin)*radius*shell;
      float y=(float)direction.y*radius*shell,z=(float)(direction.x*sin+direction.z*cos)*radius*shell;
      float size=.10f+(i%5)*.035f;
      float brightness=(float)(.65+.35*Math.sin(i*2.1+age*.5));
      for(int[] corner:CORNERS) {
        float a=(corner[0]*2-1)*size,b=(corner[1]*2-1)*size;
        out.vertex(transform.pose(),x+left.x()*a+up.x()*b,y+left.y()*a+up.y()*b,z+left.z()*a+up.z()*b)
            .color(i%4==0?1:.78f,i%4==0?.9f:.4f,1,alpha*brightness).uv(.5f,.5f)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(transform.normal(),0,1,0).endVertex();
      }
    }
  }
  private static void ring(PoseStack pose,MultiBufferSource buffers,float radius,float width,float alpha) {
    var out=buffers.getBuffer(LIGHT);var transform=pose.last();
    for(int segment=0;segment<96;segment++)for(int[] corner:CORNERS) {
      double angle=(segment+corner[0])*Math.PI*2/96;
      float r=Math.max(0,radius+(corner[1]-.5f)*width);
      out.vertex(transform.pose(),(float)Math.cos(angle)*r,-1.1f,(float)Math.sin(angle)*r)
          .color(1,1,1,alpha).uv(.5f,.5f).overlayCoords(OverlayTexture.NO_OVERLAY)
          .uv2(15728880).normal(transform.normal(),0,1,0).endVertex();
    }
  }
  /** Original geometric glyphs, drawn as a few emissive strokes instead of text or entities. */
  private static void rune(PoseStack pose,MultiBufferSource buffers,int kind,float alpha) {
    float[][] strokes=GLYPHS[kind];
    var out=buffers.getBuffer(LIGHT);var transform=pose.last();
    for(float[] s:strokes) {
      float dx=s[2]-s[0],dy=s[3]-s[1],length=(float)Math.sqrt(dx*dx+dy*dy);
      float x=-dy/length*.035f,y=dx/length*.035f;
      for(int corner=0;corner<4;corner++) {
        float px=corner<2?s[0]:s[2],py=corner<2?s[1]:s[3];
        float sign=corner==0||corner==3?1:-1;
        out.vertex(transform.pose(),px+x*sign,py+y*sign,0).color(.9f,.65f,1,alpha).uv(.5f,.5f)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(transform.normal(),0,0,1).endVertex();
      }
    }
  }
  public static void sphere(PoseStack pose,MultiBufferSource buffers,float radius,float red,float green,float blue,float alpha) {
    var out=buffers.getBuffer(LIGHT);var transform=pose.last();
    for(int y=0;y<8;y++)for(int x=0;x<16;x++) {
      for(int[] corner:CORNERS) {
        double lat=(y+corner[1])*Math.PI/8-Math.PI/2,lon=(x+corner[0])*Math.PI*2/16;
        float nx=(float)(Math.cos(lat)*Math.cos(lon)),ny=(float)Math.sin(lat),nz=(float)(Math.cos(lat)*Math.sin(lon));
        out.vertex(transform.pose(),nx*radius,ny*radius,nz*radius).color(red,green,blue,alpha).uv(.5f,.5f)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(transform.normal(),nx,ny,nz).endVertex();
      }
    }
  }
}
