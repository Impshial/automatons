package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One independently stoppable, non-looping positional recording per grave. */
@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class MourningAudio {
  private static ClientLevel level;
  static final Map<BlockPos, Recording> recordings = new HashMap<>();

  private static void currentLevel() {
    var mc = Minecraft.getInstance();
    if (level == mc.level) return;
    recordings.values().forEach(mc.getSoundManager()::stop);
    recordings.clear();
    level = mc.level;
  }

  public static void receive(CompoundTag data) {
    currentLevel();
    if (level == null || !level.dimension().location().toString().equals(data.getString("Dimension"))) return;
    BlockPos grave = BlockPos.of(data.getLong("Grave"));
    var sounds = Minecraft.getInstance().getSoundManager();
    if (!data.getBoolean("Start")) {
      Recording recording = recordings.remove(grave);
      if (recording != null) sounds.stop(recording);
    } else if (!recordings.containsKey(grave)) {
      Recording recording = new Recording(grave);
      recordings.put(grave, recording);
      sounds.play(recording);
    }
  }

  @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
    if (event.phase != TickEvent.Phase.END) return;
    currentLevel();
    var sounds = Minecraft.getInstance().getSoundManager();
    // The sound engine owns the clip's natural end, including its baked-in fade.
    recordings.values().removeIf(recording -> ++recording.age > 2 && !sounds.isActive(recording));
  }

  static final class Recording extends AbstractTickableSoundInstance {
    int age;
    Recording(BlockPos grave) {
      super(TownContent.MOURNING_SOUND.get(), SoundSource.NEUTRAL, RandomSource.create());
      x = grave.getX() + .5; y = grave.getY() + .5; z = grave.getZ() + .5;
      volume = 1; pitch = 1; looping = false; relative = false;
      attenuation = Attenuation.LINEAR;
    }
    @Override public boolean canStartSilent() { return true; }
    @Override public void tick() {}
  }
}
