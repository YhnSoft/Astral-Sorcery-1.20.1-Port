package hellfirepvp.astralsorcery.common.container;

/**
 * Inventory order shared by the altar menu and recipe data. The central 3x3
 * comes first, followed by the four corners, eight outer diagonals, and four
 * outer cardinal positions as each altar tier adds slots.
 */
public final class AltarSlotLayout {

    private static final int[][] POSITIONS = {
            {1, 1}, {2, 1}, {3, 1},
            {1, 2}, {2, 2}, {3, 2},
            {1, 3}, {2, 3}, {3, 3},
            {0, 0}, {4, 0}, {0, 4}, {4, 4},
            {1, 0}, {3, 0}, {0, 1}, {4, 1},
            {0, 3}, {4, 3}, {1, 4}, {3, 4},
            {2, 0}, {0, 2}, {4, 2}, {2, 4}
    };

    private AltarSlotLayout() {}

    public static int column(int slot) {
        return POSITIONS[slot][0];
    }

    public static int row(int slot) {
        return POSITIONS[slot][1];
    }
}
