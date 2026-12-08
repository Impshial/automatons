package dev.automatons;

/** Saved IDs follow the order of the supplied schematics. Append new designs at the end. */
public enum HouseDesign {
  OAK_GABLE("Oak Gable"), SPRUCE_LEAN_TO("Spruce Lean-to"), BIRCH_PORCH("Birch Porch"),
  STONE_END("Stone End Cottage"), OFFSET_GABLE("Offset Gable"), OAK_HIP("Oak Hip Cottage"),
  CORNER_NOOK("Corner Nook"), HIGH_WINDOW("High Window Cottage");

  public final String label, blueprint;

  HouseDesign(String label) {
    this.label = label;
    blueprint = "house" + (ordinal() + 1);
  }

  public String selection() {
    return label + " (" + (ordinal() + 1) + "/" + values().length + ")";
  }

  public static HouseDesign of(int id) {
    return id >= 0 && id < values().length ? values()[id] : OAK_GABLE;
  }

  public HouseDesign cycle(int direction) {
    return of(Math.floorMod(ordinal() + direction, values().length));
  }
}
