package dev.automatons.client;

import dev.automatons.QuarryElevator;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** Checks the actual per-frame camera/deck interpolation, not just simulation-tick contact. */
final class ElevatorRenderReview {
  private static int up, down;
  private static double maxError;

  static void frame(float partial) {
    var mc = Minecraft.getInstance();
    if (mc.player == null
        || !(mc.player.getVehicle() instanceof QuarryElevator lift)
        || !lift.moving()) return;
    double deck = Mth.lerp(partial, lift.yOld, lift.getY()) + 1;
    double feet = Mth.lerp(partial, mc.player.yo, mc.player.getY());
    maxError = Math.max(maxError, Math.abs(feet - deck));
    if (lift.ascending()) up++;
    else down++;
    if ((up + down) % 200 == 0)
      System.out.println(
          "ELEVATOR_RENDER_PROGRESS up=" + up + " down=" + down + " cameraDeckError=" + maxError);
  }

  static boolean finish() {
    boolean ok = up > 20 && down > 20 && maxError < .002;
    System.out.println(
        (ok ? "ELEVATOR_RENDER_COMPLETE" : "ELEVATOR_RENDER_FAILED")
            + " up="
            + up
            + " down="
            + down
            + " cameraDeckError="
            + maxError);
    return ok;
  }
}
