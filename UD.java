import java.util.ArrayList;
import java.util.List;

/**
 * Baker's Up-Down (UD) Algorithm for 2D Strip Packing
 *
 * Approximation ratio: UD(I) <= (5/4)*OPT(I) + (53/8)*H_max
 *                      Asymptotic bound 5/4 is tight.
 *
 * Steps (unit-width normalised):
 *  1. Sort items by non-increasing width.
 *  2. Divide into 5 groups by width range:
 *       G1: w in (1/2, 1]
 *       G2: w in (1/3, 1/2]
 *       G3: w in (1/4, 1/3]
 *       G4: w in (1/5, 1/4]
 *       G5: w in (0,   1/5]
 *  3. Pack G1 via FFDH → region R1.
 *     G1 items leave right-side gaps of width < 1/2 in each shelf.
 *  4. Try to fit G2 items into those right-side gaps using BL logic;
 *     overflow goes above R1 via FFDH.
 *  5. G3, G4: FFDH above previous region.
 *  6. G5: NFDH into remaining gaps of R1..R4, overflow to R5 via NFDH.
 */
public class UD {

    static int STRIP_W = 20;

    // ── Rectangle ──────────────────────────────────────────────────────────────
    static class Rect {
        double w, h, x, y;
        int id;
        Rect(int id, double w, double h) { this.id = id; this.w = w; this.h = h; }
    }

    // ── Level (shelf) ─────────────────────────────────────────────────────────
    static class Level {
        double baseline, height, usedW, stripW;
        List<Rect> items = new ArrayList<>();
        Level(double baseline, double stripW) {
            this.baseline = baseline; this.stripW = stripW;
        }
        double remaining() { return stripW - usedW; }
        boolean fits(Rect r) { return r.w <= remaining() + 1e-9; }
        void place(Rect r, double xOffset) {
            r.x = xOffset + usedW; r.y = baseline;
            usedW += r.w;
            height = Math.max(height, r.h);
            items.add(r);
        }
        double top() { return baseline + height; }
    }

    // ── FFDH on a group, starting at baseY, strip width W ─────────────────────
    static List<Level> ffdh(List<Rect> grp, double baseY, double W) {
        List<Rect> sorted = new ArrayList<>(grp);
        sorted.sort((a, b) -> Double.compare(b.h, a.h));
        List<Level> levels = new ArrayList<>();
        for (Rect r : sorted) {
            boolean placed = false;
            for (Level lv : levels) {
                if (lv.fits(r)) { lv.place(r, 0); placed = true; break; }
            }
            if (!placed) {
                double base = levels.isEmpty() ? baseY : levels.get(levels.size()-1).top();
                Level lv = new Level(base, W);
                lv.place(r, 0);
                levels.add(lv);
            }
        }
        return levels;
    }

    static double maxHeight(List<Rect> placed) {
        double h = 0;
        for (Rect r : placed) h = Math.max(h, r.y + r.h);
        return h;
    }

