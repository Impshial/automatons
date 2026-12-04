package dev.automatons.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Painted body, separate rubber/chrome parts, and an actual instrument on the handlebar. */
public final class ScooterRenderer extends EntityRenderer<Scooter> {
  private final Map<Scooter,Dial> dials=new WeakHashMap<>();
  private static final class Dial {float fuel;double time;Dial(float f,double t){fuel=f;time=t;}}
  public ScooterRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=.65f;}
  @Override public ResourceLocation getTextureLocation(Scooter s){return InventoryMenu.BLOCK_ATLAS;}
  @Override public void render(Scooter s,float yaw,float partial,PoseStack p,MultiBufferSource b,int light) {
    double time=s.tickCount+partial;var dial=dials.computeIfAbsent(s,k->new Dial(s.fuelFraction(),time));
    double elapsed=Math.max(0,Math.min(2,time-dial.time));dial.time=time;dial.fuel+=(s.fuelFraction()-dial.fuel)*(float)(1-Math.exp(-elapsed*.18));
    p.pushPose();p.mulPose(Axis.YP.rotationDegrees(-yaw));draw(p,b,light,s.paint(),dial.fuel,s.ignition());p.popPose();super.render(s,yaw,partial,p,b,light);
  }
  static void draw(PoseStack p,MultiBufferSource b,int l,int paint,float fuel,boolean on) {
    int rubber=0x24292a,chrome=0xbfc9ce,seat=0x3a3330;
    // Two small thick tires, recessed silver hubs and a narrow steering fork.
    for(double z:new double[]{-.69,.72}) {
      cylinder(p,b,l,0,.31,z,.31,.22,rubber);
      cylinder(p,b,l,0,.31,z,.18,.235,chrome);
      cylinder(p,b,l,0,.31,z,.065,.25,0x697b80);
    }
    box(p,b,l,chrome,-.06,.31,.64,.06,1.19,.77);
    box(p,b,l,paint,-.19,.49,.38,.19,.68,.97);
    box(p,b,l,paint,-.15,.65,.48,.15,.72,.89);
    // Low step-through board with rubber foot strips.
    box(p,b,l,paint,-.47,.50,-.38,.47,.62,.52);
    for(double x:new double[]{-.37,.27})box(p,b,l,rubber,x,.62,-.29,x+.10,.64,.40);
    // Rear cowling is stepped to retain a rounded outline at Minecraft scale.
    box(p,b,l,paint,-.34,.40,-1.04,.34,.80,-.28);
    box(p,b,l,paint,-.43,.49,-.89,.43,.90,-.27);
    box(p,b,l,paint,-.34,.82,-.93,.34,1.08,-.29);
    box(p,b,l,chrome,-.35,.51,-1.08,.35,.56,-1.02);
    box(p,b,l,0x9f322a,-.12,.77,-1.07,.12,.87,-1.035);
    box(p,b,l,seat,-.37,1.08,-.96,.37,1.22,-.14);
    box(p,b,l,0x514740,-.32,1.22,-.91,.32,1.25,-.19);
    // Broad curved leg shield: narrower at the stem, with a chrome perimeter.
    box(p,b,l,chrome,-.48,.41,.46,.48,1.15,.57);
    box(p,b,l,paint,-.46,.42,.43,.46,1.13,.61);
    box(p,b,l,paint,-.40,1.10,.48,.40,1.35,.65);
    box(p,b,l,paint,-.27,1.30,.53,.27,1.51,.67);
    box(p,b,l,chrome,-.62,1.43,.27,.62,1.50,.36);
    box(p,b,l,rubber,-.64,1.40,.22,-.30,1.53,.38);
    box(p,b,l,rubber,.30,1.40,.22,.64,1.53,.38);
    box(p,b,l,paint,-.35,1.43,.48,.35,1.61,.73);
    p.pushPose();p.translate(0,1.53,.745);p.mulPose(Axis.YP.rotationDegrees(180));
    disk(p,b,l,.16,chrome);p.translate(0,0,-.005);disk(p,b,on?LightTexture.FULL_BRIGHT:l,.13,on?0xffefae:0xdbd8bf);p.popPose();
    for(double x:new double[]{-.58,.58}) {
      box(p,b,l,chrome,x-.018,1.49,.47,x+.018,1.91,.505);
      box(p,b,l,chrome,x-.11,1.84,.45,x+.11,1.99,.51);
      box(p,b,l,0x9ebfc7,x-.08,1.86,.442,x+.08,1.97,.45);
    }
    // Rider's right is -X when the scooter faces +Z. The dial tilts toward the seat.
    p.pushPose();p.translate(-.225,1.60,.36);p.mulPose(Axis.XP.rotationDegrees(55));
    disk(p,b,l,.146,chrome);p.translate(0,0,-.002);disk(p,b,l,.129,0xeee8d9);
    for(int i=0;i<5;i++) {
      double angle=Math.toRadians(315-i*67.5),x=Math.cos(angle),y=Math.sin(angle);
      p.pushPose();p.translate(x*.103,y*.103,-.003);p.mulPose(Axis.ZP.rotationDegrees((float)Math.toDegrees(angle)-90));
      box(p,b,l,0x30383a,-.004,-.008,-.001,.004,.008,0);p.popPose();
      String text=new String[]{"E","1/4","1/2","3/4","F"}[i];var font=Minecraft.getInstance().font;
      p.pushPose();p.translate(x*.077,y*.077,-.005);p.scale(-.0036f,-.0036f,.0036f);
      font.drawInBatch(text,-font.width(text)/2f,-3,0xff30383a,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,l);p.popPose();
    }
    p.pushPose();p.translate(0,0,-.008);p.mulPose(Axis.ZP.rotationDegrees(315-Math.max(0,Math.min(1,fuel))*270-90));
    box(p,b,l,0xc83e32,-.0035,-.014,-.001,.0035,.096,0);p.popPose();
    p.translate(0,0,-.01);disk(p,b,l,.012,0x30383a);p.popPose();
    p.pushPose();p.translate(.20,1.56,.43);p.mulPose(Axis.XP.rotationDegrees(55));
    disk(p,b,l,.038,chrome);p.translate(0,0,-.003);disk(p,b,on?LightTexture.FULL_BRIGHT:l,.027,on?0x6eff9e:0x24372a);p.popPose();
  }
  private static void cylinder(PoseStack p,MultiBufferSource b,int light,double x,double y,double z,double radius,double width,int color) {
    for(int i=0;i<12;i++) {
      double a=i*Math.PI/6,c=(i+1)*Math.PI/6;
      double ya=y+Math.cos(a)*radius,za=z+Math.sin(a)*radius,yc=y+Math.cos(c)*radius,zc=z+Math.sin(c)*radius;
      quad(p,b,light,color,new double[][]{{x-width/2,ya,za},{x+width/2,ya,za},{x+width/2,yc,zc},{x-width/2,yc,zc}});
      for(int sign:new int[]{-1,1})quad(p,b,light,color,new double[][]{{x+sign*width/2,y,z},{x+sign*width/2,ya,za},{x+sign*width/2,yc,zc},{x+sign*width/2,y,z}});
    }
  }
  private static void disk(PoseStack p,MultiBufferSource b,int l,double r,int color) {
    for(int i=0;i<32;i++){double a=i*Math.PI/16,c=(i+1)*Math.PI/16;
      quad(p,b,l,color,new double[][]{{0,0,0},{r*Math.cos(c),r*Math.sin(c),0},{r*Math.cos(a),r*Math.sin(a),0},{0,0,0}});}
  }
  static void box(PoseStack p,MultiBufferSource b,int l,int color,double x,double y,double z,double xx,double yy,double zz) {
    double[] lo={x,y,z},hi={xx,yy,zz};for(int axis=0;axis<3;axis++)for(int sign=0;sign<2;sign++) {
      double[][] points=new double[4][3];int u=(axis+1)%3,v=(axis+2)%3;
      for(int i=0;i<4;i++){points[i][axis]=sign==0?lo[axis]:hi[axis];points[i][u]=i==1||i==2?hi[u]:lo[u];points[i][v]=i>=2?hi[v]:lo[v];}
      if(sign==0){var swap=points[1];points[1]=points[3];points[3]=swap;}
      quad(p,b,l,color,points);
    }
  }
  private static void quad(PoseStack p,MultiBufferSource b,int l,int color,double[][] points) {
    var sprite=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation("minecraft:block/white_concrete"));
    var out=b.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
    var normal=new org.joml.Vector3f((float)(points[1][0]-points[0][0]),(float)(points[1][1]-points[0][1]),(float)(points[1][2]-points[0][2]))
        .cross((float)(points[2][0]-points[0][0]),(float)(points[2][1]-points[0][1]),(float)(points[2][2]-points[0][2])).normalize();
    for(int i=0;i<4;i++)out.vertex(p.last().pose(),(float)points[i][0],(float)points[i][1],(float)points[i][2])
        .color(color>>16&255,color>>8&255,color&255,255).uv(sprite.getU((i==1||i==2)?15:1),sprite.getV(i>=2?15:1))
        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(l).normal(p.last().normal(),normal.x,normal.y,normal.z).endVertex();
  }
}
