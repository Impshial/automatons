package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Adds only the one approved obstruction to ordinary forestry; felling/drops stay in Timber. */
public final class PathTreeHelp {
  public static TownPaths.TreeHelp claim(Lumberton w) {
    if(w.owner==null||w.homeId==null||w.station()==null)return null;
    var level=(ServerLevel)w.level();var data=TownPaths.get(level);data.maintain(level);
    for(var t:data.trees.values()) {
      if(!t.owner.equals(w.owner)||!t.home.equals(w.homeId)||t.lumberton!=null&&!t.lumberton.equals(w.getUUID())&&t.lease>=level.getGameTime())continue;
      boolean newClaim=!w.getUUID().equals(t.lumberton);
      t.lumberton=w.getUUID();t.lease=level.getGameTime()+100;t.status="Waiting for Lumberjack "+w.getName().getString();
      if(newClaim)data.setDirty();return t;
    }
    return null;
  }
  public static List<TreeFinder.Tree> trees(Lumberton w,List<TreeFinder.Tree> normal) {
    var t=claim(w);if(t==null)return normal;
    var level=(ServerLevel)w.level();
    if(!level.hasChunkAt(t.root)){t.status="Waiting for tree area to load";return List.of();}
    var tree=TreeFinder.inspect(level,t.root,w.station());
    if(tree.tree()==null){t.status="Tree removal blocked: "+tree.reason();return List.of();}
    return List.of(tree.tree());
  }
  public static List<Timber> timber(Lumberton w,List<Timber> normal) {
    var t=claim(w);if(t==null||t.timber==null)return normal;
    return ((ServerLevel)w.level()).getEntity(t.timber) instanceof Timber logs ? List.of(logs) : List.of();
  }
  public static void felled(Lumberton w,BlockPos root,Timber timber) {
    var data=TownPaths.get((ServerLevel)w.level());
    for(var t:data.trees.values())if(t.root.equals(root)&&t.home.equals(w.homeId)) {
      t.timber=timber.getUUID();t.timberPos=timber.blockPosition();t.status="Lumberjack is clearing fallen timber";data.setDirty();
    }
  }
  public static boolean approved(Station s,Timber timber) {
    return s.getLevel() instanceof ServerLevel level && TownPaths.get(level).trees.values().stream()
        .anyMatch(t->timber.getUUID().equals(t.timber)&&Objects.equals(t.owner,s.owner)&&Objects.equals(t.home,s.logisticsHome));
  }
}
