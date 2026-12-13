package dev.automatons;

/** Three columns, with Bridge and House on their own final row. Coordinates are panel-local. */
public record BuildingChooser(int ordinaryCount, int firstRow) {
  public static final int COLUMNS = 3, VISIBLE_ROWS = 6, BUTTON_WIDTH = 94;

  public int finalRow() {
    return (ordinaryCount + COLUMNS - 1) / COLUMNS;
  }

  public int maxScroll() {
    return Math.max(0, finalRow() + 1 - VISIBLE_ROWS);
  }

  public record Cell(int row, int column) {
    public int iconX() {
      return 8 + column * 116;
    }

    public int y() {
      return 54 + row * 24;
    }

    public int buttonX() {
      return iconX() + 18;
    }
  }

  public Cell visible(int index) {
    int cell = index < ordinaryCount ? index : finalRow() * COLUMNS + index - ordinaryCount;
    int row = cell / COLUMNS - firstRow;
    return row < 0 || row >= VISIBLE_ROWS ? null : new Cell(row, cell % COLUMNS);
  }
}
