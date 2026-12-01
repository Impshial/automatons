package dev.automatons;

/** One face-space mask for previews and placed workers. Dots are transparent; C is dye. */
public final class EyeArtwork {
  private EyeArtwork() {}

  public static boolean fixed(int shape) {
    return shape >= 3 && shape <= 7;
  }

  public static int opening(int shape, int saved) {
    return fixed(shape) ? 3 : shape == 2 ? 1 : saved;
  }

  public static String[] mask(int shape, int height, boolean left, boolean blink) {
    if (blink) return new String[] {"WWCCWW"};
    String[] result =
        switch (shape) {
          case 1 -> switch (height) {
            case 1 -> new String[] {"WWCCWW"};
            case 2 -> new String[] {".WCCW.", "WCCCCW", ".WCCW."};
            default -> new String[] {"..WW..", ".WCCW.", "WCCCCW", "WCCCCW", ".WCCW.", "..WW.."};
          };
          case 3 -> new String[] {"WWWWWW", "WCCCCW", "WCCCCW", "WWCCWW", "WWCCWW", "WWWWWW"};
          case 4 -> new String[] {"WWWCCC", "WWWCCC", "WWWCCC", "WWWCCC", "WWWCCC", "WWWCCC"};
          case 5, 6 -> new String[] {"WWWWWW", "WWCCCW", "WCWWWW", "WCWWWW", "WWCCCW", "WWWWWW"};
          case 7 -> new String[] {"..WW..", "..WW..", ".WWWW.", "WWCCWW", "WCCCCW", ".WCCW."};
          default -> new String[] {"WWWCCC"};
        };
    boolean mirror =
        (shape == 0 || shape == 2 || shape == 4 || shape == 5) && !left || shape == 6 && left;
    if (mirror) {
      result = result.clone();
      for (int i = 0; i < result.length; i++)
        result[i] = new StringBuilder(result[i]).reverse().toString();
    }
    return result;
  }
}
