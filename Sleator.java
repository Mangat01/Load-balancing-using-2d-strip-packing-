import java.util.ArrayList;
import java.util.List;

/**
 * Sleator's Algorithm for 2D Strip Packing
 *
 * Time complexity:  O(n log n)
 * Approximation ratio: 2.5 * OPT(I)  (tight)
 *
 * Steps:
 *  1. Pack all items with w > W/2 bottom-up → height h0.
 *  2. Sort remaining items by non-increasing height.
 *  3. Pack a level left-to-right along h0.
 *  4. Draw a vertical midline. Draw left/right baselines as low
 *     as possible (not crossing any item).
 *  5. Repeatedly: pick the lower baseline, fill a level in that
 *     half, update baseline. Repeat until all items are packed.
 */
public class Sleator {

    static int STRIP_W = 20;

    // ── Rectangle ──────────────────────────────────────────────────────────────
    static class Rect {
        double w, h, x, y;
        int id;
        Rect(int id, double w, double h) { this.id = id; this.w = w; this.h = h; }
    }

    // ── Helper: lowest baseline in [xLo, xHi] that doesn't cut any placed item ─
    static double baseline(List<Rect> placed, double xLo, double xHi) {
        double maxTop = 0;
        for (Rect r : placed) {
            if (r.x + r.w > xLo + 1e-9 && r.x < xHi - 1e-9) {
                maxTop = Math.max(maxTop, r.y + r.h);
            }
        }
        return maxTop;
    }

    static double maxHeight(List<Rect> placed) {
        double h = 0;
        for (Rect r : placed) h = Math.max(h, r.y + r.h);
        return h;
    }

    // ── Sleator Algorithm ──────────────────────────────────────────────────────
    static double run(List<Rect> input, List<Rect> placed) {
        double W    = STRIP_W;
        double half = W / 2.0;

        // Step 1: Pack wide items (w > W/2) stacked bottom-up
        List<Rect> wide = new ArrayList<>(), rest = new ArrayList<>();
        for (Rect r : input) {
            if (r.w > half) wide.add(r); else rest.add(r);
        }
        double h0 = 0;
        for (Rect r : wide) {
            r.x = 0; r.y = h0;
            h0 += r.h;
            placed.add(r);
        }

        // Step 2: Sort rest by non-increasing height
        rest.sort((a, b) -> Double.compare(b.h, a.h));
        int idx = 0;

        // Step 3: Pack first level L→R along h0
        double xCur = 0, firstH = 0;
        while (idx < rest.size() && xCur + rest.get(idx).w <= W + 1e-9) {
            Rect r = rest.get(idx++);
            r.x = xCur; r.y = h0;
            xCur  += r.w;
            firstH = Math.max(firstH, r.h);
            placed.add(r);
        }

        // Step 4 & 5: Alternating half-levels
        double leftBase  = baseline(placed, 0,    half);
        double rightBase = baseline(placed, half, W);

        while (idx < rest.size()) {
            boolean useLeft = leftBase <= rightBase;
            double bX  = useLeft ? 0    : half;
            double bY  = useLeft ? leftBase : rightBase;
            double bW  = half;

            // Pack a level into this half
            double xP = bX, lvH = 0;
            boolean anyPlaced = false;

            while (idx < rest.size() && xP + rest.get(idx).w <= bX + bW + 1e-9) {
                Rect r = rest.get(idx++);
                r.x = xP; r.y = bY;
                xP  += r.w;
                lvH  = Math.max(lvH, r.h);
                placed.add(r);
                anyPlaced = true;
            }

            if (!anyPlaced) {
                // Item is too wide for a half → place in full-width row
                Rect r = rest.get(idx++);
                double fullBase = Math.max(leftBase, rightBase);
                r.x = 0; r.y = fullBase;
                placed.add(r);
                leftBase  = fullBase + r.h;
                rightBase = fullBase + r.h;
                continue;
            }

            // Recompute baselines from actual placements
            leftBase  = baseline(placed, 0,    half);
            rightBase = baseline(placed, half, W);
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

        System.out.println("=== Sleator's Algorithm ===");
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