    // ── UD Algorithm ───────────────────────────────────────────────────────────
    static double run(List<Rect> input, List<Rect> placed) {
        double W = STRIP_W;

        // Normalise
        List<Rect> items = new ArrayList<>(input);
        for (Rect r : items) r.w /= W;

        // Sort by width desc
        items.sort((a, b) -> Double.compare(b.w, a.w));

        // Split into 5 groups
        List<Rect> g1=new ArrayList<>(), g2=new ArrayList<>(),
                   g3=new ArrayList<>(), g4=new ArrayList<>(),
                   g5=new ArrayList<>();

        for (Rect r : items) {
            if      (r.w > 0.5)                         g1.add(r);
            else if (r.w > 1.0/3.0)                     g2.add(r);
            else if (r.w > 0.25)                        g3.add(r);
            else if (r.w > 0.2)                         g4.add(r);
            else                                         g5.add(r);
        }

        // ── G1 → R1 via FFDH ─────────────────────────────────────────────────
        List<Level> r1Levels = ffdh(g1, 0, 1.0);
        for (Level lv : r1Levels) for (Rect r : lv.items) placed.add(r);
        double h1 = r1Levels.isEmpty() ? 0 : r1Levels.get(r1Levels.size()-1).top();

        // ── G2 → right-side gaps of R1, otherwise above h1 ───────────────────
        g2.sort((a, b) -> Double.compare(b.h, a.h));
        List<Rect> g2Overflow = new ArrayList<>();
        for (Rect r : g2) {
            boolean packed = false;
            // Search R1 shelves for a gap on the right side
            for (Level lv : r1Levels) {
                if (r.w <= lv.remaining() + 1e-9 && r.h <= lv.height + 1e-9) {
                    // Place at right side of used area in this level
                    r.x = lv.usedW;
                    r.y = lv.baseline;
                    lv.usedW += r.w;
                    placed.add(r);
                    packed = true;
                    break;
                }
            }
            if (!packed) g2Overflow.add(r);
        }
        List<Level> g2Levels = ffdh(g2Overflow, h1, 1.0);
        for (Level lv : g2Levels) for (Rect r : lv.items) placed.add(r);
        double h2 = g2Levels.isEmpty() ? h1 : g2Levels.get(g2Levels.size()-1).top();

        // ── G3 → FFDH above h2 (R3) ───────────────────────────────────────────
        List<Level> g3Levels = ffdh(g3, h2, 1.0);
        for (Level lv : g3Levels) for (Rect r : lv.items) placed.add(r);
        double h3 = g3Levels.isEmpty() ? h2 : g3Levels.get(g3Levels.size()-1).top();

        // ── G4 → FFDH above h3 (R4) ───────────────────────────────────────────
        List<Level> g4Levels = ffdh(g4, h3, 1.0);
        for (Level lv : g4Levels) for (Rect r : lv.items) placed.add(r);
        double h4 = g4Levels.isEmpty() ? h3 : g4Levels.get(g4Levels.size()-1).top();

        // ── G5 → fill gaps in R1..R4, then NFDH in R5 ────────────────────────
        g5.sort((a, b) -> Double.compare(b.h, a.h));
        List<Rect> g5Overflow = new ArrayList<>();

        // Collect all existing levels and try to fit G5 items
        List<Level> allLevels = new ArrayList<>();
        allLevels.addAll(r1Levels); allLevels.addAll(g2Levels);
        allLevels.addAll(g3Levels); allLevels.addAll(g4Levels);

        for (Rect r : g5) {
            boolean packed = false;
            for (Level lv : allLevels) {
                if (r.w <= lv.remaining() + 1e-9 && r.h <= lv.height + 1e-9) {
                    r.x = lv.usedW;
                    r.y = lv.baseline;
                    lv.usedW += r.w;
                    placed.add(r);
                    packed = true;
                    break;
                }
            }
            if (!packed) g5Overflow.add(r);
        }
        // NFDH for G5 overflow in R5 (above h4)
        List<Level> g5Levels = ffdh(g5Overflow, h4, 1.0);
        for (Level lv : g5Levels) for (Rect r : lv.items) placed.add(r);

        // Denormalise
        for (Rect r : placed) { r.x *= W; r.w *= W; }

        return maxHeight(placed);
    }

    // ── Main ───────────────────────────────────────────────────────────────────
    public static void main(String[] args) {

        List<Rect> items = new ArrayList<>();
        items.add(new Rect(1, 12, 10));
        items.add(new Rect(2,  8,  9));
        items.add(new Rect(3, 10,  8));
        items.add(new Rect(4,  9,  7));
        items.add(new Rect(5,  6,  4));
        items.add(new Rect(6,  5,  6));
        items.add(new Rect(7,  4,  5));
        items.add(new Rect(8,  7,  3));

        List<Rect> placed = new ArrayList<>();
        double height = run(items, placed);

        System.out.println("=== Baker's Up-Down (UD) Algorithm ===");
        System.out.println("Strip Width : " + STRIP_W);
        System.out.println("Total Height: " + height);
        System.out.println("\nPlacement details:");
        System.out.printf("%-6s %-10s %-10s %-10s %-10s%n",
                "ID", "Width", "Height", "X", "Y");
        System.out.println("-".repeat(50));
        for (Rect r : placed) {
            System.out.printf("%-6d %-10.1f %-10.1f %-10.1f %-10.1f%n",
                    r.id, r.w, r.h, r.x, r.y);
        }

        boolean ok = true;
        for (int i = 0; i < placed.size(); i++)
            for (int j = i+1; j < placed.size(); j++) {
                Rect a = placed.get(i), b = placed.get(j);
                if (a.x < b.x+b.w && a.x+a.w > b.x && a.y < b.y+b.h && a.y+a.h > b.y) {
                    System.out.println("[WARNING] Overlap: R" + a.id + " & R" + b.id);
                    ok = false;
                }
            }
        if (ok) System.out.println("\n[OK] No overlaps detected.");
    }
}
