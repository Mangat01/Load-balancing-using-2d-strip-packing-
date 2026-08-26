import java.util.ArrayList;
import java.util.List;

/**
 * Split-Fit (SF) Algorithm for 2D Strip Packing
 *
 * Approximation ratio: SF(I) <= (3/2) * OPT(I) + 2  (asymptotic 3/2 is tight)
 *
 * Steps:
 *  1. Divide items into L1 (w > W/2) and L2 (w <= W/2).
 *  2. Pack L1 using FFDH.
 *  3. Within L1 levels, rearrange so levels with items w > 2W/3
 *     are below levels with items w <= 2W/3.
 *     This creates a right-strip R of width W/3 alongside the medium levels.
 *  4. Pack L2 into R first, then above L1 using FFDH.
 */
public class SF {

    static int STRIP_W = 20;

    // ── Rectangle ──────────────────────────────────────────────────────────────
    static class Rect {
        double w, h, x, y;
        int id;
        Rect(int id, double w, double h) { this.id = id; this.w = w; this.h = h; }
    }

    // ── Level (shelf) ──────────────────────────────────────────────────────────
    static class Level {
        double baseline, height, usedW, stripW;
        List<Rect> items = new ArrayList<>();
        Level(double baseline, double stripW) {
            this.baseline = baseline; this.stripW = stripW;
        }
        double remaining() { return stripW - usedW; }
        boolean fits(Rect r) { return r.w <= remaining() + 1e-9; }
        void place(Rect r) {
            r.x = usedW; r.y = baseline;
            usedW += r.w;
            height = Math.max(height, r.h);
            items.add(r);
        }
        double top() { return baseline + height; }
        double maxItemWidth() {
            return items.stream().mapToDouble(r -> r.w).max().orElse(0);
        }
    }

    // ── FFDH helper ────────────────────────────────────────────────────────────
    static List<Level> ffdh(List<Rect> items, double startY, double W) {
        List<Rect> sorted = new ArrayList<>(items);
        sorted.sort((a, b) -> Double.compare(b.h, a.h));
        List<Level> levels = new ArrayList<>();
        for (Rect r : sorted) {
            boolean placed = false;
            for (Level lv : levels) {
                if (lv.fits(r)) { lv.place(r); placed = true; break; }
            }
            if (!placed) {
                double base = levels.isEmpty() ? startY : levels.get(levels.size()-1).top();
                Level lv = new Level(base, W);
                lv.place(r);
                levels.add(lv);
            }
        }
        return levels;
    }

    // ── Helper ─────────────────────────────────────────────────────────────────
    static double maxHeight(List<Rect> placed) {
        double h = 0;
        for (Rect r : placed) h = Math.max(h, r.y + r.h);
        return h;
    }

    // ── SF Algorithm ───────────────────────────────────────────────────────────
    static double run(List<Rect> input, List<Rect> placed) {
        double W = STRIP_W;

        // Step 1: Split into L1 and L2
        List<Rect> L1 = new ArrayList<>(), L2 = new ArrayList<>();
        for (Rect r : input) {
            if (r.w > W / 2.0) L1.add(r); else L2.add(r);
        }

        // Step 2: Pack L1 with FFDH from y=0
        List<Level> l1Levels = ffdh(L1, 0, W);
        for (Level lv : l1Levels)
            for (Rect r : lv.items) placed.add(r);

        // Step 3: Rearrange L1 levels — wide (w > 2W/3) below, medium above
        l1Levels.sort((a, b) -> Double.compare(b.maxItemWidth(), a.maxItemWidth()));
        double yBase = 0;
        double rStartY = 0;   // y where medium-width levels begin → top of R region
        boolean mediumFound = false;
        for (Level lv : l1Levels) {
            double shift = yBase - lv.baseline;
            lv.baseline = yBase;
            for (Rect r : lv.items) r.y += shift;
            if (!mediumFound && lv.maxItemWidth() <= 2.0 * W / 3.0) {
                rStartY = yBase;
                mediumFound = true;
            }
            yBase += lv.height;
        }
        double l1Top = yBase;

        // R strip: on the right side (x = 2W/3 to W), height from rStartY to l1Top
        double R_x     = 2.0 * W / 3.0;  // x-start of R
        double R_width  = W / 3.0;        // width of R
        double R_top    = l1Top;

        // Step 4: Pack L2 — first try R, then above L1
        L2.sort((a, b) -> Double.compare(b.h, a.h));

        List<Level> rLevels  = new ArrayList<>();   // levels inside R
        List<Level> aboveLvs = new ArrayList<>();    // levels above L1

        for (Rect r : L2) {
            boolean packed = false;

            // Try fitting inside R
            if (r.w <= R_width + 1e-9) {
                for (Level lv : rLevels) {
                    if (lv.fits(r) && lv.top() <= R_top + 1e-9) {
                        double oldX = r.x;
                        lv.place(r);
                        r.x += R_x;      // offset to actual X position in strip
                        placed.add(r);
                        packed = true;
                        break;
                    }
                }
                if (!packed) {
                    double base = rLevels.isEmpty() ? rStartY
                            : rLevels.get(rLevels.size()-1).top();
                    if (base + r.h <= R_top + 1e-9) {
                        Level lv = new Level(base, R_width);
                        lv.place(r);
                        r.x += R_x;
                        rLevels.add(lv);
                        placed.add(r);
                        packed = true;
                    }
                }
            }

            // Otherwise, pack above L1 using FFDH
            if (!packed) {
                boolean foundAbove = false;
                for (Level lv : aboveLvs) {
                    if (lv.fits(r)) { lv.place(r); placed.add(r); foundAbove = true; break; }
                }
                if (!foundAbove) {
                    double base = aboveLvs.isEmpty() ? l1Top
                            : aboveLvs.get(aboveLvs.size()-1).top();
                    Level lv = new Level(base, W);
                    lv.place(r);
                    aboveLvs.add(lv);
                    placed.add(r);
                }
            }
        }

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

        System.out.println("=== Split-Fit (SF) Algorithm ===");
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
